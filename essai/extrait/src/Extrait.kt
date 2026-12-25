// Les vrais titres avec le vrai extracteur et le code de l'appli (KmsOriginalTitles), comparés à l'anglais d'avant
import com.grack.nanojson.JsonParser
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.util.KmsOriginalTitles
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

object Net : Downloader() {
    val client = OkHttpClient(); @Volatile var vrais = false; val changees = AtomicInteger(); val redemandees = AtomicInteger()
    override fun execute(r: org.schabi.newpipe.extractor.downloader.Request): Response {
        if ("/youtubei/v1/player" in r.url()) { // les machines d'essai n'ont pas droit aux vidéos : réponse inventée
            val id = Regex("\"videoId\":\"([^\"]+)\"").find(r.dataToSend()!!.decodeToString())!!.groupValues[1]
            return Response(200, "OK", emptyMap(), """{"playabilityStatus":{"status":"OK"},"videoDetails":{"videoId":"$id","title":"titre","lengthSeconds":"600","channelId":"UCxFddzDyfOslMAfG900Bvgw","author":"chaine","viewCount":"5","allowRatings":true,"thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/$id/hq.jpg","width":480,"height":360}]}},"microformat":{"playerMicroformatRenderer":{"category":"Howto & Style","uploadDate":"2026-12-01T10:00:00-08:00"}},"streamingData":{"formats":[{"itag":18,"url":"https://x.googlevideo.com/v","mimeType":"video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"","bitrate":500000,"width":640,"height":360,"contentLength":"1000","approxDurationMs":"600000"}],"adaptiveFormats":[]}}""", r.url())
        }
        val d = if (vrais) KmsOriginalTitles.ask(r.url(), r.dataToSend()) else null
        if (d != null) { val x = envoie(r, d); val t = if (x.responseCode() == 200) KmsOriginalTitles.read(x.responseBody()) else null; changees.incrementAndGet(); if (t != null) return Response(200, "OK", x.responseHeaders(), t, x.latestUrl()); redemandees.incrementAndGet(); println("   redemandé en anglais (${x.responseCode()}) ${r.url().take(60)}") }
        return envoie(r, r.dataToSend())
    }
    private fun envoie(r: org.schabi.newpipe.extractor.downloader.Request, data: ByteArray?): Response {
        val b = Request.Builder().url(r.url()).method(r.httpMethod(), data?.toRequestBody()).addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:153.0) Gecko/20100101 Firefox/153.0")
        r.headers().forEach { (k, v) -> b.removeHeader(k); v.forEach { b.addHeader(k, it) } }
        client.newCall(b.build()).execute().use { return Response(it.code, it.message, it.headers.toMultimap(), it.body?.string(), it.request.url.toString()) }
    }
}
val yt = ServiceList.YouTube
class Page(val items: List<InfoItem>, val errors: List<Throwable>, val note: String = "")
fun id(u: String) = u.substringAfter("v=").substringBefore('&').substringAfterLast('/')
fun oembed(i: String): String? = try { Net.client.newCall(Request.Builder().url("https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=$i").build()).execute().use { if (it.code != 200) null else JsonParser.`object`().from(it.body!!.string()).getString("title") } } catch (e: Exception) { null }
fun net(t: String) = t.trim().split(Regex("\\s+")).joinToString(" ")
fun cherche(q: String, f: List<String>) = SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(q, f, "")).let { i -> val suite = if (i.hasNextPage()) SearchInfo.getMoreItems(yt, yt.searchQHFactory.fromQuery(q, f, ""), i.nextPage) else null; Page(i.relatedItems + (suite?.items ?: emptyList()), i.errors + (suite?.errors ?: emptyList()), "suite ${suite?.items?.size}") }
fun chaine(u: String): Page { val c = ChannelInfo.getInfo(yt, u); val T = c.tabs.filter { t -> t.contentFilters.any { it in listOf("videos", "shorts", "livestreams", "playlists") } }.map { ChannelTabInfo.getInfo(yt, it) }; return Page(T.flatMap { it.relatedItems }, c.errors + T.flatMap { it.errors }, "${c.name} ${c.subscriberCount} abonnés, onglets ${c.tabs.map { it.contentFilters.first() }}, « ${c.description?.take(50)} »") }
fun video(i: String): Page { val s = StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$i"); return Page(s.relatedItems, s.errors, "${s.likeCount} j'aime, ${s.viewCount} vues, ${s.uploaderSubscriberCount} abonnés, âge ${s.ageLimit}, ${s.streamSegments.size} chapitres ${s.streamSegments.firstOrNull()?.title}, « ${s.description?.content?.take(60)?.replace("\n", " ")} », ${s.metaInfo.size} panneaux") }


fun commentaires(i: String): String { val c = org.schabi.newpipe.extractor.comments.CommentsInfo.getInfo(yt, "https://www.youtube.com/watch?v=$i"); return "${c.commentsCount} commentaires, coupés ${c.isCommentsDisabled}, page de ${c.relatedItems.size}, sans date ${c.relatedItems.count { it.uploadDate == null }}, 1er : ${c.relatedItems.firstOrNull()?.textualUploadDate} ${c.relatedItems.firstOrNull()?.likeCount} j'aime, erreurs ${c.errors.size}" }
val RESTE = Regex("(?i)\\b(imiksi|amavidiyo|ukubukwa|kubukwa|ababhalisile|edlule|ezedlule|bukhoma|ividiyo|isiteshi|abalindile|obukele|kuhlelelwe|okuseza)\\b")

fun main() {
    NewPipe.init(Net, Localization("fr", "BE"), ContentCountry("BE"))
    val ex = Executors.newFixedThreadPool(6)
    val sources = listOf("recette tajine", "galaxy s26 ultra", "شهيوات", "actualités belgique", "vaccin covid", "nasa live", "minecraft", "quran", "football résumé", "documentaire animaux", "premiere bande annonce", "lofi", "news", "cocomelon", "humour").map { q -> ex.submit<List<String>> { try { cherche(q, emptyList()).items.filterIsInstance<StreamInfoItem>().map { id(it.url) }.take(9) } catch (e: Exception) { println("$q $e"); emptyList() } } }.flatMap { it.get() }.distinct()
    println("${sources.size} pages de vidéos")
    class Fiche(val i: String, val s: StreamInfo?, val e: String?)
    fun fiches() = sources.map { i -> ex.submit<Fiche> { try { Fiche(i, StreamInfo.getInfo(yt, "https://www.youtube.com/watch?v=$i"), null) } catch (e: Exception) { Fiche(i, null, e.toString().take(160)) } } }.map { it.get() }
    Net.vrais = false; val A = fiches(); Net.vrais = true; val Z = fiches(); println("${Net.changees} demandes changées, ${Net.redemandees} redemandées"); var bon = 0
    A.zip(Z).forEach { (a, z) ->
        if (a.s == null || z.s == null) { println("  ${a.i} | ${a.e} | ${z.e}"); return@forEach }
        val f = { s: StreamInfo -> "aime ${s.likeCount} | vues ${s.viewCount} | abonnés ${s.uploaderSubscriberCount} | âge ${s.ageLimit} | chapitres ${s.streamSegments.size} | chaîne ${s.uploaderName} | vérifiée ${s.isUploaderVerified} | panneaux ${s.metaInfo.size} | erreurs ${s.errors.map { it.message?.take(90) }.distinct()} | similaires ${s.relatedItems.size}" }
        val x = f(a.s).replace(Regex("similaires \\d+"), ""); val y = f(z.s).replace(Regex("similaires \\d+"), "")
        if (x == y && z.s.relatedItems.isNotEmpty() == a.s.relatedItems.isNotEmpty()) bon++ else println("  DIFFÉRENT ${a.i}\n     ${f(a.s)}\n     ${f(z.s)}")
    }
    println("pages identiques : $bon sur ${A.size}")
    val tous = Z.flatMap { it.s?.relatedItems ?: emptyList() }; println("similaires : ${tous.size}, sans date ${tous.filterIsInstance<StreamInfoItem>().count { it.uploadDate == null && !it.streamType.name.contains("LIVE") }}, à venir ${tous.filterIsInstance<StreamInfoItem>().count { it.contentAvailability.name == "UPCOMING" }}, textes restés en zoulou : ${tous.map { it.name + " / " + ((it as? StreamInfoItem)?.let { s -> s.uploaderName + " / " + s.textualUploadDate } ?: "") }.filter { RESTE.containsMatchIn(it) }.take(8)}")
    val c = listOf("0yVOub4EvmU", "nfHRMqqO578", "UGsvfsrP2fo", "o6muwQTMGxY", "6kLq3WMV1nU", "Tq92D6wQ1mg")
    for (v in listOf(false, true)) { Net.vrais = v; println("== ${if (v) "vrais titres" else "avant"}")
        c.forEach { i -> println("  commentaires $i : " + try { commentaires(i) } catch (e: Exception) { e.toString().take(150) }) }
        c.take(4).forEach { i -> println("  mix $i : " + try { val p = PlaylistInfo.getInfo(yt, "https://www.youtube.com/watch?v=$i&list=RD$i"); "${p.name}, ${p.relatedItems.size} vidéos, ${p.streamCount}" } catch (e: Exception) { e.toString().take(150) }) }
        listOf("UCGC2GkVvvkgyyLhpv4bOKmg", "UC0000000000000000000000").forEach { u -> println("  chaîne fermée : " + try { chaine("https://www.youtube.com/channel/$u").note } catch (e: Exception) { e.toString().take(170) }) }
        println("  chaîne à venir : " + try { val p = chaine("https://www.youtube.com/channel/UCLA_DiR1FfKNvjuUpBHmylQ"); p.items.filterIsInstance<StreamInfoItem>().filter { it.contentAvailability.name == "UPCOMING" }.map { "${it.name} | ${it.textualUploadDate} | ${it.uploadDate?.instant}" }.toString() + " erreurs " + p.errors.map { it.message?.take(100) }.distinct() } catch (e: Exception) { e.toString().take(170) })
    }
    Net.vrais = false; val listes = listOf("best songs 2012", "top hits 2015", "rap français 2016", "funny videos 2014", "football highlights 2018", "anasheed", "recettes").map { q -> ex.submit<List<String>> { cherche(q, listOf("playlists")).items.map { it.url }.take(12) } }.flatMap { try { it.get() } catch (e: Exception) { println(e); emptyList() } }.distinct()
    fun lit(u: String) = try { PlaylistInfo.getInfo(yt, u) } catch (e: Exception) { println("  $u ${e.toString().take(140)}"); null }
    val L1 = listes.map { u -> ex.submit<PlaylistInfo?> { lit(u) } }.map { it.get() }; Net.vrais = true; val L2 = listes.map { u -> ex.submit<PlaylistInfo?> { lit(u) } }.map { it.get() }; var pareil = 0
    L1.zip(L2).forEach { (a, z) -> if (a == null || z == null) return@forEach; if (a.name == z.name && a.streamCount == z.streamCount && a.relatedItems.map { it.url } == z.relatedItems.map { it.url } && a.errors.size == z.errors.size) pareil++ else println("  liste ${a.name} → ${z.name} | ${a.streamCount} ${z.streamCount} | ${a.relatedItems.size} ${z.relatedItems.size} | ${z.relatedItems.map { it.name }.filter { it.startsWith("[") }.take(3)} | ${z.errors.map { it.message?.take(90) }.distinct().take(2)}") }
    println("listes identiques : $pareil sur ${listes.size} ; textes restés en zoulou : ${L2.filterNotNull().flatMap { l -> l.relatedItems.map { it.name } + l.name }.filter { RESTE.containsMatchIn(it) }.take(6)}")
    ex.shutdown()
}
