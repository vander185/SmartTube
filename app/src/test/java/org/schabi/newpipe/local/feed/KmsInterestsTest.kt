package org.schabi.newpipe.local.feed

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.local.feed.KmsInterests.Watched

class KmsInterestsTest {
    private fun video(title: String, channel: String = "Chaîne", seconds: Long = 600, tags: List<String> = emptyList()) =
        Watched("https://www.youtube.com/watch?v=" + title.hashCode(), title, channel, null, seconds, tags)

    private val history = listOf(
        video("Recette Tajine de poulet aux olives et citron confit", "Cuisine de Fatima"),
        video("Samsung Galaxy S26 Ultra : le test complet", "Jojol"),
        video("Pain marocain moelleux, la vraie recette", "Choumicha"),
        video("iPhone 18 Pro vs Galaxy S26 Ultra", "Nowtech"),
        video("Gâteau au chocolat fondant - recette rapide", "Hervé Cuisine"),
        video("Résumé : Maroc - Sénégal, les buts du match", "beIN SPORTS", 480)
    )
    private val interests = KmsInterests(history)

    @Test
    fun `titles about watched topics are close, others are not`() {
        listOf("La meilleure recette de couscous", "Galaxy S26 : tout savoir", "Recettes de gâteaux de Noël").forEach {
            assertTrue(it, interests.score(it, null, null) >= KmsInterests.ENOUGH)
        }
        // ce que YouTube glisse dans ses « vidéos similaires » quand on n'est pas connecté
        listOf("Jack Nicholson Can’t Handle Jim Carrey’s Impression", "When Comedians Make Hecklers Lose It", "you laugh, you restart").forEach {
            assertTrue(it, interests.score(it, null, null) < KmsInterests.ENOUGH)
        }
    }

    @Test
    fun `a watched channel is enough`() {
        assertTrue(interests.score("Bonjour à tous", "Jojol", null) >= KmsInterests.ENOUGH)
    }

    @Test
    fun `languages never watched are refused`() {
        assertTrue(interests.score("Как приготовить борщ", null, null) < 0)
        assertTrue(interests.score("طريقة تحضير البسطيلة", null, null) < 0)
        val arabic = KmsInterests(history + video("طريقة تحضير البسطيلة بالدجاج"))
        assertTrue(arabic.score("طريقة تحضير الحريرة", null, null) >= 0)
    }

    @Test
    fun `topics come from several videos first`() {
        val topics = interests.topics(5, Random(1))
        assertTrue(topics.toString(), topics.any { "recette" in it.words })
        assertTrue(topics.toString(), topics.any { it.words.containsAll(setOf("galaxy", "s26")) })
        assertEquals(topics.size, topics.map { it.words }.distinct().size)
        assertTrue(topics.all { it.query.isNotBlank() })
        assertTrue(topics.size <= 5)
    }

    @Test
    fun `key phrases given by channels make topics`() {
        val tagged = KmsInterests(
            listOf(
                video("Mon plat du dimanche", tags = listOf("cuisine marocaine", "tajine")),
                video("Une idée pour ce soir", tags = listOf("Cuisine marocaine", "poulet"))
            )
        )
        assertEquals("cuisine marocaine", tagged.topics(3, Random(1)).first().query)
    }

    @Test
    fun `useless words are left out and words keep their spelling`() {
        assertEquals(
            mapOf("recette" to "Recette", "gateau" to "gâteaux", "noel" to "Noël"),
            KmsInterests.wordsOf("La meilleure Recette de gâteaux pour Noël en 2026 #shorts #viral").toMap()
        )
        assertEquals(setOf("ia", "s26"), KmsInterests.wordsOf("IA et S26").keys)
        assertTrue(KmsInterests.wordsOf("LA VIDÉO DE").isEmpty())
    }

    @Test
    fun `arabic words are the same with or without vowels`() {
        val plain = KmsInterests.wordsOf("القرآن الكريم").keys
        assertEquals(2, plain.size)
        assertEquals(plain, KmsInterests.wordsOf("الْقُرْآنُ الْكَرِيمُ").keys)
        assertEquals(plain, KmsInterests.wordsOf("الـقـرآن الكـريم كاملة").keys)
        assertEquals(mapOf("recette" to "Recette", "tajine" to "Tajine"), KmsInterests.wordsOf("❤️Recette 1️⃣ Tajine❤️").toMap())
    }

    @Test
    fun `video and channel addresses are recognised in any form`() {
        assertEquals("LQFPu9L3Ge8", KmsInterests.videoId("https://www.youtube.com/watch?v=LQFPu9L3Ge8&t=5"))
        assertEquals("LQFPu9L3Ge8", KmsInterests.videoId("https://www.youtube.com/shorts/LQFPu9L3Ge8?feature=share"))
        assertEquals("LQFPu9L3Ge8", KmsInterests.videoId("https://youtu.be/LQFPu9L3Ge8"))
        assertEquals("UCabc", KmsInterests.channelKey("https://www.youtube.com/channel/UCabc/", "Nom"))
        assertEquals("nom", KmsInterests.channelKey(null, " Nom "))
    }

    @Test
    fun `watched videos are known`() {
        assertTrue(interests.isWatched(history[0].url))
        assertFalse(interests.isWatched("https://www.youtube.com/watch?v=autre"))
    }

    @Test
    fun `empty history gives nothing`() {
        val nothing = KmsInterests(emptyList())
        assertTrue(nothing.isEmpty())
        assertTrue(nothing.topics(5).isEmpty())
        assertEquals(0.0, nothing.score("Recette", null, null), 0.0)
    }

    @Test
    fun `music clips are left out unless songs are watched`() {
        assertTrue(interests.isUnwantedSong("Jeck & Carla - La recette (Clip officiel)"))
        assertTrue(interests.isUnwantedSong("La recette du bonheur - Lyrics"))
        assertFalse(interests.isUnwantedSong("La vraie recette du couscous"))
        assertFalse(interests.isUnwantedSong("Vidéo : la recette de Choumicha"))
        val music = KmsInterests(history + video("Soolking - Suavemente (Official Video)"))
        assertFalse(music.isUnwantedSong("Jeck & Carla - La recette (Clip officiel)"))
    }

    @Test
    fun `a chosen language is not refused because it was never watched`() {
        val arabic = "شهيوات مغربية سهلة"
        assertTrue(interests.score(arabic, null, null) < 0)
        assertTrue(KmsInterests(history, anyAlphabet = true).score(arabic, null, null) >= 0)
    }
}
