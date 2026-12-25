package org.schabi.newpipe.local.feed

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import java.io.InputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import org.schabi.newpipe.App
import org.schabi.newpipe.R

/**
 * KMS : langue d'une vidéo, devinée d'après son titre et le nom de sa chaîne (YouTube ne la donne pas dans
 * ses listes), et langues que la personne préfère pour ce que l'appli lui propose.
 *
 * L'alphabet suffit pour l'arabe. Pour les autres, chaque mot connu ([R.raw.kms_words]) dit dans quelles
 * langues il est courant, et la langue qui explique le mieux tout le titre gagne. En cas de doute : null.
 */
object KmsLanguages {
    /** Langues que l'on peut choisir ; toutes les autres sont [OTHER] */
    val CHOICES = listOf("ar", "fr", "en", "es", "nl", "de", "it", "pt", "tr")
    const val OTHER = "?"

    private const val FIRST_KEY = "kms_languages_first"
    private const val THEN_KEY = "kms_languages_then"

    // --- Choix de la personne ---

    /** @param first langues proposées d'abord  @param then langues proposées après ; les autres ne le sont pas */
    class Choice(val first: Set<String>, val then: Set<String>) {
        /**
         * Place d'une vidéo : [FIRST], [MAYBE] (langue inconnue), [THEN] ou [NEVER].
         * @param asked langue de la recherche qui l'a trouvée : un titre sans langue (« Tajine 😍 ») est sans
         * doute dans celle-là
         */
        fun rank(language: String?, asked: String? = null): Int = when {
            first.isEmpty() -> FIRST
            language in first -> FIRST
            language == null -> if (asked in first) FIRST else MAYBE
            language in then -> THEN
            else -> NEVER
        }

        /** Les langues préférées d'abord, sans rien enlever ni changer d'ordre à l'intérieur de chacune. */
        fun <T> sort(items: List<T>, language: (T) -> String?): List<T> = items.sortedBy { rank(language(it)) }

        companion object {
            const val FIRST = 0
            const val MAYBE = 1
            const val THEN = 2
            const val NEVER = 3
        }
    }

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    private fun phoneLanguage(context: Context) = context.resources.configuration.locales[0].language

    /** La personne a choisi ses langues */
    fun isChosen(context: Context): Boolean {
        chooseAfterUpdate(context)
        return prefs(context).contains(FIRST_KEY)
    }

    fun save(context: Context, first: Set<String>, then: Set<String>) = prefs(context).edit {
        putStringSet(FIRST_KEY, first)
        putStringSet(THEN_KEY, then - first)
    }

    /** Le choix enregistré, pour voir s'il a changé */
    fun saved(context: Context): String = listOf(FIRST_KEY, THEN_KEY)
        .joinToString("|") { key -> prefs(context).getStringSet(key, null)?.sorted().toString() }

    /** @param watched langues des vidéos regardées, voir [defaults] */
    fun choice(context: Context, watched: Map<String, Int> = emptyMap()): Choice {
        chooseAfterUpdate(context)
        val first = prefs(context).getStringSet(FIRST_KEY, null)
        val then = prefs(context).getStringSet(THEN_KEY, null)
        return if (first == null || then == null) defaults(phoneLanguage(context), watched) else Choice(first.toSet(), then.toSet())
    }

    private var updateChecked = false

    /**
     * L'appli servait déjà avant que les langues existent : c'est la personne qui a demandé l'arabe et le
     * français d'abord, puis l'anglais et l'espagnol. Une nouvelle installation, elle, suit [defaults].
     */
    @Synchronized
    private fun chooseAfterUpdate(context: Context) {
        if (updateChecked) return
        updateChecked = true
        if (prefs(context).contains(FIRST_KEY) || phoneLanguage(context) !in setOf("fr", "ar", "en", "es")) return
        try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            if (info.firstInstallTime < info.lastUpdateTime) save(context, setOf("ar", "fr"), setOf("en", "es"))
        } catch (e: PackageManager.NameNotFoundException) {
            Log.e("KmsLanguages", "package info", e)
        }
    }

    /**
     * Sans choix : d'abord la langue du téléphone, celles qui sont beaucoup regardées, et l'arabe et le
     * français dès qu'ils le sont un peu ; puis le français, l'anglais et l'espagnol.
     */
    fun defaults(phone: String, watched: Map<String, Int>): Choice {
        val all = watched.values.sum()
        val first = CHOICES.filterTo(LinkedHashSet()) {
            val seen = watched[it] ?: 0
            it == phone || (seen > 0 && (it == "ar" || it == "fr" || seen * 4 >= all))
        }
        return Choice(first, setOf("fr", "en", "es") - first)
    }

    /** Nom d'une langue dans la langue de l'appli : « Arabe » */
    fun name(context: Context, language: String): String {
        val shown = context.resources.configuration.locales[0]
        return Locale.forLanguageTag(language).getDisplayLanguage(shown).replaceFirstChar { it.titlecase(shown) }
    }

    /** À ajouter à une recherche pour trouver des vidéos dans cette langue */
    fun hint(language: String): String = when (language) {
        "ar" -> "بالعربي"
        "fr" -> "en français"
        "en" -> "in english"
        "es" -> "en español"
        "nl" -> "nederlands"
        "de" -> "deutsch"
        "it" -> "in italiano"
        "pt" -> "em português"
        "tr" -> "türkçe"
        else -> ""
    }

    // --- Reconnaître la langue ---

    /** Une des langues de [CHOICES], [OTHER], ou null si le titre ne le dit pas (« Galaxy S26 Ultra »). */
    fun of(title: String, channel: String? = null): String? {
        val known = cache[title + '\n' + channel.orEmpty()]
        if (known != null) return known.ifEmpty { null }
        val found = guess(title, channel)
        if (cache.size > MAX_CACHE) cache.clear()
        cache[title + '\n' + channel.orEmpty()] = found.orEmpty()
        return found
    }

    private const val MAX_CACHE = 3000
    private val cache = ConcurrentHashMap<String, String>() // "" = inconnue

    private fun guess(title: String, channel: String?): String? {
        val found = guess(title)
        if (channel.isNullOrEmpty() || (found != null && found != "en")) return found
        // une chaîne au nom arabe : son titre anglais est une traduction, ou est écrit pour être trouvé partout
        if (Letters(channel).let { it.arabic * 4 >= it.all && it.arabic >= 3 }) return "ar"
        return found ?: guess(channel)
    }

    private class Letters(text: String) {
        var arabic = 0
        var latin = 0
        var others = 0
        var foreign = 0 // lettres du persan, de l'ourdou ou du kurde, absentes de l'arabe
        val all get() = arabic + latin + others

        init {
            text.forEach { c ->
                if (!c.isLetter()) return@forEach
                when (c.code) {
                    in 0x600..0x6FF, in 0x750..0x77F, in 0xFB50..0xFDFF, in 0xFE70..0xFEFF -> {
                        arabic++
                        if (c in NOT_ARABIC) foreign++
                    }
                    in 0..0x24F, in 0x1E00..0x1EFF -> latin++
                    else -> others++
                }
            }
        }
    }

    private fun guess(text: String): String? {
        val letters = Letters(text)
        if (letters.all < 3) return null
        if (letters.arabic >= letters.all * SOME && letters.arabic >= letters.others) {
            return if (letters.foreign >= 3 && letters.foreign * 12 >= letters.arabic) OTHER else "ar"
        }
        if (letters.others >= letters.all * SOME) return OTHER
        return guessLatin(text.lowercase(Locale.ROOT))
    }

    private fun guessLatin(text: String): String? {
        val notes = DoubleArray(LANGUAGES)
        var known = 0
        var darija = 0
        WORD.findAll(text).forEach { match ->
            val tag = match.groupValues[1].isNotEmpty()
            val whole = match.groupValues[2]
            val parts = if (CHAT_DIGIT.containsMatchIn(whole)) listOf(whole) else LETTERS.findAll(whole).map { it.value }.toList()
            for (word in parts) {
                if (word in DARIJA || CHAT_DIGIT.containsMatchIn(word)) {
                    darija++
                    continue
                }
                val row = words.find(word)
                val glued = if (row < 0 && tag && word.length >= 7) glued(word) else -1
                if (row < 0 && glued < 0) continue
                known++
                // « #food #viral #shorts » se trouvent sous des vidéos de toutes les langues
                val gapToEnglish = if (row >= 0) words.gap(row, ENGLISH) else GLUED_GAP
                val weight = if (!tag) 1.0 else if (glued != ENGLISH && gapToEnglish > 0.3) 0.7 else 0.3
                for (language in 0 until LANGUAGES) {
                    notes[language] -= weight * when {
                        row >= 0 -> words.gap(row, language)
                        language == glued -> 0.0
                        else -> GLUED_GAP
                    }
                }
            }
        }
        if (darija > 0 && darija * 2 >= known) return "ar"
        if (known == 0) return null
        for (language in COLUMNS.size until LANGUAGES) notes[language] -= RARE // peu de vidéos dans ces langues
        val best = notes.indices.maxByOrNull { notes[it] }!!
        val second = notes.indices.filter { it != best }.maxOf { notes[it] }
        if (notes[best] - second < SURE) return null
        return COLUMNS.getOrElse(best) { OTHER }
    }

    /** « #recettefacile » : langue des deux mots collés, ou -1 */
    private fun glued(word: String): Int {
        var language = -1
        var least = 99.0
        for (cut in 3..word.length - 3) {
            val left = words.find(word.substring(0, cut))
            val right = if (left < 0) -1 else words.find(word.substring(cut))
            if (right < 0) continue
            for (column in COLUMNS.indices) {
                val gap = maxOf(words.gap(left, column), words.gap(right, column))
                if (gap < least && gap < 1.0) {
                    least = gap
                    language = column
                }
            }
        }
        return language
    }

    /**
     * Liste de mots triée : « facile a0f0b= » veut dire aussi courant en français (a) qu'en italien (f), et
     * bien moins en anglais (b). Lue telle quelle, sans la découper en milliers d'objets.
     */
    private class Words(private val data: ByteArray) {
        private val starts = IntArray(data.count { it == NEW_LINE })

        init {
            var line = 0
            var start = 0
            data.forEachIndexed { i, byte ->
                if (byte == NEW_LINE) {
                    starts[line++] = start
                    start = i + 1
                }
            }
        }

        /** Place des notes du mot, ou -1 */
        fun find(word: String): Int {
            val wanted = word.toByteArray()
            var low = 0
            var high = starts.size - 1
            while (low <= high) {
                val middle = (low + high) ushr 1
                val order = compare(starts[middle], wanted)
                if (order == 0) return starts[middle] + wanted.size + 1
                if (order < 0) low = middle + 1 else high = middle - 1
            }
            return -1
        }

        private fun compare(start: Int, wanted: ByteArray): Int {
            for (i in wanted.indices) {
                val here = data[start + i]
                if (here == SPACE) return -1
                val order = (here.toInt() and 0xFF) - (wanted[i].toInt() and 0xFF)
                if (order != 0) return order
            }
            return if (data[start + wanted.size] == SPACE) 0 else 1
        }

        /** Combien de fois moins courant dans cette langue que dans celle où il l'est le plus (en puissances de 10) */
        fun gap(row: Int, language: Int): Double {
            var i = row
            while (data[i] != NEW_LINE) {
                if (data[i] - LETTER_A == language) return min(MAX_GAP, (data[i + 1] - DIGIT_0) * 0.2)
                i += 2
            }
            return MAX_GAP
        }

        private companion object {
            const val NEW_LINE = '\n'.code.toByte()
            const val SPACE = ' '.code.toByte()
            const val LETTER_A = 'a'.code
            const val DIGIT_0 = '0'.code
        }
    }

    /** Remplacé dans les essais, où il n'y a pas d'appli */
    @Volatile
    var source: () -> InputStream = { App.instance.resources.openRawResource(R.raw.kms_words) }

    private val words by lazy { Words(source().use { it.readBytes() }) }

    /** Lit la liste de mots en avance, hors du fil principal */
    fun prepare() {
        words.find("kms")
    }

    // l'ordre des lettres dans kms_words.txt : ces langues, puis douze autres qu'on reconnaît pour les écarter
    private val COLUMNS = listOf("fr", "en", "es", "nl", "de", "it", "pt", "tr")
    private const val ENGLISH = 1
    private const val LANGUAGES = 20

    private const val SOME = 0.15 // part des lettres à partir de laquelle un alphabet compte
    private const val MAX_GAP = 3.2
    private const val GLUED_GAP = 3.0
    private const val RARE = 1.4
    private const val SURE = 0.9

    private val WORD = Regex("(#?)([\\p{L}\\p{M}\\p{N}]+(?:_[\\p{L}\\p{M}\\p{N}]+)*)")
    private val LETTERS = Regex("[\\p{L}\\p{M}]+")
    private val CHAT_DIGIT = Regex("[a-z][379][a-z]|^[379][a-z]{2}") // « 7alwa », « tari9a »
    private const val NOT_ARABIC = "کیٹڈڑںےۆێەڵڕۇېۋ"

    /** Darija écrite en lettres latines */
    private val DARIJA = (
        "dyal dial diali lli hada hadi hadchi kifach kifash wach chno chnou bach bzaf bezaf bzzaf mzyan zwin zwina " +
            "daba ghadi maghribi maghribia lmaghrib almaghrib chhiwat chhiwate wasfa wasfat tariqat tarikat lhem djaj " +
            "djej khoya khouya walakin halawiyat machi ntina kayn kayna wlad bnat drari chouf choufo choufou lkhir " +
            "habibi yalla inchallah mashallah sourat surah tilawa"
        ).split(' ').toSet()
}
