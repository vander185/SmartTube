package org.schabi.newpipe.local.feed

import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.random.Random

/**
 * KMS : ce que la personne regarde d'habitude, d'après les titres de son historique (qui reste sur le
 * téléphone). Sert à chercher d'autres vidéos sur les mêmes sujets, à écarter celles qui n'ont rien à
 * voir, et à mettre devant les abonnements qu'elle regarde vraiment.
 *
 * @param watched dernières vidéos regardées, de la plus récente à la plus ancienne
 * @param seen    numéros de toutes les vidéos déjà vues, à ne plus proposer
 * @param anyAlphabet vrai si la personne a choisi ses langues : un alphabet jamais regardé n'est plus écarté
 */
class KmsInterests(
    private val watched: List<Watched>,
    private val seen: Set<String> = watched.mapTo(HashSet()) { videoId(it.url) },
    private val anyAlphabet: Boolean = false
) {

    /** @param tags mots-clés donnés par la chaîne, quand ils ont été retenus */
    class Watched(
        val url: String,
        val title: String,
        val channel: String,
        val channelUrl: String?,
        val seconds: Long,
        val tags: List<String> = emptyList()
    )

    /** Un sujet regardé : ce qu'il faut chercher, et les mots à retrouver dans les titres proposés. */
    class Topic(val query: String, val words: Set<String>)

    private class Doc(val video: Watched, val weight: Double) {
        /** mot simplifié -> mot écrit dans le titre, dans l'ordre du titre */
        val words = wordsOf(video.title)
        val tagWords = video.tags.take(MAX_TAGS).flatMapTo(LinkedHashSet()) { wordsOf(it).keys }
    }

    private val docs: List<Doc>
    private val interest = HashMap<String, Double>() // mot -> à quel point il revient
    private val count = HashMap<String, Int>() // mot -> dans combien de vidéos regardées
    private val channels = HashMap<String, Double>()
    private val phrases = HashMap<String, Double>() // mot-clé entier (« cuisine marocaine »)
    private val alphabets: Set<String>

    init {
        // un Reel compte moins qu'une vidéo choisie et regardée longtemps, et ce qui est récent compte plus
        var reels = 0
        var videos = 0
        docs = watched.map {
            if (it.seconds in 1..REEL_SECONDS) {
                Doc(it, REEL_WEIGHT * 0.5.pow(reels++ / REEL_HALF))
            } else {
                Doc(it, 0.5.pow(videos++ / VIDEO_HALF))
            }
        }
        docs.forEach { doc ->
            doc.words.keys.forEach { add(it, doc.weight) }
            (doc.tagWords - doc.words.keys).forEach { add(it, doc.weight * TAG_WEIGHT) }
            doc.video.tags.take(MAX_TAGS).map { it.trim().lowercase(Locale.ROOT) }.distinct()
                .filter { wordsOf(it).size in 2..3 }
                .forEach { phrases[it] = (phrases[it] ?: 0.0) + doc.weight }
            val channel = channelKey(doc.video.channelUrl, doc.video.channel)
            channels[channel] = (channels[channel] ?: 0.0) + doc.weight
        }
        alphabets = docs.flatMapTo(HashSet()) { alphabetsOf(it.video.title) }
    }

    private fun add(word: String, weight: Double) {
        interest[word] = (interest[word] ?: 0.0) + weight
        count[word] = (count[word] ?: 0) + 1
    }

    fun isEmpty() = docs.isEmpty()

    /** Dans combien de vidéos regardées chaque langue revient */
    fun languages(): Map<String, Int> = watched.mapNotNull { KmsLanguages.of(it.title, it.channel) }.groupingBy { it }.eachCount()

    /** Des chansons sont regardées : un clip peut donc être proposé */
    private val likesSongs = watched.count { isSong(it.title) } * 10 >= watched.size

    /** « La recette (Clip officiel) » n'est pas une recette */
    fun isUnwantedSong(title: String) = !likesSongs && isSong(title)

    fun isWatched(url: String) = videoId(url) in seen

    /** 0 = chaîne jamais regardée ; approche 1 quand elle l'est souvent */
    fun channelScore(url: String?, name: String?): Double = strength(channels[channelKey(url, name.orEmpty())])

    private fun strength(value: Double?): Double = if (value == null) 0.0 else value / (value + 1)

    /**
     * À quel point une vidéo ressemble à ce qui est regardé d'habitude. En dessous de [ENOUGH], elle n'a
     * rien à voir : un seul mot en commun, vu une seule fois, est souvent un hasard. Négatif : elle est
     * dans une langue jamais regardée.
     */
    fun score(title: String, channel: String?, channelUrl: String?): Double {
        if (docs.isEmpty()) return 0.0
        val words = titleScores.getOrPut(title) { titleScore(title) }
        return if (words < 0) words else words + channelScore(channelUrl, channel) * CHANNEL_WEIGHT
    }

    // les mêmes titres reviennent à chaque affichage de l'accueil
    private val titleScores = ConcurrentHashMap<String, Double>()

    private fun titleScore(title: String): Double {
        val letters = alphabetsOf(title)
        if (!anyAlphabet && letters.isNotEmpty() && letters.none { it in alphabets }) return UNKNOWN_LANGUAGE
        return wordsOf(title).keys.sumOf { word ->
            val known = strength(interest[word])
            if ((count[word] ?: 0) >= 2) known else known * ONCE
        }
    }

    /**
     * Sujets à chercher, du plus regardé au moins regardé. D'abord ceux qui reviennent dans plusieurs
     * vidéos (« recette », « galaxy s26 »), puis des vidéos seules parmi les dernières regardées.
     *
     * @param random pour ne pas proposer toujours la même chose, à intérêt égal
     */
    fun topics(max: Int, random: Random = Random.Default): List<Topic> {
        if (docs.isEmpty() || max <= 0) return emptyList()
        val covered = HashSet<Doc>()
        val shared = ArrayList<Topic>()

        // les mots-clés entiers retenus dans plusieurs vidéos sont les meilleures recherches
        val several = docs.flatMap { doc -> doc.video.tags.take(MAX_TAGS).map { it.trim().lowercase(Locale.ROOT) }.distinct() }
            .groupingBy { it }.eachCount()
        val byPhrase = phrases.entries.filter { (several[it.key] ?: 0) >= 2 }.sortedByDescending { it.value }
        // un mot présent presque partout n'est pas un sujet, c'est une habitude d'écriture
        val limit = if (docs.size >= 10) (docs.size * 0.6).toInt() else docs.size
        val byWord = interest.entries.filter { (count[it.key] ?: 0) in 2..limit }.sortedByDescending { it.value }

        for (entry in byPhrase) {
            if (shared.size >= max) break
            val words = wordsOf(entry.key).keys
            val members = docs.filter { doc -> words.all { it in doc.words || it in doc.tagWords } }
            if (isNews(members, covered)) {
                shared.add(Topic(entry.key, words))
                covered.addAll(members)
            }
        }
        for (entry in byWord) {
            if (shared.size >= max * 2) break
            val members = docs.filter { entry.key in it.words }
            if (members.size < 2 || !isNews(members, covered)) continue
            shared.add(sharedTopic(entry.key, members))
            covered.addAll(members)
        }

        val alone = docs.filter { it !in covered && it.words.isNotEmpty() }
            .sortedByDescending { it.weight }.take(max * 2).map(::aloneTopic)
        // on tire un peu au hasard parmi les premiers, puis on alterne les deux sortes
        val first = pick(shared, max - minOf(alone.size, max / 3), random)
        val second = pick(alone, max - first.size, random)
        val out = ArrayList<Topic>()
        for (i in 0 until maxOf(first.size, second.size)) {
            first.getOrNull(i)?.let(out::add)
            second.getOrNull(i)?.let(out::add)
        }
        return out.distinctBy { it.words }.take(max)
    }

    private fun isNews(members: List<Doc>, covered: Set<Doc>) = members.count { it !in covered } * 2 > members.size

    /** Le mot commun, et celui qui l'accompagne le plus souvent (sinon un mot de la vidéo la plus récente). */
    private fun sharedTopic(word: String, members: List<Doc>): Topic {
        val near = members.flatMap { it.words.keys }.filter { it != word }.groupingBy { it }.eachCount()
        val partners = near.entries.filter { it.value >= 2 && it.value * 3 >= members.size }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { interest[it.key] ?: 0.0 })
            .take(2).map { it.key }
        val model = members.firstOrNull { doc -> partners.all { it in doc.words } } ?: members.first()
        val chosen = when {
            partners.isNotEmpty() -> partners.filter { it in model.words } + word
            members.size >= 3 && word.length >= 5 -> listOf(word)
            else -> listOf(word) + best(model, 2, setOf(word))
        }
        return topic(model, chosen.toSet())
    }

    private fun aloneTopic(doc: Doc) = topic(doc, best(doc, 3, emptySet()).toSet())

    /** Les mots qui disent le mieux de quoi parle une vidéo. */
    private fun best(doc: Doc, max: Int, except: Set<String>): List<String> = doc.words.keys
        .filter { it !in except }
        .withIndex()
        .sortedByDescending { (place, word) ->
            (interest[word] ?: 0.0) + (if (word in doc.tagWords) 0.6 else 0.0) +
                minOf(word.length, 8) * 0.05 - place * 0.04 // le début du titre dit souvent le sujet
        }
        .take(max).map { it.value }

    /** Les mots sont cherchés tels qu'ils sont écrits, dans l'ordre du titre. */
    private fun topic(doc: Doc, words: Set<String>) =
        Topic(doc.words.filterKeys { it in words }.values.joinToString(" "), words)

    private fun <T> pick(from: List<T>, max: Int, random: Random): List<T> {
        if (from.size <= max) return from
        val rest = from.toMutableList()
        return List(max.coerceAtLeast(0)) {
            // surtout les premiers, parfois un peu plus loin
            val place = minOf(random.nextInt(rest.size), random.nextInt(rest.size), random.nextInt(rest.size))
            rest.removeAt(place)
        }
    }

    companion object {
        /** Ressemblance à partir de laquelle une vidéo peut être proposée */
        const val ENOUGH = 0.45

        const val REEL_SECONDS = 180L
        private const val REEL_WEIGHT = 0.4
        private const val REEL_HALF = 40.0 // le 40e Reel compte deux fois moins que le dernier regardé
        private const val VIDEO_HALF = 25.0
        private const val TAG_WEIGHT = 0.5
        private const val MAX_TAGS = 10
        private const val ONCE = 0.6
        private const val UNKNOWN_LANGUAGE = -1.0
        private const val CHANNEL_WEIGHT = 1.2

        // accents et voyelles arabes à part (« قُرْآن ») : ils font partie du mot, sinon il serait coupé en morceaux
        private val SPLIT = Regex("[^\\p{L}\\p{N}\\p{Mn}\\p{Mc}]+")
        private val MARKS = Regex("[\\p{Mn}\u0640]+") // et le trait qui étire les mots arabes

        private val SONG = Regex(
            "\\b(clip|vid[eé]o|audio) (officiel|oficial|ufficiale)|\\bofficial (music |lyrics? )?(video|audio|clip)|\\b(lyrics?|karaoke|karaoké)\\b|" +
                "\\(paroles\\)|فيديو كليب|الكليب|كلمات اغنية|كلمات أغنية",
            RegexOption.IGNORE_CASE
        )

        fun isSong(title: String): Boolean = SONG.containsMatchIn(title)

        fun videoId(url: String): String =
            url.substringAfter("v=", url.trimEnd('/').substringAfterLast('/')).substringBefore('&').substringBefore('?')

        fun channelKey(url: String?, name: String): String =
            url?.trim()?.trimEnd('/')?.substringAfterLast('/')?.ifEmpty { null } ?: name.trim().lowercase(Locale.ROOT)

        /** Mots utiles d'un titre : simplifiés (sans accents ni pluriel) -> tels qu'écrits. */
        fun wordsOf(title: String): LinkedHashMap<String, String> {
            val out = LinkedHashMap<String, String>()
            val shouting = title.any { it.isLetter() } && title.none { it.isLowerCase() }
            title.replace("\uFE0F", "").split(SPLIT).forEach { written -> // sans la marque invisible des emojis
                if (written.isEmpty() || written.all { it.isDigit() }) return@forEach
                val plain = simplify(written)
                val model = plain.any { it.isDigit() } // « s26 », « ps5 », « 4k »
                val initials = !shouting && written.length == 2 && written.all { it.isUpperCase() } // « IA », « TV »
                if (plain.length < 3 && !(model && plain.length == 2) && !initials) return@forEach
                if (plain in COMMON) return@forEach
                out.getOrPut(plain) { written }
            }
            return out
        }

        private fun simplify(word: String): String {
            var plain = Normalizer.normalize(word.lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(MARKS, "")
                .replace("œ", "oe").replace("æ", "ae").replace('ة', 'ه').replace('ى', 'ي')
            if (plain.length >= 5 && plain.startsWith("ال")) plain = plain.substring(2)
            if (plain.length >= 5 && (plain.endsWith('s') || plain.endsWith('x')) && !plain.endsWith("ss")) {
                plain = plain.dropLast(1)
            }
            return plain
        }

        /** Alphabets d'un titre, pour ne pas proposer des vidéos dans une langue qu'on ne lit pas. */
        fun alphabetsOf(text: String): Set<String> {
            val letters = HashMap<String, Int>()
            text.forEach { c ->
                if (!c.isLetter()) return@forEach
                val block = Character.UnicodeBlock.of(c)?.toString().orEmpty()
                val name = when {
                    block.contains("LATIN") -> "latin"
                    block.contains("ARABIC") -> "arabe"
                    block.contains("CYRILLIC") -> "cyrillique"
                    block.contains("CJK") || block.contains("HIRAGANA") || block.contains("KATAKANA") -> "asie"
                    else -> block
                }
                letters[name] = (letters[name] ?: 0) + 1
            }
            val total = letters.values.sum()
            return letters.filterValues { it * 3 >= total }.keys
        }

        /** Mots qui ne disent rien du sujet, en français, anglais, néerlandais, espagnol, arabe et darija. */
        private val COMMON: Set<String> = listOf(
            "les des une aux dans sur sous avec sans pour par pas plus moins que qui quoi dont cet cette ces ses son mes mon tes ton nos notre vos votre leur leurs elle elles nous vous ils est sont etre etait avoir avez avons ont fait faire fais faite comme comment pourquoi quand tout toute tous toutes tres trop bien mal bon bonne bons bonnes mieux meilleur meilleure meilleurs meilleures nouveau nouvelle nouveaux nouvelles premier premiere dernier derniere encore jamais toujours vraiment ici voici voila cela celui celle chez entre vers depuis avant apres pendant contre aussi mais donc car non oui vais vont veut peut peux faut dois doit voir regarde regardez moi toi lui eux soi rien aucun aucune chaque quel quelle quels quelles autre autres meme deux trois quatre cinq dix jour jours fois chose choses gens monde facile facilement rapide rapidement simple simplement incroyable jamais vraie vrai vrais",
            "the and for from with without you your are was were been being its this that these those they them their our ours his her hers him what why how when where who which not yes does did done doing can could will would should just more most very too than then there here all any some best top new first last one two three into onto over under out off about after before again ever never only also get got make made making let lets see watch easy quick simple amazing insane crazy things thing way ways people day days time",
            "het een van voor met zonder naar uit niet geen wel ook maar als dan dat die dit deze hoe wat waarom wanneer waar wie jij hij zij wij jullie mijn jouw ons onze meer meest beste nieuw nieuwe zijn was wordt worden heeft hebben kan kun kunt moet alle alles door over bij",
            "los las una unos unas del con sin por para que como cuando donde quien ser era muy mas menos mejor mejores nuevo nueva todo toda todos todas este esta estos estas hacer",
            "في من على الى إلى عن مع هذا هذه ذلك التي الذي ما لا لم لن ان إن أن او أو ثم كل بعد قبل كيف لماذا متى اين أين هل هو هي نحن انت أنت انا أنا كان يا قد بين عند غير حتى اذا إذا كما ايضا جدا لكن فقط كامل كاملة حلقة الحلقة فيديو",
            "dyal dial lli hada hadi hadchi kifach wach chno chnou ana nta nti hna bach had kayn kayna",
            "video videos official officiel officielle clip audio lyrics lyric paroles hd uhd full complet complete integral integrale version episode episodes partie part saison season live direct replay extrait trailer teaser bande annonce short shorts reel reels viral virale trending trend fyp foryou foryoupage pourtoi tiktok youtube youtuber ytshorts youtubeshorts shortvideo shortsvideo shortsfeed subscribe subscribed abonne abonnez abonnement like likes feat prod vlog omg wow lol"
        ).flatMap { it.split(' ') }.mapTo(HashSet(), ::simplify)
    }
}
