// Dans quelle langue interroger YouTube pour avoir les titres d'origine, que l'extracteur sache encore lire ?
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

object Net : Downloader() {
    val client = OkHttpClient()
    override fun execute(r: org.schabi.newpipe.extractor.downloader.Request): Response {
        val b = Request.Builder().url(r.url()).method(r.httpMethod(), r.dataToSend()?.toRequestBody())
            .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0")
        r.headers().forEach { (k, v) -> b.removeHeader(k); v.forEach { b.addHeader(k, it) } }
        client.newCall(b.build()).execute().use { return Response(it.code, it.message, it.headers.toMultimap(), it.body?.string(), it.request.url.toString()) }
    }
}
val yt = ServiceList.YouTube
class Page(val items: List<InfoItem>, val errors: List<Throwable>)
fun cherche(q: String, l: Localization, filtre: List<String>): Page { val e = yt.getSearchExtractor(yt.searchQHFactory.fromQuery(q, filtre, "")); e.forceLocalization(l); e.fetchPage(); val i = SearchInfo.getInfo(e); return Page(i.relatedItems, i.errors) }
fun onglet(url: String, tab: String, l: Localization): Page { val e = yt.getChannelTabExtractor(yt.channelTabLHFactory.fromQuery(yt.channelLHFactory.getId(url), listOf(tab), "")); e.forceLocalization(l); e.fetchPage(); val i = ChannelTabInfo.getInfo(e); return Page(i.relatedItems, i.errors) }
fun id(u: String) = u.substringAfter("v=").substringBefore('&').substringAfterLast('/')
fun oembed(i: String): String? = try { Net.client.newCall(Request.Builder().url("https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=$i").build()).execute().use { if (it.code != 200) null else com.grack.nanojson.JsonParser.`object`().from(it.body!!.string()).getString("title") } } catch (e: Exception) { null }
fun net(t: String) = t.trim().split(Regex("\\s+")).joinToString(" ")

fun main() {
    NewPipe.init(Net, Localization("fr", "BE"), ContentCountry("BE"))
    val langues = "en-GB zu sw is af eu gl et lv mk az hy mn ky am lo si sq kk ka no da fi ca".split(" ")
    val base = Localization("en", "GB"); val chaines = LinkedHashMap<String, String>()
    listOf("Laurent Mariotte recette" to "Mariotte", "01net test smartphone" to "01net", "Marques Brownlee review" to "Brownlee", "مطبخ أم وليد" to "وليد", "Choumicha" to "houmicha").forEach { (q, n) ->
        val x = cherche(q, base, listOf("videos")).items.filterIsInstance<StreamInfoItem>().firstOrNull { it.uploaderName?.contains(n, true) == true }; if (x != null) chaines[x.uploaderName] = x.uploaderUrl }
    println("chaînes : $chaines")
    val demandes = LinkedHashMap<String, (Localization) -> Page>()
    listOf("recette tajine", "recette facile four", "galaxy s26 ultra", "شهيوات مغربية", "astuce téléphone").forEach { q -> demandes["V $q"] = { l -> cherche(q, l, listOf("videos")) } }
    listOf("choumicha", "mrbeast").forEach { q -> demandes["TOUT $q"] = { l -> cherche(q, l, emptyList()) } }
    chaines.values.forEach { u -> demandes["ONGLET $u"] = { l -> onglet(u, "videos", l) } }; demandes["SHORTS"] = { l -> onglet(chaines.values.first(), "shorts", l) }
    val ex = Executors.newFixedThreadPool(5); val R = ConcurrentHashMap<Pair<String, String>, Page>(); val rate = ConcurrentHashMap<String, String>()
    langues.flatMap { l -> demandes.map { (n, f) -> ex.submit { val loc = if (l == "en-GB") base else Localization(l, null); for (k in 0..2) try { R[l to n] = f(loc); break } catch (e: Exception) { rate["$l $n"] = e.toString().take(150); Thread.sleep(1500L * (k + 1)) } } } }.forEach { it.get() }
    rate.filterKeys { k -> R.keys.none { "${it.first} ${it.second}" == k } }.forEach { if (it.key.contains("SHORTS")) println("échec $it") }
    val ids = R.values.flatMap { p -> p.items.filterIsInstance<StreamInfoItem>().map { id(it.url) } }.distinct(); val O = ConcurrentHashMap<String, String>()
    ids.map { i -> ex.submit { oembed(i)?.let { O[i] = it } } }.forEach { it.get() }; println("${ids.size} vidéos, ${O.size} titres d'origine")
    val ref = HashMap<String, StreamInfoItem>(); demandes.keys.forEach { n -> R["en-GB" to n]?.items?.filterIsInstance<StreamInfoItem>()?.forEach { ref[id(it.url)] = it } }
    for (l in langues) {
        val P = demandes.keys.mapNotNull { n -> R[l to n]?.let { n to it } }; val S = P.flatMap { it.second.items }.filterIsInstance<StreamInfoItem>(); val C = P.flatMap { it.second.items }.filterIsInstance<ChannelInfoItem>()
        val connus = S.filter { O.containsKey(id(it.url)) }; val bons = connus.count { net(it.name) == net(O[id(it.url)]!!) }; val longs = S.filter { !it.isShortFormContent }
        val memes = longs.filter { ref.containsKey(id(it.url)) }
        val dates = memes.count { val a = it.uploadDate; val b = ref[id(it.url)]!!.uploadDate; if (a == null || b == null) (a == null) == (b == null) else { val x = abs(java.time.Duration.between(a.instant, b.instant).toHours()); x <= 26 || x * 10 <= abs(java.time.Duration.between(b.instant, java.time.Instant.now()).toHours()) } }
        val vues = memes.count { val a = it.viewCount; val b = ref[id(it.url)]!!.viewCount; a == b || (a > 0 && b > 0 && abs(a - b) * 20 <= b) }; val sh = S.filter { it.isShortFormContent }; val msh = sh.filter { ref.containsKey(id(it.url)) }; val vsh = msh.count { val a = it.viewCount; val b = ref[id(it.url)]!!.viewCount; a == b || (a > 0 && b > 0 && abs(a - b) * 10 <= b) }
        println("%-6s titres d'origine %3d/%3d | dates lues %3d/%3d, justes %3d/%3d | vues justes %3d/%3d, Reels %d/%d | abonnés %s | listes %d | erreurs %d %s".format(l, bons, connus.size, longs.count { it.uploadDate != null }, longs.size, dates, memes.size, vues, memes.size, vsh, msh.size, C.map { it.subscriberCount }.distinct().take(4), P.flatMap { it.second.items }.count { it is PlaylistInfoItem }, P.sumOf { it.second.errors.size }, P.flatMap { it.second.errors }.map { it.message?.take(90) }.distinct().take(2)))
        println("         ex. dates ${longs.mapNotNull { it.textualUploadDate }.distinct().shuffled(kotlin.random.Random(1)).take(6)} ; changés ${connus.filter { net(it.name) != net(O[id(it.url)]!!) }.map { it.name.take(40) }.distinct().take(3)}")
    }
    ex.shutdown()
}
