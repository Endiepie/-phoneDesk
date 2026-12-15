package app.cart3r.questbridge

import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object FirmwareDownloader {
    fun start(
        context: Context,
        release: FirmwareRelease,
        onProgress: (received: Long, total: Long) -> Unit,
        onComplete: (file: File) -> Unit,
        onError: (String) -> Unit
    ) {
        val main = Handler(Looper.getMainLooper())
        Thread {
            var outputFile: File? = null
            var connection: HttpURLConnection? = null
            try {
                val fileUrl = URL(release.url)
                require(fileUrl.protocol == "https" && fileUrl.host == "files.cocaine.trade") {
                    "İndirme adresi doğrulanamadı."
                }
                val folder = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    ?: File(context.filesDir, "downloads")
                if (!folder.exists()) folder.mkdirs()
                val targetFile = File(folder, "quest3_${release.build.filter { it.isLetterOrDigit() }}.zip")
                outputFile = targetFile

                connection = fileUrl.openConnection() as HttpURLConnection
                connection.connectTimeout = 20_000
                connection.readTimeout = 30_000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "QuestBridge/0.1 Android")
                connection.connect()
                require(connection.url.protocol == "https" && connection.url.host == "files.cocaine.trade") {
                    "İndirme başka bir sunucuya yönlendirildi."
                }
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("Sunucu HTTP ${connection.responseCode} döndürdü.")
                }

                val total = connection.contentLengthLong
                val digest = MessageDigest.getInstance("SHA-256")
                var received = 0L
                connection.inputStream.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            if (count == 0) continue
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            received += count
                            val current = received
                            main.post { onProgress(current, total) }
                        }
                        output.fd.sync()
                    }
                }

                val actualHash = digest.digest().joinToString("") {
                    (it.toInt() and 0xff).toString(16).padStart(2, '0')
                }
                if (!actualHash.equals(release.sha256, ignoreCase = true)) {
                    targetFile.delete()
                    throw IllegalStateException("SHA-256 eşleşmedi; dosya silindi.")
                }
                main.post { onComplete(targetFile) }
            } catch (error: Exception) {
                outputFile?.delete()
                main.post { onError(error.message ?: "İndirme başarısız oldu.") }
            } finally {
                connection?.disconnect()
            }
        }.apply { name = "quest-firmware-download" }.start()
    }
}
