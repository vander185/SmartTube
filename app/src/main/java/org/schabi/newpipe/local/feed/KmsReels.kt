package org.schabi.newpipe.local.feed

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
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.player.playqueue.SinglePlayQueue
import org.schabi.newpipe.util.ExtractorHelper
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.image.CoilHelper
import java.util.concurrent.TimeUnit

/**
 * KMS : rangée « Reels » en haut de l'écran des vidéos (comme les Shorts de YouTube).
 * Les Reels viennent de l'onglet « Shorts » des chaînes suivies qui ont publié le plus récemment.
 */
object KmsReelsLoader {
    // identifiants des Reels déjà proposés dans la rangée : sert à les reconnaître dans le lecteur
    private val knownReels = java.util.Collections.synchronizedSet(HashSet<String>())
    private const val REEL_MAX_SECONDS = 180L

    private fun videoId(url: String): String =
        url.substringAfter("v=", url.substringAfterLast('/')).substringBefore('&').substringBefore('?')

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
        if (!player.exoPlayerIsNull()) {
            player.audioReactor?.requestAudioFocus()
            player.exoPlayer?.playWhenReady = true
        }
        queue.offsetIndex(step)
    }

    private const val MAX_CHANNELS = 14
    private const val MAX_REELS = 40
    private const val CACHE_MS = 30 * 60 * 1000L

    private var cache: List<StreamInfoItem> = emptyList()
    private var cacheTime = 0L

    fun cached(): List<StreamInfoItem>? =
        if (cache.isNotEmpty() && System.currentTimeMillis() - cacheTime < CACHE_MS) cache else null

    /** channels : adresses des chaînes (service, url), de la plus récente à la plus ancienne */
    fun load(channels: List<Pair<Int, String>>, force: Boolean): Single<List<StreamInfoItem>> {
        if (!force) cached()?.let { return Single.just(it) }
        val picked = channels.distinctBy { it.second }.take(MAX_CHANNELS)
        if (picked.isEmpty()) return Single.just(emptyList())
        return Observable.fromIterable(picked.indices.toList())
            .flatMap({ index: Int ->
                val ch: Pair<Int, String> = picked[index]
                shortsOf(ch.first, ch.second)
                    .map { list: List<StreamInfoItem> -> Pair(index, list) }
                    .timeout(20, TimeUnit.SECONDS)
                    .onErrorReturnItem(Pair(index, emptyList<StreamInfoItem>()))
                    .toObservable()
            }, 4)
            .toList()
            .map { results: List<Pair<Int, List<StreamInfoItem>>> ->
                // on mélange les chaînes (1er Reel de chaque chaîne, puis le 2e, etc.)
                val lists = results.sortedBy { it.first }.map { it.second.take(6) }
                val out = ArrayList<StreamInfoItem>()
                var round = 0
                while (out.size < MAX_REELS && lists.any { it.size > round }) {
                    lists.forEach { if (it.size > round && out.size < MAX_REELS) out.add(it[round]) }
                    round++
                }
                out.distinctBy { it.url }
            }
            .doOnSuccess { list ->
                if (list.isNotEmpty()) {
                    list.forEach { knownReels.add(videoId(it.url)) }
                    cache = list
                    cacheTime = System.currentTimeMillis()
                }
            }
            .subscribeOn(Schedulers.io())
    }

    private fun shortsOf(serviceId: Int, channelUrl: String): Single<List<StreamInfoItem>> =
        Single.fromCallable {
            val service = NewPipe.getService(serviceId)
            val id = service.channelLHFactory.getId(channelUrl)
            service.channelTabLHFactory.fromQuery(id, listOf(ChannelTabs.SHORTS), "")
        }.flatMap { handler -> ExtractorHelper.getChannelTab(serviceId, handler, false) }
            .map { info -> info.relatedItems.filterIsInstance<StreamInfoItem>() }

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
