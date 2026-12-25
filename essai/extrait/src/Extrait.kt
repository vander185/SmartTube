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

fun main() {
    NewPipe.init(Net, Localization("fr", "BE"), ContentCountry("BE"))
    val D = LinkedHashMap<String, () -> Page>()
    listOf("recette tajine", "recette facile four", "galaxy s26 ultra", "شهيوات مغربية", "astuce téléphone", "actualités belgique", "vaccin covid", "élection président").forEach { q -> D["V $q"] = { cherche(q, listOf("videos")) } }
    listOf("choumicha", "mrbeast", "lofi").forEach { q -> D["TOUT $q"] = { cherche(q, emptyList()) } }
    listOf("UCxFddzDyfOslMAfG900Bvgw", "UC6joDErOGcFJC1vHNSfsYQg", "UCBJycsmduvYEL83R_U4JriQ", "UC6gp7J28ytBm_u9rxXICDAA", "UCSJ4gkVC6NrvII8umztf0Ow").forEach { u -> D["CHAÎNE $u"] = { chaine("https://www.youtube.com/channel/$u") } }
    D["LISTE"] = { val p = PlaylistInfo.getInfo(yt, "https://www.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI"); Page(p.relatedItems, p.errors, "${p.name} ${p.streamCount}") }
    D["DIRECT"] = { val k = yt.kioskList; val e = k.getExtractorById("live", null); e.fetchPage(); val i = KioskInfo.getInfo(e); Page(i.relatedItems, i.errors) }
    listOf("UGsvfsrP2fo", "0yVOub4EvmU", "WfVAYkuqzJI", "nfHRMqqO578", "jfKfPfyJRdk", "o6muwQTMGxY", "HtVdAasjOgU", "6kLq3WMV1nU", "Tq92D6wQ1mg").forEach { i -> D["VIDÉO $i"] = { video(i) } }
    val ex = Executors.newFixedThreadPool(5); val R = ConcurrentHashMap<Pair<Boolean, String>, Page>()
    for (v in listOf(false, true)) { Net.vrais = v; D.map { (n, f) -> ex.submit { for (k in 0..1) try { R[v to n] = f(); break } catch (e: Exception) { println("échec ${if (v) "vrais titres" else "anglais"} $n : ${e.toString().take(170)}"); Thread.sleep(1500) } } }.forEach { it.get() } }
    val S = { p: Page? -> p?.items?.filterIsInstance<StreamInfoItem>() ?: emptyList() }
    val ids = R.values.flatMap { S(it) }.map { id(it.url) }.distinct(); val O = ConcurrentHashMap<String, String>(); ids.map { i -> ex.submit { oembed(i)?.let { O[i] = it } } }.forEach { it.get() }
    println("${ids.size} vidéos, ${O.size} titres d'origine ; ${Net.changees} demandes changées, ${Net.redemandees} redemandées")
    for (v in listOf(false, true)) {
        println("\n########## ${if (v) "VRAIS TITRES" else "AVANT"}"); var b = 0; var n = 0
        for (k in D.keys) {
            val p = R[v to k] ?: continue; val s = S(p); val c = s.filter { O.containsKey(id(it.url)) }; val g = c.count { net(it.name) == net(O[id(it.url)]!!) }; b += g; n += c.size; val ref = S(R[false to k]).associateBy { id(it.url) }; val m = s.filter { !it.isShortFormContent && ref.containsKey(id(it.url)) }
            val dates = m.count { val x = it.uploadDate; val y = ref[id(it.url)]!!.uploadDate; if (x == null || y == null) (x == null) == (y == null) else abs(Duration.between(x.instant, y.instant).toHours()).let { h -> h <= 26 || h * 10 <= abs(Duration.between(y.instant, Instant.now()).toHours()) } }
            val vues = m.count { val x = it.viewCount; val y = ref[id(it.url)]!!.viewCount; x == y || (x > 0 && y > 0 && abs(x - y) * 20 <= y) }
            println("%-34s titres d'origine %3d/%3d | sans date %d | mêmes vidéos %d : dates justes %d, vues justes %d | directs %d | courts %d | chaînes %s | erreurs %d %s | %s".format(k.take(34), g, c.size, s.count { it.uploadDate == null && !it.isShortFormContent }, m.size, dates, vues, s.count { it.streamType.name.contains("LIVE") }, s.count { it.isShortFormContent }, p.items.filterIsInstance<ChannelInfoItem>().map { it.subscriberCount }.take(3), p.errors.size, p.errors.map { it.message?.take(80) }.distinct().take(2), p.note.take(230)))
        }
        println("TOTAL $b/$n")
    }
    ex.shutdown()
}
