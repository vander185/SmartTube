package org.schabi.newpipe.download

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.core.content.edit
import java.io.File
import java.net.URI
import java.util.Locale
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.extractor.stream.StreamInfo
import us.shandian.giga.get.FinishedMission
import us.shandian.giga.get.sqlite.FinishedMissionStore

/**
 * KMS : vidéos téléchargées (page et widget « Vidéos KMS »).
 * Les fichiers restent gérés par le service de téléchargement ; ici on retient seulement les catégories,
 * le tri et le nom de la chaîne. Une vidéo est reconnue à l'adresse de son fichier.
 */
object KmsDownloads {
    private const val TAG = "KmsDownloads"
    private const val PREFS = "kms_downloads"
    private const val PREF_CATEGORIES = "categories"
    private const val PREF_REMOVED = "removed_categories"
    private const val PREF_OF = "category_of"
    private const val PREF_CHANNELS = "channels"
    private const val PREF_SORT = "sort"
    private const val THUMB_WIDTH = 480

    enum class Sort(@StringRes val label: Int) {
        NEWEST(R.string.kms_dl_sort_newest),
        OLDEST(R.string.kms_dl_sort_oldest),
        NAME(R.string.kms_dl_sort_name),
        CHANNEL(R.string.kms_dl_sort_channel),
        SIZE(R.string.kms_dl_sort_size)
    }

    class Item(
        val mission: FinishedMission,
        val key: String,
        val title: String,
        val channel: String,
        val category: String?,
        val mime: String
    ) {
        val isAudio get() = mime.startsWith("audio/")
    }

    class Preview(val bitmap: Bitmap?, val seconds: Long)

    // catégorie YouTube d'une vidéo -> catégorie proposée ; les autres (« People & Blogs »…) sont trop vagues
    private val AUTOMATIC = mapOf(
        "Music" to R.string.kms_chip_music,
        "Gaming" to R.string.kms_chip_gaming,
        "News & Politics" to R.string.kms_chip_news,
        "Sports" to R.string.kms_chip_sport,
        "Film & Animation" to R.string.kms_dl_cat_films,
        "Education" to R.string.kms_dl_cat_education,
        "Science & Technology" to R.string.kms_dl_cat_science,
        "Comedy" to R.string.kms_dl_cat_comedy,
        "Howto & Style" to R.string.kms_dl_cat_howto,
        "Travel & Events" to R.string.kms_dl_cat_travel,
        "Autos & Vehicles" to R.string.kms_dl_cat_cars,
        "Pets & Animals" to R.string.kms_dl_cat_animals
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun readList(context: Context, name: String): MutableList<String> = try {
        val array = JSONArray(prefs(context).getString(name, "[]"))
        MutableList(array.length()) { array.getString(it) }
    } catch (_: JSONException) {
        mutableListOf()
    }

    private fun readMap(context: Context, name: String): JSONObject = try {
        JSONObject(prefs(context).getString(name, "{}").orEmpty())
    } catch (_: JSONException) {
        JSONObject()
    }

    private fun write(context: Context, name: String, value: Any) =
        prefs(context).edit { putString(name, value.toString()) }

    // --- Catégories ---

    fun categories(context: Context): List<String> = readList(context, PREF_CATEGORIES)

    private fun find(list: List<String>, name: String) = list.firstOrNull { it.equals(name, ignoreCase = true) }

    /** Ajoute la catégorie si besoin et renvoie son nom exact. */
    @Synchronized
    fun addCategory(context: Context, name: String): String {
        val all = readList(context, PREF_CATEGORIES)
        find(all, name)?.let { return it }
        write(context, PREF_CATEGORIES, JSONArray(all + name))
        write(context, PREF_REMOVED, JSONArray(readList(context, PREF_REMOVED).filterNot { it.equals(name, true) }))
        return name
    }

    /** La catégorie numéro [from] passe à la place [to]. */
    @Synchronized
    fun moveCategory(context: Context, from: Int, to: Int) {
        val all = readList(context, PREF_CATEGORIES)
        if (from !in all.indices || to !in all.indices) return
        all.add(to, all.removeAt(from))
        write(context, PREF_CATEGORIES, JSONArray(all))
    }

    /** Renvoie false si une autre catégorie porte déjà ce nom. */
    @Synchronized
    fun renameCategory(context: Context, old: String, new: String): Boolean {
        val all = readList(context, PREF_CATEGORIES)
        if (all.any { it != old && it.equals(new, ignoreCase = true) }) return false
        write(context, PREF_CATEGORIES, JSONArray(all.map { if (it == old) new else it }))
        val of = readMap(context, PREF_OF)
        of.keys().asSequence().toList().forEach { if (of.getString(it) == old) of.put(it, new) }
        write(context, PREF_OF, of)
        return true
    }

    /** Enlève la catégorie ; ses vidéos restent, sans catégorie. */
    @Synchronized
    fun removeCategory(context: Context, name: String) {
        write(context, PREF_CATEGORIES, JSONArray(readList(context, PREF_CATEGORIES).filter { it != name }))
        // retenue pour que le classement automatique ne la recrée pas
        write(context, PREF_REMOVED, JSONArray((readList(context, PREF_REMOVED) + name).distinct()))
        val of = readMap(context, PREF_OF)
        of.keys().asSequence().toList().forEach { if (of.getString(it) == name) of.remove(it) }
        write(context, PREF_OF, of)
    }

    @Synchronized
    fun setCategory(context: Context, keys: Collection<String>, category: String?) {
        val of = readMap(context, PREF_OF)
        keys.forEach { if (category == null) of.remove(it) else of.put(it, category) }
        write(context, PREF_OF, of)
    }

    /** Oublie ce qui est retenu sur des vidéos supprimées. */
    @Synchronized
    fun forget(context: Context, keys: Collection<String>) {
        listOf(PREF_OF, PREF_CHANNELS).forEach { name ->
            val map = readMap(context, name)
            keys.forEach { map.remove(it) }
            write(context, name, map)
        }
    }

    /**
     * Catégorie proposée pour une vidéo si YouTube donne un sujet clair, sinon null. Elle n'existe
     * peut-être pas encore ; une catégorie supprimée par l'utilisateur n'est plus proposée.
     */
    fun suggested(context: Context, info: StreamInfo): String? {
        val category = AUTOMATIC[info.category]?.let { context.getString(it) } ?: return null
        if (find(readList(context, PREF_REMOVED), category) != null) return null
        return find(readList(context, PREF_CATEGORIES), category) ?: category
    }

    /**
     * Range un téléchargement qui va commencer dans la catégorie choisie, créée si besoin. null = sans
     * catégorie : c'est retenu aussi, pour que le classement automatique ne décide pas à la place.
     */
    @JvmStatic
    @Synchronized
    fun choose(context: Context, file: Uri, category: String?) {
        val name = category?.let { addCategory(context, it) }.orEmpty()
        write(context, PREF_OF, readMap(context, PREF_OF).put(file.toString(), name))
    }

    /** Au début d'un téléchargement : retient la chaîne, et la catégorie si rien n'a été choisi. */
    @JvmStatic
    @Synchronized
    fun remember(context: Context, file: Uri, info: StreamInfo) {
        val key = file.toString()
        write(context, PREF_CHANNELS, readMap(context, PREF_CHANNELS).put(key, info.uploaderName.orEmpty()))
        if (readMap(context, PREF_OF).has(key)) return
        suggested(context, info)?.let { setCategory(context, listOf(key), addCategory(context, it)) }
    }

    // --- Tri ---

    fun sort(context: Context): Sort =
        Sort.entries.firstOrNull { it.name == prefs(context).getString(PREF_SORT, null) } ?: Sort.NEWEST

    fun setSort(context: Context, sort: Sort) = prefs(context).edit { putString(PREF_SORT, sort.name) }

    private fun sorted(items: List<Item>, sort: Sort): List<Item> = when (sort) {
        Sort.NEWEST -> items.sortedByDescending { it.mission.timestamp }
        Sort.OLDEST -> items.sortedBy { it.mission.timestamp }
        Sort.NAME -> items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
        // les vidéos dont on ne connaît pas la chaîne vont à la fin
        Sort.CHANNEL -> items.sortedWith(
            compareBy<Item> { it.channel.isEmpty() }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.channel }
                .thenByDescending { it.mission.timestamp }
        )
        Sort.SIZE -> items.sortedByDescending { it.mission.length }
    }

    // --- Liste des vidéos (à ne pas appeler depuis le fil principal) ---

    fun items(context: Context, missions: List<FinishedMission>): List<Item> {
        val of = readMap(context, PREF_OF)
        val channels = readMap(context, PREF_CHANNELS)
        val list = missions.mapNotNull { mission ->
            val storage = mission.storage
            if (mission.kind == 's' || storage == null || storage.isInvalid || !storage.existsAsFile()) {
                return@mapNotNull null
            }
            val key = storage.uri.toString()
            val name = storage.name.orEmpty()
            Item(
                mission, key, name.substringBeforeLast('.').ifEmpty { name }, channels.optString(key),
                of.optString(key).ifEmpty { null }, mimeType(name, storage.type, mission.kind)
            )
        }
        return sorted(list, sort(context))
    }

    /** Pour le widget : lit la liste sans démarrer le service de téléchargement. */
    fun loadForWidget(context: Context): List<Item> {
        val store = FinishedMissionStore(context)
        return try {
            items(context, store.loadFinishedMissions()).sortedByDescending { it.mission.timestamp }
        } finally {
            store.close()
        }
    }

    private fun mimeType(name: String, type: String?, kind: Char): String {
        val known = type?.takeIf { it.startsWith("video/") || it.startsWith("audio/") }
        val guessed = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase(Locale.ROOT))
        // un fichier son peut finir par .mp4 ou .webm : le choix fait au téléchargement passe avant
        return when {
            kind == 'a' && known?.startsWith("audio/") != true ->
                guessed?.takeIf { it.startsWith("audio/") } ?: "audio/*"
            else -> known ?: guessed ?: "video/*"
        }
    }

    // --- Ouvrir et partager ---

    private fun shareable(context: Context, item: Item): Uri {
        val uri = item.mission.storage.uri
        if (!item.mission.storage.isDirect) return uri
        return FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".provider", File(URI.create(uri.toString())))
    }

    fun viewIntent(context: Context, item: Item): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(shareable(context, item), item.mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun shareIntent(context: Context, items: List<Item>): Intent {
        val uris = items.mapTo(ArrayList()) { shareable(context, it) }
        val type = items.map { it.mime }.distinct().singleOrNull()
            ?: if (items.all { it.isAudio }) "audio/*" else if (items.none { it.isAudio }) "video/*" else "*/*"
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        return Intent.createChooser(
            intent.setType(type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null
        )
    }

    // --- Image et durée, lues dans le fichier puis gardées en cache ---

    fun preview(context: Context, item: Item): Preview {
        val dir = File(context.cacheDir, "kms_thumbs")
        val base = Integer.toHexString(item.key.hashCode()) + "_" + item.mission.length + "_" + item.mission.timestamp
        val image = File(dir, "$base.jpg")
        val info = File(dir, "$base.txt")
        if (info.isFile) {
            val bitmap = if (image.isFile) BitmapFactory.decodeFile(image.path) else null
            return Preview(bitmap, info.readText().toLongOrNull() ?: 0L)
        }
        val retriever = MediaMetadataRetriever()
        try {
            val uri = item.mission.storage.uri
            if (item.mission.storage.isDirect) {
                retriever.setDataSource(File(URI.create(uri.toString())).path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val millis = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val bitmap = if (item.isAudio) {
                retriever.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.let(::shrink)
            } else {
                frame(retriever, minOf(millis / 10, 10_000L) * 1000L)
            }
            dir.mkdirs()
            bitmap?.let { b -> image.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 85, it) } }
            info.writeText((millis / 1000).toString())
            return Preview(bitmap, millis / 1000)
        } catch (e: Exception) { // fichier abîmé ou format inconnu du téléphone
            Log.w(TAG, "preview", e)
            return Preview(null, 0L)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun frame(retriever: MediaMetadataRetriever, micros: Long): Bitmap? {
        val option = MediaMetadataRetriever.OPTION_CLOSEST_SYNC
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            return retriever.getScaledFrameAtTime(micros, option, THUMB_WIDTH, THUMB_WIDTH)
        }
        return retriever.getFrameAtTime(micros, option)?.let(::shrink)
    }

    private fun shrink(bitmap: Bitmap): Bitmap {
        if (bitmap.width <= THUMB_WIDTH) return bitmap
        return Bitmap.createScaledBitmap(bitmap, THUMB_WIDTH, maxOf(1, bitmap.height * THUMB_WIDTH / bitmap.width), true)
    }
}
