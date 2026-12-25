import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.local.feed.KmsInterests
import org.schabi.newpipe.local.feed.KmsInterests.Watched
import kotlin.random.Random

object Net : Downloader() {
    private val client = OkHttpClient()
    override fun execute(r: org.schabi.newpipe.extractor.downloader.Request): Response {
        val b = Request.Builder().url(r.url()).method(r.httpMethod(), r.dataToSend()?.toRequestBody())
            .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0")
        r.headers().forEach { (k, v) -> b.removeHeader(k); v.forEach { b.addHeader(k, it) } }
        client.newCall(b.build()).execute().use { return Response(it.code, it.message, it.headers.toMultimap(), it.body?.string(), it.request.url.toString()) }
    }
}
fun search(q: String, filters: List<String> = emptyList()): List<StreamInfoItem> = try {
    val s = ServiceList.YouTube
    SearchInfo.getInfo(s, s.searchQHFactory.fromQuery(q, filters, "")).relatedItems.filterIsInstance<StreamInfoItem>()
} catch (e: Exception) { println("   !! recherche « $q » : $e"); emptyList() }

fun v(t: String, c: String, s: Long = 600) = Watched("https://www.youtube.com/watch?v=" + t.hashCode(), t, c, null, s)
val PROFILS = mapOf(
    "cuisine + technologie + coran + foot (fr/ar)" to listOf(
        v("Recette Tajine de poulet aux olives et citron confit", "Cuisine de Fatima"),
        v("Samsung Galaxy S26 Ultra : le test complet après 1 mois", "Jojol"),
        v("Pain marocain Khobz moelleux et facile", "Choumicha"),
        v("طريقة تحضير البسطيلة بالدجاج واللوز", "مطبخ أم وليد"),
        v("iPhone 18 Pro vs Galaxy S26 Ultra : lequel choisir ?", "Nowtech"),
        v("Gâteau au chocolat fondant - recette rapide", "Hervé Cuisine"),
        v("5 astuces cachées sur Android que tu ne connais pas", "Tech & Co", 45),
        v("Couscous royal comme au Maroc 🇲🇦 #recette #cuisine", "Miam", 50),
        v("سورة البقرة كاملة بصوت ماهر المعيقلي", "Quran TV", 7200),
        v("Résumé : Maroc - Sénégal, les buts du match", "beIN SPORTS France", 480),
        v("Les meilleures IA gratuites en 2026", "Underscore_"),
        v("Batbout farci à la viande hachée #ramadan #recette", "Sousoukitchen", 58),
        v("Harira marocaine traditionnelle, la vraie recette", "Choumicha"),
        v("Comment réparer un écran LED de TV Samsung", "Répar'TV"),
        v("Raspberry Pi : construire une borne de commande", "Hacker DIY"),
        v("Messmen feuilletés 😍 #cuisine", "Miam", 40),
    ),
    "surtout des Reels de cuisine et de bricolage" to listOf(
        v("Le secret d'une pâte à pizza moelleuse 🍕 #pizza #recette", "Pizzaiolo", 40), v("Poulet croustillant au four #cuisine #recette", "Miam", 35),
        v("Astuce pour percer du carrelage sans le casser #bricolage", "Bricoleur du dimanche", 30), v("Tiramisu en 5 minutes #dessert", "Miam", 28),
        v("Poser du parquet flottant #bricolage #renovation", "Reno", 55), v("Burger maison façon smash #burger", "FastGood Cuisine", 59),
        v("Refaire un joint de douche #plomberie #bricolage", "Reno", 44)),
    "nl/en : voetbal en gaming" to listOf(
        v("Club Brugge - Anderlecht | Samenvatting", "Play Sports", 420), v("Elden Ring Nightreign - boss guide", "FightinCowboy"), v("GTA 6 gameplay: everything we know", "IGN"),
        v("PS5 Pro review", "MKBHD"), v("Anderlecht transfernieuws", "Play Sports"), v("GTA 6 map analysis", "DarkViperAU"))
)
fun main() {
    NewPipe.init(Net, Localization("fr", "BE"), ContentCountry("BE"))
    PROFILS.forEach { (nom, h) ->
        println("\n########## $nom"); val g = KmsInterests(h); val sujets = g.topics(6, Random(7))
        sujets.forEach { t ->
            println("\n--- cherche « ${t.query} »  ${t.words}")
            val r = search(t.query, listOf("videos")); println("   ${r.size} résultats, ${r.count { it.isShortFormContent }} Reels, ${r.count { it.duration < 120 }} courts")
            r.forEachIndexed { i, x -> println("   %5.2f %s | %s | %s | %ds | %s vues | %s".format(g.score(x.name, x.uploaderName, x.uploaderUrl), if (x.isShortFormContent) "R" else " ", x.name.take(80), x.uploaderName, x.duration, x.viewCount, x.textualUploadDate)) }
        }
        sujets.take(3).forEach { t -> listOf("${t.query} #shorts", "${t.query} shorts").forEach { q -> val r = search(q); println("\n--- Reels « $q » : ${r.size} résultats, ${r.count { it.isShortFormContent }} Reels, ${r.count { it.duration in 1..180 }} de moins de 3 min")
            r.filter { it.isShortFormContent || it.duration in 1..180 }.take(12).forEach { x -> println("   %5.2f %s %ds | %s | %s".format(g.score(x.name, x.uploaderName, x.uploaderUrl), if (x.isShortFormContent) "R" else " ", x.duration, x.name.take(90), x.uploaderName)) } } }
    }
    // vidéos similaires données par YouTube
    listOf("https://www.youtube.com/watch?v=dQw4w9WgXcQ").plus(search("recette tajine poulet", listOf("videos")).take(1).map { it.url }).plus(search("test galaxy s26 ultra", listOf("videos")).take(1).map { it.url }).forEach { u ->
        try { val i = StreamInfo.getInfo(ServiceList.YouTube, u); println("\n=== similaires à « ${i.name} » [${i.category}] ${i.tags.take(10)}"); i.relatedItems.filterIsInstance<StreamInfoItem>().take(15).forEach { println("   ${it.name.take(80)} | ${it.uploaderName} | ${it.duration}s") } } catch (e: Exception) { println("\n=== $u : $e") }
    }
}
