package org.schabi.newpipe.local.playlist

import android.content.Context
import androidx.preference.PreferenceManager
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers
import io.reactivex.rxjava3.core.Single
import io.reactivex.rxjava3.schedulers.Schedulers
import org.schabi.newpipe.NewPipeDatabase
import org.schabi.newpipe.R
import org.schabi.newpipe.database.stream.model.StreamEntity
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * KMS : vidéos enregistrées (bouton « Enregistrer », comme le signet de YouTube).
 * Elles sont rangées dans une liste de lecture normale de l'appli, nommée « Enregistrées ».
 */
object KmsSaved {
    private const val PREF_ID = "kms_saved_playlist_id"
    private const val NO_PLAYLIST = -1L

    /** Liste « Enregistrées », ou -1 si elle n'existe pas encore (ou a été supprimée). */
    private fun findPlaylist(context: Context): Long {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val playlists = NewPipeDatabase.getInstance(context).playlistDAO().getAll().blockingFirst()
        val savedId = prefs.getLong(PREF_ID, NO_PLAYLIST)
        val found = playlists.firstOrNull { it.uid == savedId }
            ?: playlists.filter { it.name == context.getString(R.string.kms_chip_saved) }.maxByOrNull { it.uid }
            ?: return NO_PLAYLIST
        if (found.uid != savedId) prefs.edit().putLong(PREF_ID, found.uid).apply()
        return found.uid
    }

    @JvmStatic
    fun playlistId(context: Context): Single<Long> {
        val app = context.applicationContext
        return Single.fromCallable { findPlaylist(app) }
            .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
    }

    @JvmStatic
    fun isSaved(context: Context, serviceId: Int, url: String): Single<Boolean> {
        val app = context.applicationContext
        return Single.fromCallable {
            val id = findPlaylist(app)
            id != NO_PLAYLIST && NewPipeDatabase.getInstance(app).playlistStreamDAO()
                .getOrderedStreamsOf(id).blockingFirst()
                .any { it.streamEntity.serviceId == serviceId && it.streamEntity.url == url }
        }.subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
    }

    /** Enregistre la vidéo, ou la retire si elle l'est déjà. Renvoie true si elle est maintenant enregistrée. */
    @JvmStatic
    fun toggle(context: Context, info: StreamInfo): Single<Boolean> {
        val app = context.applicationContext
        return Single.fromCallable { toggleNow(app, info) }
            .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
    }

    @Synchronized
    private fun toggleNow(context: Context, info: StreamInfo): Boolean {
        val database = NewPipeDatabase.getInstance(context)
        val manager = LocalPlaylistManager(database)
        val id = findPlaylist(context)
        if (id == NO_PLAYLIST) {
            manager.createPlaylist(context.getString(R.string.kms_chip_saved), listOf(StreamEntity(info)))
                .blockingGet()
            findPlaylist(context) // retient le numéro de la nouvelle liste
            return true
        }

        val dao = database.playlistStreamDAO()
        val before = dao.getOrderedStreamsOf(id).blockingFirst()
        val kept = before.filterNot {
            it.streamEntity.serviceId == info.serviceId && it.streamEntity.url == info.url
        }
        val nowSaved = kept.size == before.size
        if (nowSaved) {
            manager.appendToPlaylist(id, listOf(StreamEntity(info))).blockingGet()
            // la dernière vidéo enregistrée se place en haut de la liste
            val all = dao.getOrderedStreamsOf(id).blockingFirst().map { it.streamId }
            manager.updateJoin(id, listOf(all.last()) + all.dropLast(1)).blockingAwait()
        } else {
            manager.updateJoin(id, kept.map { it.streamId }).blockingAwait()
        }
        if (!manager.getIsPlaylistThumbnailPermanent(id)) {
            manager.changePlaylistThumbnail(id, manager.getAutomaticPlaylistThumbnailStreamId(id), false)
                .blockingGet()
        }
        return nowSaved
    }
}
