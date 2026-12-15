package app.cart3r.questbridge

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import app.cart3r.questbridge.adb.AdbSideloadProgress
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import android.os.Handler
import android.os.Looper

private val Ink = Color(0xFF09090C)
private val Panel = Color(0xFF151116)
private val Red = Color(0xFFFF334F)
private val Muted = Color(0xFFAAA2AA)
private val SoftWhite = Color(0xFFF8F4F7)

private enum class Page(val title: String, val glyph: String) {
    UPDATE("Yazılım", "⬇"),
    DOWNLOADS("İndirilenler", "▤"),
    INSTALL("Quest'e kur", "⚙")
}

class MainActivity : ComponentActivity() {
    private lateinit var usbInstaller: QuestUsbInstaller
    private lateinit var usbManager: UsbManager
    private var pendingUsbInstall: (() -> Unit)? = null
    private var pendingUsbDenied: (() -> Unit)? = null

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: android.content.Context?, intent: Intent?) {
            val granted = intent?.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) == true
            val action = pendingUsbInstall
            val denied = pendingUsbDenied
            pendingUsbInstall = null
            pendingUsbDenied = null
            if (granted) action?.invoke() else denied?.invoke()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        usbInstaller = QuestUsbInstaller(this)
        usbManager = getSystemService(UsbManager::class.java)
        val usbFilter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(usbPermissionReceiver, usbFilter, android.content.Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(usbPermissionReceiver, usbFilter)

        setContent { QuestBridgeApp(this) }
    }

    fun questAdbUsbDevices(): List<UsbDevice> = usbInstaller.findAdbDevices()

    fun startQuestInstall(
        device: UsbDevice,
        file: File,
        onStatus: (String) -> Unit,
        onProgress: (AdbSideloadProgress) -> Unit,
        onFinished: (Boolean, String) -> Unit
    ) {
        val startTransfer = {
            usbInstaller.installFromRecovery(
                device = device,
                firmwareZip = file,
                onStatus = { message -> runOnUiThread { onStatus(message) } },
                onProgress = { progress -> runOnUiThread { onProgress(progress) } },
                onFinished = { success, message -> runOnUiThread { onFinished(success, message) } }
            )
        }
        if (usbManager.hasPermission(device)) {
            startTransfer()
            return
        }

        pendingUsbInstall = startTransfer
        pendingUsbDenied = { onFinished(false, "USB erişim izni verilmedi.") }
        val permissionIntent = Intent(ACTION_USB_PERMISSION).setPackage(packageName)
        val pendingIntent = PendingIntent.getBroadcast(
            this, device.deviceId, permissionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        usbManager.requestPermission(device, pendingIntent)
        onStatus("Android'in Quest USB erişim iznini bekliyor…")
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(usbPermissionReceiver) }
        super.onDestroy()
    }

    private companion object {
        const val ACTION_USB_PERMISSION = "app.cart3r.questbridge.USB_PERMISSION"
    }

}

@Composable
private fun QuestBridgeApp(activity: MainActivity) {
    var page by remember { mutableStateOf(Page.UPDATE) }
    var catalog by remember { mutableStateOf(emptyList<FirmwareRelease>()) }
    var catalogLoading by remember { mutableStateOf(false) }
    var catalogError by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<FirmwareRelease?>(null) }
    var downloadText by remember { mutableStateOf("Henüz indirme yok") }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadReceived by remember { mutableStateOf(0L) }
    var downloadTotal by remember { mutableStateOf(0L) }
    var downloadStarted by remember { mutableStateOf(0L) }
    var savedFile by remember { mutableStateOf<File?>(null) }
    var downloadFiles by remember { mutableStateOf(emptyList<File>()) }
    var installFile by remember { mutableStateOf<File?>(null) }
    var installMessage by remember { mutableStateOf("Quest'i Recovery sideload moduna alıp USB ile bağla.") }
    var installProgress by remember { mutableStateOf<AdbSideloadProgress?>(null) }
    var usbDevices by remember { mutableStateOf(emptyList<UsbDevice>()) }
    var selectedUsb by remember { mutableStateOf<UsbDevice?>(null) }
    val main = remember { Handler(Looper.getMainLooper()) }
    fun refreshDownloadFiles() {
        val folder = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(activity.filesDir, "downloads")
        downloadFiles = folder.listFiles()?.filter { it.isFile && it.extension.equals("zip", true) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    val reloadCatalog: () -> Unit = {
        catalogLoading = true
        catalogError = ""
        Thread {
            try {
                val result = FirmwareRepository.fetch()
                main.post {
                    catalog = result
                    if (selected == null) selected = result.firstOrNull()
                    catalogLoading = false
                    if (result.isEmpty()) catalogError = "Arşivden sürüm listesi alınamadı."
                }
            } catch (error: Exception) {
                main.post {
                    catalogLoading = false
                    catalogError = error.message ?: "Sürüm listesi alınamadı."
                }
            }
        }.apply { name = "quest-firmware-catalog" }.start()
    }

    val startDownload: (FirmwareRelease) -> Unit = { release ->
        savedFile = null
        downloadText = "İndiriliyor: ${release.release}"
        downloadProgress = 0f
        downloadReceived = 0L
        downloadTotal = 0L
        downloadStarted = SystemClock.elapsedRealtime()
        FirmwareDownloader.start(
            activity,
            release,
            onProgress = { received, total ->
                downloadReceived = received
                downloadTotal = total
                if (total > 0L) downloadProgress = received.toFloat() / total.toFloat()
            },
            onComplete = { file ->
                savedFile = file
                installFile = file
                refreshDownloadFiles()
                downloadProgress = 1f
                downloadText = "İndirildi; arşiv SHA-256 değeri eşleşti"
                page = Page.INSTALL
            },
            onError = { error ->
                downloadText = "İndirme hatası: $error"
            }
        )
    }

    val startInstall: () -> Unit = {
        val file = installFile
        val device = selectedUsb
        if (file != null && device != null) {
            installMessage = "USB bağlantısı hazırlanıyor…"
            installProgress = null
            activity.startQuestInstall(
                device = device,
                file = file,
                onStatus = { installMessage = it },
                onProgress = { installProgress = it },
                onFinished = { success, message ->
                    installMessage = if (success) {
                        "ZIP Quest'e gönderildi. Recovery ekranındaki doğrulama/kurulum bitsin; başlık yeniden başlayabilir."
                    } else {
                        "Kurulum tamamlanmadı: $message"
                    }
                }
            )
        }
    }

    LaunchedEffect(Unit) { reloadCatalog(); refreshDownloadFiles() }
    LaunchedEffect(page) {
        if (page == Page.INSTALL) {
            val found = activity.questAdbUsbDevices()
            usbDevices = found
            selectedUsb = found.firstOrNull()
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Red,
        background = Ink,
        surface = Panel,
        onPrimary = Color.White,
        onBackground = SoftWhite,
        onSurface = SoftWhite
    )) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column {
                Header()
                Box(Modifier.weight(1f)) {
                    when (page) {
                        Page.UPDATE -> UpdatePage(
                            catalog, catalogLoading, catalogError, selected, reloadCatalog,
                            { selected = it }, startDownload, downloadText, downloadProgress,
                            savedFile, { file -> installFile = file; page = Page.INSTALL }
                        )
                        Page.DOWNLOADS -> DownloadsPage(
                            downloadText, downloadProgress, downloadReceived, downloadTotal,
                            downloadStarted, downloadFiles,
                            onDelete = { file ->
                                if (file.delete()) {
                                    if (installFile?.absolutePath == file.absolutePath) installFile = null
                                    refreshDownloadFiles()
                                }
                            },
                            onInstall = { file -> installFile = file; page = Page.INSTALL }
                        )
                        Page.INSTALL -> InstallPage(
                            files = downloadFiles,
                            selectedFile = installFile,
                            devices = usbDevices,
                            selectedDevice = selectedUsb,
                            status = installMessage,
                            progress = installProgress,
                            onSelectFile = { installFile = it },
                            onScan = {
                                val found = activity.questAdbUsbDevices()
                                usbDevices = found
                                selectedUsb = found.firstOrNull()
                                installMessage = if (found.isEmpty()) {
                                    "Quest görünmedi. Recovery'de “Sideload update / Apply update from ADB” seç ve OTG veri kablosunu bağla."
                                } else {
                                    "${found.size} USB ADB cihazı bulundu."
                                }
                            },
                            onSelectDevice = { selectedUsb = it },
                            onStartInstall = startInstall
                        )
                    }
                }
                NavigationBar(containerColor = Color(0xFF100D12)) {
                    Page.entries.forEach { item ->
                        NavigationBarItem(
                            selected = page == item,
                            onClick = { page = item },
                            icon = { Text(item.glyph, fontSize = 20.sp) },
                            label = { Text(item.title, fontSize = 10.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("QUESTBRIDGE", color = Red, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Text("Quest 3 yardımcı uygulaması", color = Muted, fontSize = 12.sp)
        }
        Surface(shape = CircleShape, color = Color(0xFF25131A), border = BorderStroke(1.dp, Red)) {
            Text("Q3", Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = SoftWhite, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun UpdatePage(
    catalog: List<FirmwareRelease>,
    loading: Boolean,
    error: String,
    selected: FirmwareRelease?,
    reloadCatalog: () -> Unit,
    onSelect: (FirmwareRelease) -> Unit,
    onDownload: (FirmwareRelease) -> Unit,
    downloadText: String,
    progress: Float,
    savedFile: File?,
    onInstall: (File) -> Unit
) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Yazılım merkezi", color = SoftWhite, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("Quest 3 OTA paketleri · indirince SHA-256 doğrulanır, sonra Quest'e kurulur", color = Muted)
        InfoCard(
            "Güncel sürümü kontrol et",
            "Başlığın resmi güncellemesi Meta'nın kendi aracıyla yapılır.",
            "Meta güncelleme sayfası"
        ) {
            context.startActivity(
                android.content.Intent(
                    android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("https://www.meta.com/help/quest/software_update/")
                )
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Sürüm seç", color = SoftWhite, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = reloadCatalog, enabled = !loading) { Text(if (loading) "Yükleniyor…" else "Yenile") }
        }
        if (loading && catalog.isEmpty()) Text("Sürümler alınıyor…", color = Muted)
        if (error.isNotBlank()) Text(error, color = Red, fontSize = 13.sp)
        catalog.take(20).forEach { release ->
            val isSelected = selected?.build == release.build
            Card(
                colors = CardDefaults.cardColors(containerColor = if (isSelected) Color(0xFF25131A) else Panel),
                border = BorderStroke(1.dp, if (isSelected) Red else Color(0xFF30232B)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(release.release, color = SoftWhite, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(release.date, color = Muted, fontSize = 11.sp)
                    }
                    Text("Sürüm ${release.version}  ·  Build ${release.build}", color = Muted, fontSize = 12.sp)
                    Text("SHA-256 ${release.sha256.take(16)}…", color = Muted, fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onSelect(release) }) { Text(if (isSelected) "Seçildi" else "Seç") }
                        Button(
                            onClick = { onDownload(release) },
                            enabled = downloadText.startsWith("İndiriliyor").not(),
                            colors = ButtonDefaults.buttonColors(containerColor = Red)
                        ) { Text("ZIP indir") }
                    }
                }
            }
        }
        if (catalog.isEmpty() && !loading && error.isBlank()) {
            Text("Sürüm kataloğu boş.", color = Muted)
        }
        selected?.let { release ->
            InfoCard("Seçilen paket", "${release.release} · ${release.version} · ${release.date}", null) {}
            if (downloadText.startsWith("İndiriliyor")) {
                LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth(), color = Red)
                Text(downloadText, color = Muted, fontSize = 12.sp)
            }
        }
        savedFile?.let { file ->
            InfoCard("ZIP hazır", "${file.name} · SHA-256 doğrulandı", "Quest'e kur") { onInstall(file) }
        }
        Text(
            "Arşivdeki paketler artımlı OTA'dır. İndirmek tek başına kurmaz; Quest'e kurmak için “Quest'e kur” bölümünde Recovery/ADB sideload kullanılır.",
            color = Muted, fontSize = 12.sp, lineHeight = 18.sp
        )
    }
}

@Composable
private fun InstallPage(
    files: List<File>,
    selectedFile: File?,
    devices: List<UsbDevice>,
    selectedDevice: UsbDevice?,
    status: String,
    progress: AdbSideloadProgress?,
    onSelectFile: (File) -> Unit,
    onScan: () -> Unit,
    onSelectDevice: (UsbDevice) -> Unit,
    onStartInstall: () -> Unit
) {
    var confirmInstall by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Quest 3 sistemini kur", color = SoftWhite, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Seçilen OTA ZIP USB üzerinden Quest Recovery'ye gönderilir.", color = Muted)

        Text("1 · Firmware ZIP", color = SoftWhite, fontWeight = FontWeight.Bold)
        if (files.isEmpty()) {
            Text("Önce Yazılım bölümünden Quest 3 paketini indir.", color = Muted)
        } else {
            files.forEach { file ->
                val isSelected = selectedFile?.absolutePath == file.absolutePath
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (isSelected) Color(0xFF25131A) else Panel),
                    border = BorderStroke(1.dp, if (isSelected) Red else Color(0xFF30232B)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(file.name, color = SoftWhite, fontWeight = FontWeight.Bold)
                            Text(formatBytes(file.length()), color = Muted, fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { onSelectFile(file) }) {
                            Text(if (isSelected) "Seçildi" else "Seç")
                        }
                    }
                }
            }
        }

        Text("2 · Quest 3'ü Recovery'ye al", color = SoftWhite, fontWeight = FontWeight.Bold)
        InfoCard(
            "Başlıkta yapılacaklar",
            "Quest'i tamamen kapat. Güç + ses kısma tuşlarını tutup Recovery menüsünü aç. “Sideload update” veya “Apply update from ADB” satırını ses tuşlarıyla seçip güç tuşuna bas. Sonra Quest'i veri aktarabilen USB-C/OTG kablosuyla bu telefona bağla.",
            null
        ) {}

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("3 · USB cihazı seç", color = SoftWhite, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = onScan) { Text("Quest'i tara") }
        }
        if (devices.isEmpty()) {
            Text("Henüz Recovery ADB cihazı görünmüyor. OTG adaptörü gerekebilir.", color = Muted, fontSize = 13.sp)
        } else {
            devices.forEach { device ->
                val label = if (device.vendorId == 0x2833) "Meta Quest" else "USB ADB cihazı"
                val product = runCatching { device.productName }.getOrNull()?.takeIf { it.isNotBlank() }
                val selected = selectedDevice?.deviceName == device.deviceName
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (selected) Color(0xFF25131A) else Panel),
                    border = BorderStroke(1.dp, if (selected) Red else Color(0xFF30232B)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(product ?: label, color = SoftWhite, fontWeight = FontWeight.Bold)
                            Text(
                                "${label} · VID ${device.vendorId.toString(16).padStart(4, '0')} / PID ${device.productId.toString(16).padStart(4, '0')}",
                                color = Muted, fontSize = 11.sp
                            )
                        }
                        OutlinedButton(onClick = { onSelectDevice(device) }) {
                            Text(if (selected) "Seçildi" else "Seç")
                        }
                    }
                }
            }
        }

        Text("Durum: $status", color = if (status.contains("tamam", true) || status.contains("gönderildi", true)) Color(0xFF66E0A3) else Muted, fontSize = 13.sp)
        progress?.let {
            LinearProgressIndicator(
                progress = (it.percent / 100f).coerceIn(0f, 1f),
                modifier = Modifier.fillMaxWidth(),
                color = Red
            )
            Text("${it.percent}% · ${formatBytes(it.uniqueBytesSent)} / ${formatBytes(it.totalBytes)} · ${it.statusMessage}", color = Muted, fontSize = 12.sp)
        }

        Text(
            "Uyarı: Arşivdeki paket artımlı OTA olabilir ve yalnızca uygun mevcut Quest sürümüne uygulanır. Recovery paketi reddedebilir. Bu, Meta'nın resmi güncelleme aracı dışındaki bir kurulum yoludur; başlamadan verilerini yedekle, şarjı yüksek tut ve aktarım sırasında kabloyu çıkarma.",
            color = Muted, fontSize = 12.sp, lineHeight = 18.sp
        )
        Button(
            onClick = { confirmInstall = true },
            enabled = selectedFile != null && selectedDevice != null &&
                progress?.state != app.cart3r.questbridge.adb.AdbSideloadState.SENDING &&
                progress?.state != app.cart3r.questbridge.adb.AdbSideloadState.INSTALLING_ON_DEVICE,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Red)
        ) { Text("Quest'e sistemi kur") }
    }

    if (confirmInstall) {
        AlertDialog(
            onDismissRequest = { confirmInstall = false },
            title = { Text("Quest 3'e güncelleme gönderilsin mi?") },
            text = { Text("${selectedFile?.name ?: "ZIP"} dosyası Recovery üzerinden Quest'e gönderilecek. Sürüm uyumsuzsa Recovery reddedebilir.") },
            confirmButton = {
                TextButton(onClick = { confirmInstall = false; onStartInstall() }) { Text("Gönder ve kur") }
            },
            dismissButton = {
                TextButton(onClick = { confirmInstall = false }) { Text("Vazgeç") }
            }
        )
    }
}

@Composable
private fun DownloadsPage(
    status: String,
    progress: Float,
    received: Long,
    total: Long,
    started: Long,
    files: List<File>,
    onDelete: (File) -> Unit,
    onInstall: (File) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<File?>(null) }
    val elapsed = if (started > 0L) ((SystemClock.elapsedRealtime() - started) / 1000L).coerceAtLeast(1L) else 0L
    val eta = if (total > received && received > 0L && elapsed > 0L) {
        ((total - received) / (received / elapsed).coerceAtLeast(1L))
    } else 0L
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("İndirilenler", color = SoftWhite, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        InfoCard("Durum", status, null) {}
        if (status.startsWith("İndiriliyor")) {
            LinearProgressIndicator(progress = progress, modifier = Modifier.fillMaxWidth(), color = Red)
            Text("${(progress * 100).toInt()}% · ${formatBytes(received)} / ${formatBytes(total)}", color = Muted)
            Text(if (eta > 0) "Tahmini kalan: ${eta}s" else "Kalan süre hesaplanıyor…", color = Muted)
        }
        Text("İndirilen ZIP dosyaları", color = SoftWhite, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (files.isEmpty()) Text("Henüz indirilen dosya yok.", color = Muted)
        files.forEach { file ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel), border = BorderStroke(1.dp, Color(0xFF30232B))) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(file.name, color = SoftWhite, fontWeight = FontWeight.Bold)
                        Text(formatBytes(file.length()), color = Muted, fontSize = 12.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        OutlinedButton(onClick = { onInstall(file) }, border = BorderStroke(1.dp, Red)) {
                            Text("Quest'e kur", color = Red)
                        }
                        OutlinedButton(onClick = { pendingDelete = file }, border = BorderStroke(1.dp, Red)) {
                            Text("Sil", color = Red)
                        }
                    }
                }
            }
        }
    }
    pendingDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("İndirilen dosya silinsin mi?") },
            text = { Text(file.name) },
            confirmButton = {
                TextButton(onClick = { onDelete(file); pendingDelete = null }) { Text("Sil") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("Vazgeç") }
            }
        )
    }
}

@Composable
private fun InfoCard(title: String, detail: String, action: String? = null, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        border = BorderStroke(1.dp, Color(0xFF30232B)),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, color = SoftWhite, fontWeight = FontWeight.Bold)
            Text(detail, color = Muted, fontSize = 13.sp, lineHeight = 18.sp)
            if (action != null) {
                OutlinedButton(onClick = onClick, border = BorderStroke(1.dp, Red)) {
                    Text(action, color = Red)
                }
            }
        }
    }
}

private fun formatBytes(value: Long): String {
    if (value <= 0L) return "—"
    val mb = value / (1024.0 * 1024.0)
    return if (mb >= 1024) "${"%.2f".format(mb / 1024)} GB" else "${"%.1f".format(mb)} MB"
}
