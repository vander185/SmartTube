package org.schabi.newpipe.local.feed

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonWriter
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.utils.Utils

/**
 * KMS : cherche des Reels (Shorts de YouTube) sur un sujet. La recherche normale de l'appli ne lit que
 * les vidéos longues, elle passe par-dessus les Shorts.
 */
object KmsReelSearch {
    // filtre « Shorts » de la recherche de YouTube, sans correction automatique des mots cherchés
    private const val SHORTS = "EgIQCfABAQ%3D%3D"

    /** À appeler hors du fil principal. */
    fun search(query: String, filter: String = SHORTS): List<StreamInfoItem> {
        val youtube = ServiceList.YouTube
        val body = YoutubeParsingHelper.prepareDesktopJsonBuilder(youtube.localization, youtube.contentCountry)
            .value("query", query)
            .value("params", filter)
            .done()
        val answer = YoutubeParsingHelper
            .getJsonPostResponse("search", JsonWriter.string(body).toByteArray(), youtube.localization)
        val found = LinkedHashMap<String, StreamInfoItem>()
        collect(answer.getObject("contents"), found)
        return found.values.toList()
    }

    /** Les Shorts sont rangés à des endroits qui changent souvent : on les cherche partout dans la réponse. */
    private fun collect(node: Any?, found: MutableMap<String, StreamInfoItem>) {
        when (node) {
            is JsonArray -> node.forEach { collect(it, found) }

            is JsonObject -> node.forEach { (name, value) ->
                val item = if (value !is JsonObject) {
                    null
                } else {
                    when (name) {
                        "shortsLockupViewModel" -> fromLockup(value)
                        "reelItemRenderer" -> fromReelItem(value)
                        "videoRenderer" -> fromVideo(value)
                        else -> null
                    }
                }
                if (item != null) found.putIfAbsent(item.url, item) else collect(value, found)
            }
        }
    }

    private fun fromLockup(short: JsonObject): StreamInfoItem? {
        val id = short.getObject("onTap").getObject("innertubeCommand").getObject("reelWatchEndpoint")
            .getString("videoId") ?: return null
        val texts = short.getObject("overlayMetadata")
        val title = texts.getObject("primaryText").getString("content") ?: return null
        val views = texts.getObject("secondRow").getArray("metadataParts").getObject(0).getObject("text")
            .getString("content") ?: texts.getObject("secondaryText").getString("content")
        val images = if (short.has("thumbnail")) {
            short.getObject("thumbnail").getArray("sources")
        } else {
            short.getObject("thumbnailViewModel").getObject("thumbnailViewModel").getObject("image").getArray("sources")
        }
        return item(id, title, views, images)
    }

    private fun fromReelItem(short: JsonObject): StreamInfoItem? {
        val id = short.getString("videoId") ?: return null
        val title = YoutubeParsingHelper.getTextFromObject(short.getObject("headline")) ?: return null
        val views = YoutubeParsingHelper.getTextFromObject(short.getObject("viewCountText"))
        return item(id, title, views, short.getObject("thumbnail").getArray("thumbnails"))
    }

    private fun fromVideo(video: JsonObject): StreamInfoItem? {
        val id = video.getObject("navigationEndpoint").getObject("reelWatchEndpoint")
            .getString("videoId") ?: return null
        val title = YoutubeParsingHelper.getTextFromObject(video.getObject("title")) ?: return null
        val views = YoutubeParsingHelper.getTextFromObject(video.getObject("shortViewCountText"))
        val owner = video.getObject("ownerText")
        return item(id, title, views, video.getObject("thumbnail").getArray("thumbnails")).apply {
            uploaderName = YoutubeParsingHelper.getTextFromObject(owner)
            uploaderUrl = owner.getArray("runs").getObject(0).getObject("navigationEndpoint")
                .getObject("browseEndpoint").getString("browseId")?.let { "https://www.youtube.com/channel/$it" }
        }
    }

    private fun item(id: String, title: String, views: String?, images: JsonArray) = StreamInfoItem(
        ServiceList.YouTube.serviceId, "https://www.youtube.com/watch?v=$id", title, StreamType.VIDEO_STREAM
    ).apply {
        isShortFormContent = true
        duration = -1
        viewCount = views?.let { runCatching { Utils.mixedNumberWordToLong(it) }.getOrNull() } ?: -1L
        thumbnails = images.filterIsInstance<JsonObject>().mapNotNull { image ->
            val url = image.getString("url") ?: return@mapNotNull null
            val height = image.getInt("height", Image.HEIGHT_UNKNOWN)
            Image(
                if (url.startsWith("//")) "https:$url" else url, height,
                image.getInt("width", Image.WIDTH_UNKNOWN), Image.ResolutionLevel.fromHeight(height)
            )
        }
    }
}
