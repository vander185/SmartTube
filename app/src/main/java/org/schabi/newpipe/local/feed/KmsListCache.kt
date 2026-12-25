package org.schabi.newpipe.local.feed

import android.content.Context
import android.util.Log
import java.io.File
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/**
 * KMS : garde sur le téléphone les dernières suggestions et les derniers Reels trouvés, pour les montrer
 * dès l'ouverture de l'appli au lieu d'attendre la réponse de YouTube. À appeler hors du fil principal.
 */
object KmsListCache {
    class Saved(val time: Long, val items: List<StreamInfoItem>)

    private fun file(context: Context, name: String) = File(context.cacheDir, "kms_list_$name")

    fun save(context: Context, name: String, items: List<StreamInfoItem>) {
        try {
            ObjectOutputStream(file(context, name).outputStream().buffered()).use {
                it.writeLong(System.currentTimeMillis())
                it.writeObject(ArrayList(items))
            }
        } catch (e: Exception) { // plus de place, format changé… : ce sera cherché de nouveau
            Log.w("KmsListCache", "save $name", e)
            file(context, name).delete()
        }
    }

    fun read(context: Context, name: String, maxAgeMillis: Long): Saved? {
        val file = file(context, name)
        if (!file.isFile) return null
        return try {
            ObjectInputStream(file.inputStream().buffered()).use {
                val time = it.readLong()
                val items = (it.readObject() as List<*>).filterIsInstance<StreamInfoItem>()
                Saved(time, items).takeIf { System.currentTimeMillis() - time in 0..maxAgeMillis && items.isNotEmpty() }
            }
        } catch (e: Exception) { // écrit par une autre version de l'appli
            Log.w("KmsListCache", "read $name", e)
            file.delete()
            null
        }
    }
}
