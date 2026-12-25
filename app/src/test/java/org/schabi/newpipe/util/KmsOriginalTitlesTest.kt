package org.schabi.newpipe.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class KmsOriginalTitlesTest {
    private val url = "https://www.youtube.com/youtubei/v1/"
    private fun body(rest: String) = """{"context":{"client":{"hl":"en-GB","gl":"BE"}},$rest}""".toByteArray()
    private fun ask(endpoint: String, rest: String) =
        KmsOriginalTitles.ask("$url$endpoint?prettyPrint=false", body(rest))?.decodeToString()

    @Test
    fun `lists are asked without translation`() {
        assertEquals("""{"context":{"client":{"hl":"zu","gl":"BE"}},"query":"tajine"}""", ask("search", """"query":"tajine""""))
        assertNotNull(ask("browse", """"browseId":"UCx""""))
        assertNotNull(ask("next", """"videoId":"abc""""))
    }

    @Test
    fun `everything else stays in english`() {
        assertNull("la vidéo elle-même", ask("player", """"videoId":"abc""""))
        assertNull("les commentaires", ask("next", """"continuation":"abc""""))
        assertNull(KmsOriginalTitles.ask("https://music.youtube.com/youtubei/v1/search", body(""""query":"x"""")))
        assertNull(KmsOriginalTitles.ask("${url}search", null))
    }

    @Test
    fun `dates are given back in english`() {
        mapOf(
            "3 izinsuku ezedlule" to "3 days ago",
            "ezinsukwini ezingu-4 ezedlule." to "4 days ago",
            "38K ukubukwa · 1 inyanga edlule" to "38K ukubukwa · 1 month ago",
            "Kusakazwe emahoreni angu-5 edlule" to "Streamed 5 hours ago",
            "Kusakazwe 2 izinyanga ezedlule" to "Streamed 2 months ago",
            "amaviki angu-3 edlule" to "3 weeks ago",
            "5 iminyaka edlule" to "5 years ago"
        ).forEach { (zulu, english) -> assertEquals("""{"text":"$english"}""", KmsOriginalTitles.read("""{"text":"$zulu"}""")) }
        assertEquals("""{"dateText":{"simpleText":"05 Dec 2026"}}""", KmsOriginalTitles.read("""{"dateText":{"simpleText":"Dis 5, 2026"}}"""))
    }

    @Test
    fun `texts read by the extractor are given back in english`() {
        mapOf(
            """"text":{"content":"Kuhlelelwe umhlaka-2026-12-28 11:00"}""" to """"text":{"content":"Scheduled for 28/12/2026, 11:00"}""",
            """"title":{"content":"Réunion-2026-12-28 11:00"}""" to """"title":{"content":"Réunion-2026-12-28 11:00"}""",
            """"text":"Akukho kubukwa"""" to """"text":"No views"""",
            """"text":"[Ividiyo esusiwe]"""" to """"text":"[Deleted video]"""",
            """"text":"[Ividiyo eyimfihlo]"""" to """"text":"[Private video]"""",
            """"title":{"content":"Imiksi • Lofi"}""" to """"title":{"content":"Mix • Lofi"}""",
            """"text":"Ividiyo ekhawulelwe ubudala (icelwe ngumlayishi)","url":"/youtube/?p=age_restrictions&hl=zu"""" to
                """"text":"Age-restricted video (icelwe ngumlayishi)","url":"/youtube/?p=age_restrictions&hl=zu""""
        ).forEach { (zulu, english) -> assertEquals("{$english}", KmsOriginalTitles.read("{$zulu}")) }
    }

    @Test
    fun `help numbers, errors and unknown age limits are asked again in english`() {
        assertNull(KmsOriginalTitles.read("""{"infoPanelContentRenderer":{}}"""))
        assertNull(KmsOriginalTitles.read("""{"alerts":[{"alertRenderer":{"type":"ERROR","text":{"simpleText":"Lesi siteshi asikho."}}}]}"""))
        assertNull(KmsOriginalTitles.read("""{"text":"Phrase inconnue","url":"/youtube/?p=age_restrictions&hl=zu"}"""))
        assertNotNull(KmsOriginalTitles.read("""{"alerts":[{"alertRenderer":{"type":"INFO","text":{"simpleText":"…"}}}]}"""))
    }
}
