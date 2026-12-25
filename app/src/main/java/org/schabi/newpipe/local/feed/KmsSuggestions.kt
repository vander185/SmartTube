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
 */
object KmsSuggestions {
    private const val TAG = "KmsSuggestions"
    private const val CACHE_NAME = "suggestions"
    private const val CACHE_MS = 60 * 60 * 1000L
    private const val KEEP_MS = 4 * 24 * 60 * 60 * 1000L
    private const val MAX = 60
    private const val MAX_HISTORY = 300
    private const val TOPICS = 6
    private const val PER_TOPIC = 12
    private const val TRUSTED = 6
    private const val PER_CHANNEL = 2
    private const val MIN_SECONDS = 120L // plus court : ce sont des Reels, déjà dans leur rangée
    private const val TIMEOUT_S = 25L
    private const val RANKED = 400
    private const val RECENT_DAYS = 3.0 // une vidéo de 3 jours vaut deux fois moins qu'une toute nouvelle
    private const val WATCHED_PENALTY = 1.5

    /** Ce que la personne regarde, et les chaînes qu'elle suit. */
    class Tastes(val interests: KmsInterests, val followed: Set<String>, val alsoWatched: List<String>)

    /** Résultats d'une recherche, et les mots cherchés (aucun pour les vidéos d'une chaîne regardée). */
    private class Found(val items: List<StreamInfoItem>, val words: Set<String>)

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
        return Tastes(KmsInterests(watched, ids), followed, alsoWatched)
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
        Schedulers.io().scheduleDirect { restore(app) }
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
            val sources = known.interests.topics(TOPICS).map(::search) + known.alsoWatched.shuffled().take(2).map(::videosOf)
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

    private fun search(topic: KmsInterests.Topic): Single<Found> = ExtractorHelper.searchFor(
        ServiceList.YouTube.serviceId, topic.query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), ""
    ).map { Found(it.relatedItems.filterIsInstance<StreamInfoItem>(), topic.words) }.orNothing()

    private fun videosOf(channelUrl: String): Single<Found> = tabOf(ServiceList.YouTube.serviceId, channelUrl, ChannelTabs.VIDEOS)
        .map { Found(it.take(PER_CHANNEL), emptySet()) }.orNothing()

    private fun Single<Found>.orNothing(): Single<Found> = timeout(TIMEOUT_S, TimeUnit.SECONDS)
        .doOnError { Log.w(TAG, "search", it) }
        .onErrorReturnItem(Found(emptyList(), emptySet()))
        .subscribeOn(Schedulers.io())

    /** Vidéos d'un onglet d'une chaîne (« Vidéos », « Shorts »…) */
    fun tabOf(serviceId: Int, channelUrl: String, tab: String): Single<List<StreamInfoItem>> = Single.fromCallable {
        val service = NewPipe.getService(serviceId)
        service.channelTabLHFactory.fromQuery(service.channelLHFactory.getId(channelUrl), listOf(tab), "")
    }.flatMap { ExtractorHelper.getChannelTab(serviceId, it, false) }
        .map { info -> info.relatedItems.filterIsInstance<StreamInfoItem>() }

    /** Garde ce qui ressemble vraiment à ce qui est regardé, et alterne les sujets. */
    private fun pick(lists: List<Found>, known: Tastes, before: Set<String>): List<StreamInfoItem> {
        val good = lists.map { found ->
            found.items.filter {
                it.duration >= MIN_SECONDS && !it.isShortFormContent && !it.uploaderName.isNullOrEmpty() &&
                    !known.interests.isWatched(it.url) && KmsInterests.channelKey(it.uploaderUrl, it.uploaderName) !in known.followed
            }.mapIndexedNotNull { place, item ->
                rating(item, place, found.words, known.interests)?.let { item to it }
            }.sortedByDescending { (item, rating) -> if (item.url in before) rating - 1 else rating }
                .map { it.first }.take(PER_TOPIC)
        }
        val out = LinkedHashMap<String, StreamInfoItem>()
        val perChannel = HashMap<String, Int>()
        for (round in 0 until PER_TOPIC) {
            for (list in good) {
                val item = list.getOrNull(round) ?: continue
                val count = perChannel[item.uploaderName] ?: 0
                if (out.size < MAX && count < PER_CHANNEL && item.url !in out) {
                    perChannel[item.uploaderName] = count + 1
                    out[item.url] = item
                }
            }
        }
        return out.values.toList()
    }

    /** null = rien à voir avec ce qui est regardé. [words] : les mots cherchés. */
    private fun rating(item: StreamInfoItem, place: Int, words: Set<String>, interests: KmsInterests): Double? {
        val taste = interests.score(item.name, item.uploaderName, item.uploaderUrl)
        if (taste < 0) return null // dans une langue jamais regardée
        val title = KmsInterests.wordsOf(item.name).keys
        val found = if (words.isEmpty()) 1.0 else title.count { it in words }.toDouble() / words.size
        // les premiers résultats d'une recherche sont sur le sujet même si leur titre emploie d'autres mots
        if (taste < KmsInterests.ENOUGH && found < 0.5 && place >= TRUSTED) return null
        val views = if (item.viewCount > 0) log10(item.viewCount.toDouble()) / 7 else 0.3
        return minOf(taste, 1.6) + found * 0.5 + views * 0.3 - place * 0.02
    }

    // --- Ranger l'accueil ---

    /** Les abonnements les plus regardés d'abord, avec une suggestion après chaque vidéo. */
    fun mix(items: List<StreamItem>, itemVersion: StreamItem.ItemVersion): List<StreamItem> {
        val known = tastes?.takeIf { !it.interests.isEmpty() } ?: return items
        val feed = rank(items, known.interests)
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

    private fun rank(items: List<StreamItem>, interests: KmsInterests): List<StreamItem> {
        val now = OffsetDateTime.now()
        // le reste du fil, plus ancien, garde son ordre : le ranger ferait attendre l'écran pour rien
        return items.take(RANKED).mapIndexed { place, item ->
            val stream = item.streamWithState.stream
            // sans date connue, on se fie à la place dans le fil, qui va de la plus récente à la plus ancienne
            val days = stream.uploadDate?.let { Duration.between(it, now).toHours().coerceAtLeast(0) / 24.0 } ?: (place / 10.0)
            var rating = 0.5.pow(days / RECENT_DAYS) + interests.score(stream.title, stream.uploader, stream.uploaderUrl).coerceIn(-0.5, 1.5)
            if (interests.isWatched(stream.url)) rating -= WATCHED_PENALTY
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
