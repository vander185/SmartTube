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
fun reels(q: String, f: String): List<StreamInfoItem> = try { org.schabi.newpipe.local.feed.KmsReelSearch.search(q, f) } catch (e: Exception) { println("   !! reels « $q » : $e"); emptyList() }
fun main() {
    NewPipe.init(Net, Localization("fr", "BE"), ContentCountry("BE"))
    // quel filtre donne des Reels ?
    listOf("EgIQCfABAQ%3D%3D", "EgIQCQ%3D%3D", "8AEB", "EgIQCRgB").forEach { f -> listOf("recette cuisine", "réparer écran Samsung").forEach { q -> val r = reels(q, f); println("filtre $f « $q » : ${r.size} Reels ; ${r.take(3).map { it.name.take(50) }}") } }
    listOf("recette #shorts").forEach { q -> val r = reels(q, "8AEB"); println("sans filtre « $q » : ${r.size} Reels ; ${r.take(3).map { it.name.take(50) }}") }
    PROFILS.forEach { (nom, h) ->
        println("\n########## $nom"); val g = KmsInterests(h); val sujets = g.topics(6, Random(7))
        println("sujets : " + sujets.map { it.query })
        sujets.forEach { t ->
            val r = reels(t.query, "EgIQCfABAQ%3D%3D"); println("\n--- Reels « ${t.query} » : ${r.size}")
            r.take(15).forEach { x -> println("   %5.2f %9d vues | %s | %s | %s".format(g.score(x.name, x.uploaderName, x.uploaderUrl), x.viewCount, x.name.take(95), x.uploaderName, x.thumbnails.firstOrNull()?.let { "${it.width}x${it.height} ${it.url.take(60)}" })) }
        }
    }
}
