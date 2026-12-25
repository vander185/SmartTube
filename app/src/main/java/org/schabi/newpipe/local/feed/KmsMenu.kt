package org.schabi.newpipe.local.feed

import android.content.Context
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.json.JSONArray
import org.json.JSONObject
import org.schabi.newpipe.R

/** KMS : boutons du menu horizontal, avec l'ordre et le choix faits dans Paramètres > Personnaliser. */
object KmsMenu {
    const val ALL = "all"
    const val REELS = "reels"
    const val SAVED = "saved"
    const val DOWNLOADED = "downloaded"
    const val VIDEOS = "videos"
    const val LIVE = "live"
    const val UNWATCHED = "unwatched"
    const val MUSIC = "music"
    const val GAMING = "gaming"
    const val NEWS = "news"
    const val SPORT = "sport"
    const val COOKING = "cooking"
    const val CUSTOMIZE = "customize"
    private const val CUSTOM_PREFIX = "q:" // bouton ajouté par l'utilisateur : recherche de ce texte
    private const val PREF = "kms_horizontal_menu"

    /** @param name nom choisi par l'utilisateur pour un bouton de l'appli, null = nom d'origine */
    data class Entry(val id: String, var visible: Boolean = true, var name: String? = null)

    private val LABELS = linkedMapOf(
        ALL to R.string.kms_chip_all,
        REELS to R.string.kms_chip_reels,
        SAVED to R.string.kms_chip_saved,
        DOWNLOADED to R.string.kms_chip_downloaded,
        VIDEOS to R.string.kms_chip_videos,
        LIVE to R.string.kms_chip_live,
        UNWATCHED to R.string.kms_chip_unwatched,
        MUSIC to R.string.kms_chip_music,
        GAMING to R.string.kms_chip_gaming,
        NEWS to R.string.kms_chip_news,
        SPORT to R.string.kms_chip_sport,
        COOKING to R.string.kms_chip_cooking,
        CUSTOMIZE to R.string.kms_customize
    )

    fun customId(text: String) = CUSTOM_PREFIX + text
    fun isCustom(id: String) = id.startsWith(CUSTOM_PREFIX)
    fun customText(id: String) = id.removePrefix(CUSTOM_PREFIX)

    fun label(context: Context, entry: Entry): String =
        entry.name ?: LABELS[entry.id]?.let { context.getString(it) } ?: customText(entry.id)

    private fun prefs(context: Context) = PreferenceManager.getDefaultSharedPreferences(context)

    /** Contenu enregistré, pour savoir si le menu a changé */
    fun raw(context: Context): String = prefs(context).getString(PREF, null).orEmpty()

    fun load(context: Context): MutableList<Entry> {
        val entries = ArrayList<Entry>()
        try {
            val json = raw(context)
            if (json.isNotEmpty()) {
                val array = JSONArray(json)
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val id = item.getString("id")
                    if ((LABELS.containsKey(id) || isCustom(id)) && entries.none { it.id == id }) {
                        entries.add(Entry(id, item.optBoolean("on", true), item.optString("name").ifEmpty { null }))
                    }
                }
            }
        } catch (_: org.json.JSONException) {
            entries.clear()
        }
        // boutons d'une version plus récente de l'appli : ajoutés à la fin
        LABELS.keys.filter { id -> entries.none { it.id == id } }.forEach { entries.add(Entry(it)) }
        // « Tous » reste toujours affiché, sinon on ne pourrait plus enlever un filtre
        entries.first { it.id == ALL }.visible = true
        return entries
    }

    fun save(context: Context, entries: List<Entry>) {
        val array = JSONArray()
        entries.forEach { array.put(JSONObject().put("id", it.id).put("on", it.visible).putOpt("name", it.name)) }
        prefs(context).edit { putString(PREF, array.toString()) }
    }

    fun reset(context: Context) = prefs(context).edit { remove(PREF) }

    /**
     * Le bouton affiché [from] a été glissé à la place [to] (numéros parmi les boutons affichés).
     * Les boutons cachés gardent leur place dans la liste complète.
     */
    fun move(entries: List<Entry>, from: Int, to: Int): List<Entry> {
        val shown = entries.filter { it.visible }.toMutableList()
        if (from !in shown.indices || to !in shown.indices) return entries
        shown.add(to, shown.removeAt(from))
        val next = shown.iterator()
        return entries.map { if (it.visible) next.next() else it }
    }

    /**
     * Change le nom d'un bouton. Un bouton ajouté par l'utilisateur cherche ce qui est écrit dessus :
     * son nouveau nom est aussi sa nouvelle recherche.
     */
    fun rename(entries: List<Entry>, id: String, name: String): List<Entry> = entries.map {
        when {
            it.id != id -> it
            isCustom(id) -> Entry(customId(name), it.visible)
            else -> Entry(id, it.visible, name)
        }
    }
}
