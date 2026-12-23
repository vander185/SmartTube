package org.schabi.newpipe.local.feed

import android.content.Context
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import java.util.concurrent.TimeUnit
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.stream.StreamWithState
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.local.feed.item.StreamItem
import org.schabi.newpipe.util.ExtractorHelper

/**
 * KMS : quelques vidéos proposées dans « Nouveautés », de chaînes non suivies, sur les sujets regardés.
 * On prend les vidéos similaires de quelques vidéos de l'historique (qui reste sur le téléphone).
 */
object KmsSuggestions {
    private const val CACHE_MS = 60 * 60 * 1000L
    private const val MAX = 30
    private const val FIRST_POSITION = 2 // première suggestion après 2 vidéos des abonnements…
    private const val EVERY = 3 // … puis une toutes les 3 vidéos
    private const val MIN_SECONDS = 120L // plus court : ce sont des Reels, déjà dans leur rangée

    private class Seen(val seeds: List<StreamEntity>, val watched: Set<String>, val channels: Set<String>)

    private var cache: List<StreamInfoItem> = emptyList()
    private var cacheTime = 0L

    fun enabled(context: Context): Boolean = PreferenceManager.getDefaultSharedPreferences(context)
        .getBoolean(context.getString(R.string.kms_suggestions_key), true)

    /** Suggestions déjà trouvées (même un peu anciennes), pour les afficher tout de suite */
    fun current(): List<StreamInfoItem> = cache

    fun isFresh(): Boolean = cache.isNotEmpty() && System.currentTimeMillis() - cacheTime < CACHE_MS

    private fun channelKey(url: String) = url.trim().trimEnd('/').substringAfterLast('/')

    private fun readHistory(context: Context): Seen {
        val db = NewPipeDatabase.getInstance(context)
        val history = db.streamHistoryDAO().history.blockingFirst().map { it.streamEntity }.distinctBy { it.url }
        val long = history.filter { it.duration >= MIN_SECONDS }.take(40)
        // les 3 dernières vidéos regardées, et 2 autres au hasard pour varier les sujets
        val seeds = long.take(3) + long.drop(3).shuffled().take(2)
        val channels = db.subscriptionDAO().getAll().blockingFirst().mapNotNull { it.url }.map(::channelKey)
        return Seen(seeds, history.map { it.url }.toSet(), channels.toSet())
    }

    fun load(context: Context): Single<List<StreamInfoItem>> {
        val app = context.applicationContext
        return Single.fromCallable { readHistory(app) }
            .subscribeOn(Schedulers.io())
            .flatMap { seen -> relatedTo(seen) }
            .doOnSuccess { list ->
                if (list.isNotEmpty()) {
                    cache = list
                    cacheTime = System.currentTimeMillis()
                }
            }
    }

    private fun relatedTo(seen: Seen): Single<List<StreamInfoItem>> =
        Observable.fromIterable(seen.seeds)
            .flatMap({ seed: StreamEntity ->
                ExtractorHelper.getStreamInfo(seed.serviceId, seed.url, false)
                    .map { info -> info.relatedItems.filterIsInstance<StreamInfoItem>() }
                    // YouTube refuse parfois d'ouvrir la vidéo : on cherche alors son titre
                    .onErrorResumeNext { similarBySearch(seed) }
                    .timeout(25, TimeUnit.SECONDS)
                    .onErrorReturnItem(emptyList<StreamInfoItem>())
                    .subscribeOn(Schedulers.io())
                    .toObservable()
            }, 2)
            .toList()
            .map { lists: List<List<StreamInfoItem>> -> pick(lists, seen) }

    private fun similarBySearch(seed: StreamEntity): Single<List<StreamInfoItem>> =
        ExtractorHelper.searchFor(seed.serviceId, seed.title, emptyList(), "")
            .map { result -> result.relatedItems.filterIsInstance<StreamInfoItem>() }

    private fun pick(lists: List<List<StreamInfoItem>>, seen: Seen): List<StreamInfoItem> {
        val good = lists.map { list ->
            list.filter {
                it.duration >= MIN_SECONDS && !it.uploaderName.isNullOrEmpty() && it.url !in seen.watched &&
                    it.uploaderUrl?.let { url -> channelKey(url) !in seen.channels } != false
            }
        }
        // on alterne les sujets, avec 2 vidéos au maximum par chaîne
        val out = ArrayList<StreamInfoItem>()
        val perChannel = HashMap<String, Int>()
        var round = 0
        while (out.size < MAX && good.any { it.size > round }) {
            for (list in good) {
                val item = list.getOrNull(round) ?: continue
                val count = perChannel[item.uploaderName] ?: 0
                if (out.size < MAX && count < 2 && out.none { it.url == item.url }) {
                    perChannel[item.uploaderName] = count + 1
                    out.add(item)
                }
            }
            round++
        }
        return out
    }

    /** Glisse les suggestions entre les vidéos des abonnements ; celles qui restent vont à la fin */
    fun mix(
        items: List<StreamItem>,
        suggestions: List<StreamInfoItem>,
        version: StreamItem.ItemVersion
    ): List<StreamItem> {
        if (suggestions.isEmpty()) return items
        val known = items.mapTo(HashSet()) { it.streamWithState.stream.url }
        val queue = ArrayDeque(suggestions.filter { it.url !in known })
        val out = ArrayList<StreamItem>(items.size + queue.size)
        items.forEachIndexed { index, item ->
            if (index >= FIRST_POSITION && (index - FIRST_POSITION) % EVERY == 0 && queue.isNotEmpty()) {
                out.add(toItem(queue.removeFirst(), version))
            }
            out.add(item)
        }
        queue.forEach { out.add(toItem(it, version)) }
        return out
    }

    private fun toItem(info: StreamInfoItem, version: StreamItem.ItemVersion): StreamItem {
        val stream = StreamEntity(info)
        // numéro négatif : ne peut pas être celui d'une vidéo enregistrée dans l'appli
        stream.uid = -1L - (info.url.hashCode().toLong() and 0xFFFFFFFFL)
        return StreamItem(StreamWithState(stream, null), version).apply {
            suggested = true
            suggestedAvatars = info.uploaderAvatars
        }
    }
}
