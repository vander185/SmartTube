package org.schabi.newpipe.local.feed

import android.content.Context
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Observable
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.disposables.Disposable
import io.reactivex.rxjava3.schedulers.Schedulers
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.playqueue.SinglePlayQueue
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.image.CoilHelper
import java.util.concurrent.TimeUnit

/**
 * KMS : rangée « Reels » en haut de l'écran des vidéos (comme les Shorts de YouTube).
 * Les Reels viennent de recherches sur les sujets regardés ([KmsInterests]) et de l'onglet « Shorts » des
 * chaînes suivies.
 */
object KmsReelsLoader {
    // identifiants des Reels déjà proposés dans la rangée : sert à les reconnaître dans le lecteur
    private val knownReels = java.util.Collections.synchronizedSet(HashSet<String>())
    private const val REEL_MAX_SECONDS = 180L

    private fun videoId(url: String): String = KmsInterests.videoId(url)

    /** Cette vidéo vient de la rangée « Reels » */
    @JvmStatic
    fun isKnownReel(url: String?): Boolean = url != null && knownReels.contains(videoId(url))

    /** Reel : vient de la rangée « Reels », ou vidéo verticale de 3 minutes maximum (recherche, chaîne…) */
    @JvmStatic
    fun isReel(url: String?, durationSeconds: Long, vertical: Boolean): Boolean =
        isKnownReel(url) || (vertical && durationSeconds in 1..REEL_MAX_SECONDS)

    /** Reels à proposer après le dernier de la liste (Reel ouvert depuis la recherche, fin de la rangée…) */
    private fun moreFor(queue: PlayQueue): List<StreamInfoItem> {
        val seen = queue.streams.map { videoId(it.url) }.toSet()
        return cache.filter { videoId(it.url) !in seen }
    }

    fun canGoNext(player: Player): Boolean {
        val queue = player.playQueue ?: return false
        return queue.index + 1 < queue.size() || moreFor(queue).isNotEmpty()
    }

    /** Passe au Reel suivant (1) ou précédent (-1) et le lit, même si le Reel quitté était en pause */
    fun go(player: Player, step: Int) {
        val queue = player.playQueue ?: return
        if (step > 0 && queue.index + 1 >= queue.size()) {
            val more = moreFor(queue)
            if (more.isEmpty()) return
            queue.append(SinglePlayQueue(more, 0).streams)
        }
        if (queue.index + step < 0) return
        player.exoPlayer?.playWhenReady = true
        queue.offsetIndex(step)
    }

    private const val MAX_CHANNELS = 14
    private const val CHANNELS_WITH_TOPICS = 8
    private const val PER_CHANNEL = 6
    private const val TOPICS = 5
    private const val PER_TOPIC = 10
    private const val SEARCHES = 8 // dans les langues préférées, voir KmsLanguages
    private const val OTHER_SEARCHES = 2 // dans les suivantes
    private const val MAX_REELS = 60
    private const val CACHE_MS = 60 * 60 * 1000L
    private const val KEEP_MS = 2 * 24 * 60 * 60 * 1000L
    private const val CACHE_NAME = "reels2" // les premières listes avaient des titres traduits en anglais
    private const val TIMEOUT_S = 20L

    @Volatile
    private var cache: List<StreamInfoItem> = emptyList()

    @Volatile
    private var cacheTime = 0L

    fun cached(): List<StreamInfoItem>? =
        if (cache.isNotEmpty() && System.currentTimeMillis() - cacheTime < CACHE_MS) cache else null

    private fun keep(list: List<StreamInfoItem>, time: Long) {
        list.forEach { knownReels.add(videoId(it.url)) }
        cache = list
        cacheTime = time
    }

    /** Les langues viennent d'être changées : range tout de suite ce qui est là, en attendant mieux. */
    fun languagesChanged(context: Context) {
        cache = KmsLanguages.choice(context).sort(cache) { KmsLanguages.of(it.name, it.uploaderName) }
        cacheTime = 0
    }

    /**
     * Reels sur les sujets regardés et Reels des chaînes suivies, en alternance. Donne d'abord ceux de la
     * dernière fois (gardés sur le téléphone), puis des nouveaux s'ils ont plus d'une heure ou si [force].
     *
     * @param channels adresses des chaînes suivies (service, url), de la plus récente à la plus ancienne
     */
    fun load(context: Context, channels: List<Pair<Int, String>>, force: Boolean): Observable<List<StreamInfoItem>> {
        val app = context.applicationContext
        val saved = Observable.defer<List<StreamInfoItem>> {
            if (cache.isEmpty()) KmsListCache.read(app, CACHE_NAME, KEEP_MS)?.let { keep(it.items, it.time) }
            if (cache.isEmpty()) Observable.empty() else Observable.just(cache)
        }
        val fresh = Observable.defer<List<StreamInfoItem>> {
            if (!force && cached() != null) Observable.empty() else find(app, channels, force).toObservable()
        }
        return Observable.concat(saved, fresh).subscribeOn(Schedulers.io())
    }

    private fun find(app: Context, channels: List<Pair<Int, String>>, force: Boolean): Single<List<StreamInfoItem>> {
        val tastes = KmsSuggestions.tastes(app, force)
        val languages = KmsSuggestions.languages(app)
        val topics = tastes?.interests?.topics(TOPICS).orEmpty()
        val byTopic = Observable.fromIterable(KmsSuggestions.searches(topics, languages, SEARCHES, OTHER_SEARCHES))
            .concatMapEager({ search ->
                Observable.fromCallable { KmsReelSearch.search(search.query) }
                    .timeout(TIMEOUT_S, TimeUnit.SECONDS)
                    .doOnError { Log.w("KmsReels", "search", it) }
                    .onErrorReturnItem(emptyList())
                    .map { search.language to it }
                    .subscribeOn(Schedulers.io())
            }, 3, 1)
            .toList()
        val byChannel = Observable.fromIterable(pickChannels(channels, tastes, if (topics.isEmpty()) MAX_CHANNELS else CHANNELS_WITH_TOPICS))
            .concatMapEager({ (service, url) ->
                KmsSuggestions.tabOf(service, url, ChannelTabs.SHORTS)
                    .timeout(TIMEOUT_S, TimeUnit.SECONDS)
                    .onErrorReturnItem(emptyList())
                    .toObservable()
                    .subscribeOn(Schedulers.io())
            }, 4, 1)
            .toList()
        return Single.zip(byTopic, byChannel) { first, second -> arrange(first, second, tastes?.interests, languages) }
            .doOnSuccess { list ->
                if (list.isNotEmpty()) {
                    keep(list, System.currentTimeMillis())
                    KmsListCache.save(app, CACHE_NAME, list)
                }
            }
    }

    /** Les chaînes suivies que la personne regarde vraiment, puis celles qui viennent de publier. */
    private fun pickChannels(channels: List<Pair<Int, String>>, tastes: KmsSuggestions.Tastes?, max: Int): List<Pair<Int, String>> {
        val all = channels.distinctBy { it.second }
        val liked = all.map { it to (tastes?.interests?.channelScore(it.second, null) ?: 0.0) }
            .filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }.take(max * 2 / 3)
        return (liked + all).distinct().take(max)
    }

    /**
     * Les langues préférées d'abord. Dans chacune : deux Reels sur les sujets regardés, puis un d'une chaîne
     * suivie ; jamais un Reel déjà vu.
     *
     * @param byTopic résultats des recherches, avec la langue espérée
     */
    fun arrange(
        byTopic: List<Pair<String?, List<StreamInfoItem>>>,
        byChannel: List<List<StreamInfoItem>>,
        interests: KmsInterests?,
        languages: KmsLanguages.Choice
    ): List<StreamInfoItem> {
        val wanted = byTopic.map { (asked, list) ->
            list.filter { interests == null || (!interests.isWatched(it.url) && !interests.isUnwantedSong(it.name) && interests.score(it.name, null, null) >= 0) }
                .groupBy { languages.rank(KmsLanguages.of(it.name, it.uploaderName), asked) }
        }
        val followed = byChannel.map { list ->
            list.filter { interests?.isWatched(it.url) != true }.take(PER_CHANNEL).groupBy {
                when (val place = languages.rank(KmsLanguages.of(it.name, it.uploaderName))) {
                    KmsLanguages.Choice.MAYBE -> KmsLanguages.Choice.FIRST // chaîne choisie par la personne
                    KmsLanguages.Choice.NEVER -> KmsLanguages.Choice.THEN
                    else -> place
                }
            }
        }
        val out = LinkedHashMap<String, StreamInfoItem>()
        for (place in KmsLanguages.Choice.FIRST..KmsLanguages.Choice.THEN) {
            val first = ArrayDeque(shuffleTogether(wanted.map { it[place].orEmpty().take(PER_TOPIC) }))
            val second = ArrayDeque(shuffleTogether(followed.map { it[place].orEmpty() }))
            while (out.size < MAX_REELS && (first.isNotEmpty() || second.isNotEmpty())) {
                repeat(2) { first.removeFirstOrNull()?.let { out.putIfAbsent(videoId(it.url), it) } }
                second.removeFirstOrNull()?.let { out.putIfAbsent(videoId(it.url), it) }
            }
        }
        return out.values.toList()
    }

    /** Le premier de chaque liste, puis le deuxième de chaque liste, etc. */
    private fun shuffleTogether(lists: List<List<StreamInfoItem>>): List<StreamInfoItem> {
        val longest = lists.maxOfOrNull { it.size } ?: 0
        return (0 until longest).flatMap { round -> lists.mapNotNull { it.getOrNull(round) } }
    }

    /** Chaînes suivies, dans l'ordre des vidéos les plus récentes du fil */
    fun channelsFrom(items: List<org.schabi.newpipe.local.feed.item.StreamItem>): List<Pair<Int, String>> =
        items.mapNotNull { item ->
            val s = item.streamWithState.stream
            s.uploaderUrl?.let { s.serviceId to it }
        }

    /** Si le fil est vide : les chaînes suivies enregistrées */
    fun channelsFromSubscriptions(): Single<List<Pair<Int, String>>> =
        Single.fromCallable {
            NewPipeDatabase.getInstance(org.schabi.newpipe.App.instance).subscriptionDAO().getAll()
                .blockingFirst().mapNotNull { sub -> sub.url?.let { sub.serviceId to it } }
        }.subscribeOn(Schedulers.io()).onErrorReturnItem(emptyList())
}

/** Adaptateur « en-tête » : une seule ligne contenant la rangée de Reels (ou la grille de Reels) */
class KmsReelsHeaderAdapter(
    private val onClick: (StreamInfoItem, List<StreamInfoItem>) -> Unit
) : RecyclerView.Adapter<KmsReelsHeaderAdapter.Holder>() {

    var visible = true
        @android.annotation.SuppressLint("NotifyDataSetChanged") set(value) { if (field != value) { field = value; notifyDataSetChanged() } }
    var gridMode = false
        @android.annotation.SuppressLint("NotifyDataSetChanged") set(value) { if (field != value) { field = value; notifyDataSetChanged() } }
    private var reels: List<StreamInfoItem> = emptyList()
    private var loading = true

    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun setReels(list: List<StreamInfoItem>) { reels = list; loading = false; notifyDataSetChanged() }
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun setLoading() { loading = true; notifyDataSetChanged() }
    fun hasReels() = reels.isNotEmpty()

    override fun getItemCount() = if (visible && (loading || reels.isNotEmpty() || gridMode)) 1 else 0
    override fun getItemViewType(position: Int) = R.layout.kms_reels_shelf

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.kms_reels_shelf, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.loadingView.visibility = if (loading) View.VISIBLE else View.GONE
        holder.title.text = holder.itemView.context.getString(
            if (!loading && reels.isEmpty()) R.string.kms_reels_empty else R.string.kms_reels
        )
        val ctx = holder.itemView.context
        holder.list.layoutManager = if (gridMode) {
            GridLayoutManager(ctx, maxOf(2, (ctx.resources.displayMetrics.widthPixels /
                ctx.resources.displayMetrics.density / 158).toInt()))
        } else {
            LinearLayoutManager(ctx, LinearLayoutManager.HORIZONTAL, false)
        }
        holder.list.adapter = ReelsAdapter(reels, gridMode) { onClick(it, reels) }
    }

    class Holder(v: View) : RecyclerView.ViewHolder(v) {
        val title: TextView = v.findViewById(R.id.kms_reels_title)
        val loadingView: ProgressBar = v.findViewById(R.id.kms_reels_loading)
        val list: RecyclerView = v.findViewById(R.id.kms_reels_list)
    }

    private class ReelsAdapter(
        private val items: List<StreamInfoItem>,
        private val grid: Boolean,
        private val click: (StreamInfoItem) -> Unit
    ) : RecyclerView.Adapter<ReelsAdapter.H>() {
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): H {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.kms_reel_item, parent, false)
            if (grid) {
                val lp = v.layoutParams
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                // hauteur 9:16 selon la largeur d'une colonne de la grille
                val spans = ((parent as RecyclerView).layoutManager as? GridLayoutManager)?.spanCount ?: 2
                val width = (parent.width - parent.paddingLeft - parent.paddingRight) / spans
                if (width > 0) lp.height = width * 16 / 9
                v.layoutParams = lp
            }
            return H(v)
        }
        override fun onBindViewHolder(h: H, position: Int) {
            val it = items[position]
            h.title.text = it.name
            h.meta.text = if (it.viewCount >= 0) {
                Localization.shortViewCount(h.itemView.context, it.viewCount)
            } else {
                it.uploaderName ?: ""
            }
            CoilHelper.loadThumbnail(h.thumb, it.thumbnails)
            h.itemView.setOnClickListener { _ -> click(it) }
        }
        class H(v: View) : RecyclerView.ViewHolder(v) {
            val thumb: ImageView = v.findViewById(R.id.kms_reel_thumb)
            val title: TextView = v.findViewById(R.id.kms_reel_title)
            val meta: TextView = v.findViewById(R.id.kms_reel_meta)
        }
    }

    companion object {
        fun disposeQuietly(d: Disposable?) { try { d?.dispose() } catch (_: Exception) { } }
        val main = AndroidSchedulers.mainThread()
    }
}
