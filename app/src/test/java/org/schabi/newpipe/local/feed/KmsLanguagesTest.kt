package org.schabi.newpipe.local.feed

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.local.feed.KmsLanguages.Choice

class KmsLanguagesTest {
    private val asked = Choice(setOf("ar", "fr"), setOf("en", "es"))

    @Before
    fun words() {
        KmsLanguages.source = { File("src/main/res/raw/kms_words.txt").inputStream() }
    }

    @Test
    fun `the language of a title is recognized`() {
        mapOf(
            "Recette de tajine de poulet aux olives" to "fr",
            "Test du Galaxy S26 Ultra : le meilleur smartphone ?" to "fr",
            "شهيوات مغربية سهلة وسريعة" to "ar",
            "شميشة : كيك بالشوكولاتة | Choumicha : Gâteau au chocolat" to "ar",
            "Chhiwat ramadan: harira dyal lmaghrib" to "ar",
            "The best way to cook a steak" to "en",
            "Cómo hacer una tarta de chocolate fácil" to "es",
            "Het beste recept voor appeltaart" to "nl",
            "आसान रेसिपी घर पर बनाएं" to KmsLanguages.OTHER,
            "Galaxy S26 Ultra" to null,
            "😍😍 #1" to null
        ).forEach { (title, language) -> assertEquals(title, language, KmsLanguages.of(title)) }
    }

    @Test
    fun `an arabic channel with an english title is arabic`() {
        assertEquals("ar", KmsLanguages.of("Full episode 12", "قناة الجزيرة"))
    }

    @Test
    fun `preferred languages first, then the others`() {
        assertEquals(Choice.FIRST, asked.rank("ar"))
        assertEquals(Choice.FIRST, asked.rank("fr"))
        assertEquals(Choice.THEN, asked.rank("en"))
        assertEquals(Choice.THEN, asked.rank("es"))
        assertEquals(Choice.NEVER, asked.rank("de"))
        assertEquals(Choice.NEVER, asked.rank(KmsLanguages.OTHER))
        assertEquals(Choice.MAYBE, asked.rank(null))
        assertEquals("« Tajine 😍 » trouvé avec une recherche en arabe", Choice.FIRST, asked.rank(null, "ar"))
        assertEquals("aucune préférence", Choice.FIRST, Choice(emptySet(), emptySet()).rank("de"))
        val titles = listOf("The best cake", "Un gâteau facile à faire", "Galaxy S26", "Der beste Kuchen der Welt", "كيك سهل", "The easy cake")
        assertEquals(
            listOf("Un gâteau facile à faire", "كيك سهل", "Galaxy S26", "The best cake", "The easy cake", "Der beste Kuchen der Welt"),
            asked.sort(titles) { KmsLanguages.of(it) }
        )
    }

    @Test
    fun `without a choice, the phone and the history decide`() {
        KmsLanguages.defaults("fr", emptyMap()).let {
            assertEquals(setOf("fr"), it.first)
            assertEquals(setOf("en", "es"), it.then)
        }
        assertEquals("un peu d'anglais ne suffit pas", setOf("ar", "fr"), KmsLanguages.defaults("fr", mapOf("ar" to 20, "en" to 2, "fr" to 10)).first)
        assertEquals(setOf("ar", "fr", "en"), KmsLanguages.defaults("fr", mapOf("ar" to 1, "en" to 40)).first)
        assertEquals(setOf("fr", "nl"), KmsLanguages.defaults("nl", mapOf("fr" to 2, "en" to 3, "nl" to 30)).first)
        assertEquals("langue inconnue : pas de tri", emptySet<String>(), KmsLanguages.defaults("ja", emptyMap()).first)
    }

    private fun topic(query: String) = KmsInterests.Topic(query, KmsInterests.wordsOf(query).keys)

    @Test
    fun `each topic is searched in each preferred language`() {
        val found = KmsSuggestions.searches(listOf(topic("recette tajine"), topic("galaxy s26 ultra"), topic("شهيوات مغربية")), asked, 10, 2)
        assertEquals(
            listOf(
                "recette tajine بالعربي" to "ar",
                "recette tajine" to "fr",
                "galaxy s26 ultra بالعربي" to "ar",
                "galaxy s26 ultra en français" to "fr",
                "شهيوات مغربية" to "ar"
            ),
            found.take(5).map { it.query to it.language }
        )
        // l'anglais et l'espagnol ensuite, sur un sujet qui se dit pareil partout
        assertEquals(setOf("galaxy s26 ultra" to "en", "galaxy s26 ultra en español" to "es"), found.drop(5).map { it.query to it.language }.toSet())
        assertEquals(4, KmsSuggestions.searches(List(9) { topic("recette numéro$it") }, asked, 4, 0).size)
        assertEquals(listOf("recette tajine" to null), KmsSuggestions.searches(listOf(topic("recette tajine")), Choice(emptySet(), emptySet()), 10, 2).map { it.query to it.language })
    }

    private fun reel(title: String) = StreamInfoItem(ServiceList.YouTube.serviceId, "https://www.youtube.com/watch?v=" + title.hashCode(), title, StreamType.VIDEO_STREAM)

    @Test
    fun `reels in preferred languages come first`() {
        val byTopic = listOf(
            "en" to listOf(reel("How to cook a perfect steak"), reel("Der beste Kuchen der Welt")),
            "fr" to listOf(reel("Une recette facile pour ce soir"), reel("Cake 😍"), reel("The easiest cake in the world")),
            "ar" to listOf(reel("وصفة سهلة"))
        )
        val byChannel = listOf(listOf(reel("Mon chat est trop drôle"), reel("My cat is so funny today"), reel("Wow 🔥")))
        assertEquals(
            listOf(
                "Une recette facile pour ce soir",
                "وصفة سهلة",
                "Mon chat est trop drôle",
                "Cake 😍",
                "Wow 🔥",
                "How to cook a perfect steak",
                "The easiest cake in the world",
                "My cat is so funny today"
            ),
            KmsReelsLoader.arrange(byTopic, byChannel, null, asked).map { it.name }
        )
    }
}
