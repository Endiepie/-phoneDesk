package app.cart3r.questbridge

import org.jsoup.Jsoup
import java.net.URL

data class FirmwareRelease(
    val build: String,
    val release: String,
    val version: String,
    val runtime: String,
    val date: String,
    val sha256: String,
    val url: String
)

object FirmwareRepository {
    private const val ARCHIVE = "https://cocaine.trade/Quest_3_firmware"

    fun fetch(): List<FirmwareRelease> {
        val document = Jsoup.connect(ARCHIVE)
            .userAgent("QuestBridge/0.1 Android")
            .timeout(20_000)
            .get()

        return document.select("table tr").mapNotNull { row ->
            val link = row.selectFirst("a[href]") ?: return@mapNotNull null
            val values = row.select("td").map { it.text().trim() }
            if (values.size < 7) return@mapNotNull null

            val fileUrl = URL(link.absUrl("href"))
            if (fileUrl.protocol != "https" || fileUrl.host != "files.cocaine.trade") {
                return@mapNotNull null
            }

            val hash = values.last().replace(" ", "").lowercase()
            if (!hash.matches(Regex("[a-f0-9]{64}"))) return@mapNotNull null

            FirmwareRelease(
                build = values[0].ifBlank { link.text() },
                release = values[1],
                version = values[2],
                runtime = values[3],
                date = values[4],
                sha256 = hash,
                url = fileUrl.toString()
            )
        }.distinctBy { it.build }.take(100)
    }
}
