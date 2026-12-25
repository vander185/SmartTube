package org.schabi.newpipe.local.feed

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.schabi.newpipe.extractor.stream.StreamInfo

/**
 * KMS : mots-clés (« recette », « cuisine marocaine »…) des dernières vidéos regardées. L'historique ne
 * garde que les titres. Reste sur le téléphone, et suit l'historique : ce qui y est effacé l'est ici.
 */
object KmsWatchedTags {
    private const val PREFS = "kms_watched_tags"
    private const val KEY = "tags"
    private const val MAX_VIDEOS = 200
    private const val MAX_TAGS = 10

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(context: Context): JSONObject = try {
        JSONObject(prefs(context).getString(KEY, null) ?: "{}")
    } catch (_: JSONException) {
        JSONObject()
    }

    /** À appeler quand une vidéo est ajoutée à l'historique. */
    @Synchronized
    fun remember(context: Context, info: StreamInfo) {
        val channel = info.uploaderName.orEmpty()
        val tags = info.tags.map { it.trim() }
            .filter { it.length in 3..40 && !it.equals(channel, ignoreCase = true) }
            .distinctBy { it.lowercase() }.take(MAX_TAGS)
        if (tags.isEmpty()) return
        val all = read(context)
        val id = KmsInterests.videoId(info.url)
        all.remove(id) // remis à la fin : c'est maintenant la plus récente
        all.put(id, JSONArray(tags))
        val old = all.keys().asSequence().toList()
        old.dropLast(MAX_VIDEOS).forEach { all.remove(it) }
        prefs(context).edit { putString(KEY, all.toString()) }
    }

    /** @param history numéros des vidéos de l'historique : les mots-clés des autres sont effacés */
    @Synchronized
    fun load(context: Context, history: Set<String>): Map<String, List<String>> {
        val all = read(context)
        val gone = all.keys().asSequence().filter { it !in history }.toList()
        if (gone.isNotEmpty()) {
            gone.forEach { all.remove(it) }
            prefs(context).edit { putString(KEY, all.toString()) }
        }
        return all.keys().asSequence().toList().associateWith { id ->
            val tags = all.optJSONArray(id) ?: JSONArray()
            List(tags.length()) { tags.optString(it) }.filter { it.isNotEmpty() }
        }
    }
}
