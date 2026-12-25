package org.schabi.newpipe.util

/**
 * KMS : montre les vidéos sous leur vrai titre.
 *
 * L'extracteur parle toujours anglais à YouTube, qui traduit alors les titres : « Ma recette de dinde aux
 * marrons » devenait « My Chestnut Turkey Recipe », et les recherches donnaient surtout des vidéos en
 * anglais. En zoulou, YouTube ne traduit presque rien et écrit les nombres comme en anglais. On pose donc la
 * question dans cette langue, puis on remet en anglais les dates de la réponse, que l'extracteur doit lire.
 */
object KmsOriginalTitles {
    private const val ENGLISH = "\"hl\":\"en-GB\""
    private const val NEUTRAL = "\"hl\":\"zu\""

    // informations ajoutées par YouTube (santé, élections, numéros d'aide…) : elles doivent rester lisibles
    private val PANELS = listOf(
        "\"emergencyOneboxRenderer\"", "\"infoPanelContainerRenderer\"", "\"infoPanelContentRenderer\"",
        "\"clarificationRenderer\""
    )

    /** La même demande sans traduction des titres, ou null si elle n'est pas concernée. */
    @JvmStatic
    fun ask(url: String, data: ByteArray?): ByteArray? {
        if (data == null || !url.startsWith("https://www.youtube.com/youtubei/v1/")) return null
        val text = data.decodeToString()
        val list = when (url.substringAfter("/v1/").substringBefore('?')) {
            "search", "browse" -> true
            "next" -> "\"videoId\"" in text && "\"continuation\"" !in text // pas les commentaires
            else -> false
        }
        return if (list && ENGLISH in text) text.replaceFirst(ENGLISH, NEUTRAL).encodeToByteArray() else null
    }

    // chaîne fermée, playlist introuvable… : l'extracteur en cherche la raison dans le message anglais
    private const val ERROR = "\"alertRenderer\":{\"type\":\"ERROR\""

    // limite d'âge d'une vidéo : l'adresse de l'aide est toujours là, même si la phrase change un jour
    private const val AGE_HELP = "?p=age_restrictions"
    private const val AGE = "Ividiyo ekhawulelwe ubudala"

    /** La réponse, avec ses dates en anglais, ou null s'il vaut mieux poser la question en anglais. */
    @JvmStatic
    fun read(text: String): String? {
        if (PANELS.any { it in text } || ERROR in text || (AGE_HELP in text && AGE !in text)) return null
        val out = StringBuilder(text.length)
        var done = 0
        while (true) {
            val found = text.indexOf(PAST, done)
            if (found < 0) break
            val start = text.lastIndexOf('"', found) + 1
            val end = text.indexOf('"', found)
            if (start < done || end < 0) break
            out.append(text, done, start)
            // « 38K ukubukwa · 3 izinsuku ezedlule »
            out.append(text.substring(start, end).split(" · ").joinToString(" · ") { date(it) ?: it })
            done = end
        }
        out.append(text, done, text.length)
        return WORDS.fold(out.toString()) { all, (zulu, english) -> all.replace(zulu, english) }
            .replace(DATE_TEXT) { "\"dateText\":{\"simpleText\":\"${day(it.groupValues[1])}\"" }
            .replace(SOON) {
                val (year, month, day, hour) = it.destructured
                "\"text\":{\"content\":\"Scheduled for $day/$month/$year, $hour\""
            }
    }

    private val WORDS = listOf(
        "\"Akukho kubukwa\"" to "\"No views\"",
        "\"BUKHOMA\"" to "\"LIVE\"",
        "\"[Ividiyo esusiwe]\"" to "\"[Deleted video]\"",
        "\"[Ividiyo eyimfihlo]\"" to "\"[Private video]\"",
        AGE to "Age-restricted video",
        "\"Imiksi\"" to "\"Mix\"",
        "\"Imiksi • " to "\"Mix • ",
        "\"Imiksi - " to "\"Mix - ",
        "\"Imiksi – " to "\"Mix – "
    )

    // « Kuhlelelwe umhlaka-2026-12-28 11:00 » : diffusion à venir
    private val SOON = Regex("\"text\":\\{\"content\":\"[A-Z][a-z]*(?:[ -][a-z]+)*-(\\d{4})-(\\d\\d)-(\\d\\d),? (\\d\\d:\\d\\d)\"")

    private const val PAST = "dlule" // « edlule », « ezedlule », « odlule » : il y a…
    private val DATE = Regex("(Kusakazwe )?(?:[a-z]+ )?(?:[a-z]+-)?(\\d+)?[a-z ]*dlule\\.?", RegexOption.IGNORE_CASE)
    private val UNITS = listOf(
        "sekhondi" to "second", "minithi" to "minute", "hor" to "hour", "suk" to "day", "viki" to "week",
        "nyanga" to "month", "nyaka" to "year"
    )

    /** « ezinsukwini ezingu-4 ezedlule. » -> « 4 days ago » */
    private fun date(text: String): String? {
        val parts = DATE.matchEntire(text) ?: return null
        val unit = UNITS.firstOrNull { it.first in text } ?: return null
        val number = parts.groupValues[2].ifEmpty { "1" }
        return (if (parts.groupValues[1].isEmpty()) "" else "Streamed ") + number + " " + unit.second + (if (number == "1") "" else "s") + " ago"
    }

    private val DATE_TEXT = Regex("\"dateText\":\\{\"simpleText\":\"([^\"]*)\"")
    private val DAY = Regex("(\\p{L}{3})\\p{L}*\\.? (\\d{1,2}), (\\d{4})")
    private val MONTHS = mapOf("mas" to "Mar", "eph" to "Apr", "mey" to "May", "aga" to "Aug", "okt" to "Oct", "dis" to "Dec")

    /** « Dis 5, 2026 » -> « 05 Dec 2026 » */
    private fun day(text: String): String = DAY.replace(text) {
        val (month, day, year) = it.destructured
        day.padStart(2, '0') + " " + (MONTHS[month.lowercase()] ?: month) + " " + year
    }
}
