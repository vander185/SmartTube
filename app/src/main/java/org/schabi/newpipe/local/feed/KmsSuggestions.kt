package org.schabi.newpipe.local.feed

import android.content.Context
import android.util.Log
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import java.time.Duration
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit
import kotlin.math.log10
import kotlin.math.pow
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.stream.StreamWithState
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.local.feed.item.StreamItem
import org.schabi.newpipe.util.ExtractorHelper

/**
 * KMS : « Tous » montre d'abord ce que la personne aime regarder. Entre les vidéos des abonnements, on
 * glisse des vidéos d'autres chaînes sur les sujets de son historique, et les abonnements qu'elle regarde
 * vraiment passent devant les autres.
 *
 * Les « vidéos similaires » de YouTube ne servent plus : comme l'appli n'est pas connectée à un compte,
 * YouTube les complète avec des vidéos à la mode sans rapport. On cherche donc les sujets nous-mêmes
 * ([KmsInterests]) et on vérifie chaque titre avant de le proposer.
 *
 * Les langues préférées ([KmsLanguages]) passent avant les autres : chaque sujet est cherché dans chacune.
 */
object KmsSuggestions {
    private const val TAG = "KmsSuggestions"
    private const val CACHE_NAME = "suggestions2" // les premières listes avaient des titres traduits en anglais
    private const val CACHE_MS = 60 * 60 * 1000L
    private const val KEEP_MS = 4 * 24 * 60 * 60 * 1000L
    private const val MAX = 60
    private const val MAX_HISTORY = 300
    private const val TOPICS = 6
    private const val PER_TOPIC = 12
    private const val TRUSTED = 6
    private const val TRUSTED_IN_LANGUAGE = 10
    private const val SEARCHES = 10 // dans les langues préférées
    private const val OTHER_SEARCHES = 2 // dans les suivantes
    private const val PER_CHANNEL = 2
    private const val MIN_SECONDS = 120L // plus court : ce sont des Reels, déjà dans leur rangée
    private const val TIMEOUT_S = 25L
    private const val RANKED = 400
    private const val RECENT_DAYS = 3.0 // une vidéo de 3 jours vaut deux fois moins qu'une toute nouvelle
    private const val WATCHED_PENALTY = 1.5
    private const val FIRST_LANGUAGE = 1.2
    private const val OTHER_LANGUAGE = -0.6

    /** Ce que la personne regarde, et les chaînes qu'elle suit. */
    class Tastes(
        val interests: KmsInterests,
        val followed: Set<String>,
        val alsoWatched: List<String>,
        val languages: KmsLanguages.Choice
    )

    /** Une recherche sur un sujet. [language] : celle qu'on espère trouver, ou null. */
    class Search(val query: String, val words: Set<String>, val language: String?)

    /** Ce qu'une recherche a donné (null : les dernières vidéos d'une chaîne regardée). */
    private class Found(val items: List<StreamInfoItem>, val search: Search?)

    @Volatile
    private var tastes: Tastes? = null

    @Volatile
    private var cache: List<StreamInfoItem> = emptyList()

    @Volatile
    private var cacheTime = 0L

    /** Change quand l'accueil serait rangé autrement : pas besoin de le refaire sinon. */
    @Volatile
    var version = 0
        private set

    fun enabled(context: Context): Boolean = PreferenceManager.getDefaultSharedPreferences(context)
        .getBoolean(context.getString(R.string.kms_suggestions_key), true)

    private fun isFresh(): Boolean = cache.isNotEmpty() && System.currentTimeMillis() - cacheTime < CACHE_MS

    // --- Ce que la personne regarde ---

    private fun readTastes(context: Context): Tastes {
        val db = NewPipeDatabase.getInstance(context)
        val history = db.streamHistoryDAO().history.blockingFirst().map { it.streamEntity }.distinctBy { it.url }
        val ids = history.mapTo(HashSet()) { KmsInterests.videoId(it.url) }
        val tags = KmsWatchedTags.load(context, ids)
        val watched = history.take(MAX_HISTORY).map {
            KmsInterests.Watched(
                it.url, it.title, it.uploader, it.uploaderUrl, it.duration,
                tags[KmsInterests.videoId(it.url)].orEmpty()
            )
        }
        val followed = db.subscriptionDAO().getAll().blockingFirst()
            .mapNotNullTo(HashSet()) { sub -> sub.url?.let { KmsInterests.channelKey(it, "") } }
        // chaînes regardées plusieurs fois sans y être abonné : leurs autres vidéos l'intéressent sûrement
        val alsoWatched = history.take(MAX_HISTORY)
            .filter { it.serviceId == ServiceList.YouTube.serviceId && !it.uploaderUrl.isNullOrEmpty() }
            .groupBy { it.uploaderUrl!! }
            .filter { (url, videos) -> videos.size >= 2 && KmsInterests.channelKey(url, "") !in followed }
            .entries.sortedByDescending { it.value.size }.map { it.key }
        val interests = KmsInterests(watched, ids, KmsLanguages.isChosen(context))
        return Tastes(interests, followed, alsoWatched, KmsLanguages.choice(context, interests.languages()))
    }

    /**
     * À appeler hors du fil principal. null si les suggestions sont coupées ou l'historique vide.
     * @param again relit l'historique, qui a peut-être changé
     */
    @Synchronized
    fun tastes(context: Context, again: Boolean = false): Tastes? {
        if (!enabled(context)) return null
        val known = tastes.takeIf { !again } ?: try {
            readTastes(context).also {
                tastes = it
                version++
            }
        } catch (e: RuntimeException) {
            Log.e(TAG, "tastes", e)
            return null
        }
        return known.takeIf { !it.interests.isEmpty() }
    }

    /** Lit l'historique en avance, pour que l'accueil soit bien rangé dès son premier affichage. */
    fun prepare(context: Context) {
        val app = context.applicationContext
        Schedulers.io().scheduleDirect {
            KmsLanguages.prepare()
            restore(app)
        }
    }

    /** Calcule à l'avance, hors du fil principal, tout ce qui sert à ranger ces vidéos dans l'accueil. */
    fun prepare(context: Context, streams: List<StreamWithState>) {
        restore(context.applicationContext)
        val interests = tastes?.interests ?: return
        streams.take(RANKED).forEach { (stream) ->
            KmsLanguages.of(stream.title, stream.uploader)
            interests.score(stream.title, stream.uploader, stream.uploaderUrl)
        }
    }

    /** Des suggestions sont prêtes à être montrées */
    fun hasSome(context: Context): Boolean = enabled(context) && cache.isNotEmpty()

    /** Langues proposées d'abord, puis après */
    fun languages(context: Context): KmsLanguages.Choice =
        tastes?.languages ?: KmsLanguages.choice(context)

    /** Les langues viennent d'être changées : range tout de suite ce qui est là, en attendant mieux. */
    @Synchronized
    fun languagesChanged(context: Context) {
        val choice = KmsLanguages.choice(context)
        tastes = null
        cache = choice.sort(cache) { KmsLanguages.of(it.name, it.uploaderName) }
        cacheTime = 0
        version++
    }

    @Synchronized
    private fun restore(context: Context) {
        tastes(context)
        if (cache.isEmpty()) {
            KmsListCache.read(context, CACHE_NAME, KEEP_MS)?.let {
                cache = it.items
                cacheTime = it.time
                version++
            }
        }
    }

    // --- Trouver des vidéos ---

    /**
     * Prévient une première fois avec ce qui est déjà connu (gardé sur le téléphone), puis une deuxième
     * quand de nouvelles suggestions sont arrivées : si les autres datent de plus d'une heure, ou [force].
     */
    fun load(context: Context, force: Boolean): Observable<Boolean> {
        val app = context.applicationContext
        val known = Observable.fromCallable {
            restore(app)
            true
        }
        val fresh = Observable.defer<Boolean> {
            if (force || !isFresh()) find(app).map { it.isNotEmpty() }.toObservable() else Observable.empty()
        }
        return Observable.concat(known, fresh).subscribeOn(Schedulers.io())
    }

    private fun find(app: Context): Single<List<StreamInfoItem>> = Single.defer<List<StreamInfoItem>> {
        val known = tastes(app, true)
        if (known == null) {
            Single.just(emptyList())
        } else {
            val sources = searches(known.interests.topics(TOPICS), known.languages, SEARCHES, OTHER_SEARCHES).map(::search) +
                known.alsoWatched.shuffled().take(2).map(::videosOf)
            Observable.fromIterable(sources)
                .concatMapEager({ it.toObservable() }, 3, 1)
                .toList()
                .map { lists -> pick(lists, known, cache.mapTo(HashSet()) { it.url }) }
        }
    }.doOnSuccess { list ->
        if (list.isNotEmpty()) {
            cache = list
            cacheTime = System.currentTimeMillis()
            version++
            KmsListCache.save(app, CACHE_NAME, list)
        }
    }

    /**
     * Chaque sujet dans chaque langue préférée, puis quelques-uns dans les langues suivantes.
     * « galaxy s26 » donne surtout des vidéos en anglais ; « galaxy s26 en français », 9 fois sur 10 en français.
     */
    fun searches(topics: List<KmsInterests.Topic>, languages: KmsLanguages.Choice, max: Int, others: Int): List<Search> {
        fun KmsInterests.Topic.inLanguage(language: String): Search? {
            val written = KmsLanguages.of(query)
            return when {
                written == language || (written == null && language == "en") -> Search(query, words, language)
                // des mots arabes ne trouvent que des vidéos en arabe, même avec « en français »
                written == "ar" || KmsLanguages.hint(language).isEmpty() -> null
                else -> Search(query + " " + KmsLanguages.hint(language), words, language)
            }
        }
        if (languages.first.isEmpty()) return topics.take(max).map { Search(it.query, it.words, null) }
        val first = topics.flatMap { topic -> languages.first.mapNotNull { topic.inLanguage(it) } }.take(max)
        val then = languages.then.shuffled().take(others).mapIndexedNotNull { i, language ->
            // de préférence un sujet qui se dit pareil partout (« galaxy s26 »)
            (topics.drop(i) + topics.take(i)).sortedBy { KmsLanguages.of(it.query) !in setOf(null, language) }
                .firstNotNullOfOrNull { it.inLanguage(language) }
        }
        return (first + then).distinctBy { it.query }
    }

    private fun search(search: Search): Single<Found> = ExtractorHelper.searchFor(
        ServiceList.YouTube.serviceId, search.query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), ""
    ).map { Found(it.relatedItems.filterIsInstance<StreamInfoItem>(), search) }.orNothing()

    private fun videosOf(channelUrl: String): Single<Found> = tabOf(ServiceList.YouTube.serviceId, channelUrl, ChannelTabs.VIDEOS)
        .map { Found(it.take(PER_CHANNEL), null) }.orNothing()

    private fun Single<Found>.orNothing(): Single<Found> = timeout(TIMEOUT_S, TimeUnit.SECONDS)
        .doOnError { Log.w(TAG, "search", it) }
        .onErrorReturnItem(Found(emptyList(), null))
        .subscribeOn(Schedulers.io())

    /** Vidéos d'un onglet d'une chaîne (« Vidéos », « Shorts »…) */
    fun tabOf(serviceId: Int, channelUrl: String, tab: String): Single<List<StreamInfoItem>> = Single.fromCallable {
        val service = NewPipe.getService(serviceId)
        service.channelTabLHFactory.fromQuery(service.channelLHFactory.getId(channelUrl), listOf(tab), "")
    }.flatMap { ExtractorHelper.getChannelTab(serviceId, it, false) }
        .map { info -> info.relatedItems.filterIsInstance<StreamInfoItem>() }

    /** Garde ce qui ressemble vraiment à ce qui est regardé, langues préférées d'abord, et alterne les sujets. */
    private fun pick(lists: List<Found>, known: Tastes, before: Set<String>): List<StreamInfoItem> {
        val places = HashMap<String, Int>()
        val good = lists.map { found ->
            found.items.filter {
                it.duration >= MIN_SECONDS && !it.isShortFormContent && !it.uploaderName.isNullOrEmpty() &&
                    !known.interests.isWatched(it.url) && KmsInterests.channelKey(it.uploaderUrl, it.uploaderName) !in known.followed &&
                    !known.interests.isUnwantedSong(it.name)
            }.mapIndexedNotNull { place, item ->
                val group = known.languages.rank(KmsLanguages.of(item.name, item.uploaderName), found.search?.language)
                // la même vidéo peut sortir de deux recherches
                places[item.url] = minOf(group, places[item.url] ?: group)
                if (group == KmsLanguages.Choice.NEVER) null else rating(item, place, found.search, known.interests)?.let { item to it }
            }.sortedByDescending { (item, rating) -> if (item.url in before) rating - 1 else rating }
                .map { it.first }
        }
        val out = LinkedHashMap<String, StreamInfoItem>()
        val perChannel = HashMap<String, Int>()
        for (group in KmsLanguages.Choice.FIRST..KmsLanguages.Choice.THEN) {
            val ofGroup = good.map { list -> list.filter { places[it.url] == group }.take(PER_TOPIC) }
            for (round in 0 until PER_TOPIC) {
                for (list in ofGroup) {
                    val item = list.getOrNull(round) ?: continue
                    val count = perChannel[item.uploaderName] ?: 0
                    if (out.size < MAX && count < PER_CHANNEL && item.url !in out) {
                        perChannel[item.uploaderName] = count + 1
                        out[item.url] = item
                    }
                }
            }
        }
        return out.values.toList()
    }

    /** null = rien à voir avec ce qui est regardé. */
    private fun rating(item: StreamInfoItem, place: Int, search: Search?, interests: KmsInterests): Double? {
        val taste = interests.score(item.name, item.uploaderName, item.uploaderUrl)
        if (taste < 0) return null // dans une langue jamais regardée
        val words = search?.words.orEmpty()
        val title = KmsInterests.wordsOf(item.name).keys
        val found = if (words.isEmpty()) 1.0 else title.count { it in words }.toDouble() / words.size
        // les premiers résultats d'une recherche sont sur le sujet même si leur titre emploie d'autres mots :
        // surtout s'il est dans une autre langue que les mots cherchés
        val trusted = if (search?.language != null && KmsLanguages.of(search.query) != search.language) TRUSTED_IN_LANGUAGE else TRUSTED
        if (taste < KmsInterests.ENOUGH && found < 0.5 && place >= trusted) return null
        val views = if (item.viewCount > 0) log10(item.viewCount.toDouble()) / 7 else 0.3
        return minOf(taste, 1.6) + found * 0.5 + views * 0.3 - place * 0.02
    }

    /**
     * Sous une vidéo : les similaires dans les langues préférées, ou dans celle de la vidéo, avant les autres.
     * C'est aussi l'ordre de la lecture automatique.
     */
    fun sortRelated(context: Context, info: StreamInfo): StreamInfo {
        try {
            val known = languages(context)
            if (known.first.isEmpty() || info.relatedItems.isNullOrEmpty()) return info
            val choice = KmsLanguages.Choice(known.first + setOfNotNull(KmsLanguages.of(info.name, info.uploaderName)), known.then)
            info.relatedItems = choice.sort(info.relatedItems) { KmsLanguages.of(it.name, (it as? StreamInfoItem)?.uploaderName) }
        } catch (e: RuntimeException) {
            Log.e(TAG, "related", e) // l'ordre compte moins que la vidéo
        }
        return info
    }

    // --- Ranger l'accueil ---

    /** Les abonnements les plus regardés et les langues préférées d'abord, avec une suggestion après chaque vidéo. */
    fun mix(items: List<StreamItem>, itemVersion: StreamItem.ItemVersion): List<StreamItem> {
        val known = tastes?.takeIf { !it.interests.isEmpty() } ?: return items
        val feed = rank(items, known.interests, known.languages)
        val urls = feed.mapTo(HashSet()) { it.streamWithState.stream.url }
        val queue = ArrayDeque(cache.filter { it.url !in urls && !known.interests.isWatched(it.url) })
        val out = ArrayList<StreamItem>(feed.size + queue.size)
        feed.forEach { item ->
            out.add(item)
            queue.removeFirstOrNull()?.let { out.add(toItem(it, itemVersion)) }
        }
        queue.forEach { out.add(toItem(it, itemVersion)) }
        return out
    }

    private fun rank(items: List<StreamItem>, interests: KmsInterests, languages: KmsLanguages.Choice): List<StreamItem> {
        val now = OffsetDateTime.now()
        // le reste du fil, plus ancien, garde son ordre : le ranger ferait attendre l'écran pour rien
        return items.take(RANKED).mapIndexed { place, item ->
            val stream = item.streamWithState.stream
            // sans date connue, on se fie à la place dans le fil, qui va de la plus récente à la plus ancienne
            val days = stream.uploadDate?.let { Duration.between(it, now).toHours().coerceAtLeast(0) / 24.0 } ?: (place / 10.0)
            var rating = 0.5.pow(days / RECENT_DAYS) + interests.score(stream.title, stream.uploader, stream.uploaderUrl).coerceIn(-0.5, 1.5)
            if (interests.isWatched(stream.url)) rating -= WATCHED_PENALTY
            rating += when (languages.rank(KmsLanguages.of(stream.title, stream.uploader))) {
                KmsLanguages.Choice.FIRST -> FIRST_LANGUAGE
                KmsLanguages.Choice.MAYBE -> 0.0
                else -> OTHER_LANGUAGE // chaîne suivie : jamais écartée
            }
            item to rating
        }.sortedByDescending { it.second }.map { it.first } + items.drop(RANKED)
    }

    private fun toItem(info: StreamInfoItem, itemVersion: StreamItem.ItemVersion): StreamItem {
        val stream = StreamEntity(info)
        // numéro négatif : ne peut pas être celui d'une vidéo enregistrée dans l'appli
        stream.uid = -1L - (info.url.hashCode().toLong() and 0xFFFFFFFFL)
        return StreamItem(StreamWithState(stream, null), itemVersion).apply {
            suggested = true
            suggestedAvatars = info.uploaderAvatars
        }
    }
}
