package app.cart3r.questbridge

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.util.Base64
import android.graphics.BitmapFactory
import android.content.Context
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject
import java.io.File
import java.net.Inet4Address
import java.security.SecureRandom
import android.os.Handler
import android.os.Looper

private val Ink = Color(0xFF09090C)
private val Panel = Color(0xFF151116)
private val Red = Color(0xFFFF334F)
private val Muted = Color(0xFFAAA2AA)
private val SoftWhite = Color(0xFFF8F4F7)

private enum class Page(val title: String, val glyph: String) {
    UPDATE("Yazılım", "⬇"),
    REMOTE("Kumanda", "◎"),
    DOWNLOADS("İndirilenler", "▤"),
    PAIR("Eşleştir", "⌁"),
    SCREEN("Ekran", "▣")
}

class MainActivity : ComponentActivity() {
    private lateinit var captureLauncher: ActivityResultLauncher<Intent>
    private lateinit var nearbyLauncher: ActivityResultLauncher<String>
    private var pendingDiscovery: ControlTransport? = null
    private var captureTransport: ControlTransport? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        captureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == RESULT_OK && data != null) {
                val serviceIntent = Intent(this, ScreenCaptureService::class.java)
                    .putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                    .putExtra(ScreenCaptureService.EXTRA_RESULT_DATA, data)
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(serviceIntent) else startService(serviceIntent)
            } else {
                FrameRelay.sink = null
            }
        }
        nearbyLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingDiscovery
            pendingDiscovery = null
            if (granted && pending != null) pending.discoverQuest(this)
        }
        setContent { QuestBridgeApp(this) }
    }

    fun startQuestCapture(transport: ControlTransport) {
        captureTransport = transport
        FrameRelay.sink = { jpeg, width, height -> transport.sendFrame(jpeg, width, height) }
        val manager = getSystemService(MediaProjectionManager::class.java)
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }

    fun discoverQuest(transport: ControlTransport) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.NEARBY_WIFI_DEVICES) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingDiscovery = transport
            nearbyLauncher.launch(android.Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            transport.discoverQuest(this)
        }
    }

    fun stopQuestCapture() {
        FrameRelay.sink = null
        startService(Intent(this, ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_STOP))
    }

    override fun onDestroy() {
        stopQuestCapture()
        super.onDestroy()
    }

    fun dispatchRemoteTap(x: Float, y: Float) {
        val width = window.decorView.width.toFloat().coerceAtLeast(1f)
        val height = window.decorView.height.toFloat().coerceAtLeast(1f)
        val now = SystemClock.uptimeMillis()
        val px = x.coerceIn(0f, 1f) * width
        val py = y.coerceIn(0f, 1f) * height
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, px, py, 0)
        dispatchTouchEvent(down)
        down.recycle()
        window.decorView.postDelayed({
            val upTime = SystemClock.uptimeMillis()
            val up = MotionEvent.obtain(now, upTime, MotionEvent.ACTION_UP, px, py, 0)
            dispatchTouchEvent(up)
            up.recycle()
        }, 70)
    }

    fun dispatchRemoteSwipe(x1: Float, y1: Float, x2: Float, y2: Float) {
        val width = window.decorView.width.toFloat().coerceAtLeast(1f)
        val height = window.decorView.height.toFloat().coerceAtLeast(1f)
        val down = SystemClock.uptimeMillis()
        val fromX = x1.coerceIn(0f, 1f) * width
        val fromY = y1.coerceIn(0f, 1f) * height
        val toX = x2.coerceIn(0f, 1f) * width
        val toY = y2.coerceIn(0f, 1f) * height
        val downEvent = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, fromX, fromY, 0)
        dispatchTouchEvent(downEvent)
        downEvent.recycle()
        val move = SystemClock.uptimeMillis()
        val moveEvent = MotionEvent.obtain(down, move, MotionEvent.ACTION_MOVE, toX, toY, 0)
        dispatchTouchEvent(moveEvent)
        moveEvent.recycle()
        val up = SystemClock.uptimeMillis()
        val upEvent = MotionEvent.obtain(down, up, MotionEvent.ACTION_UP, toX, toY, 0)
        dispatchTouchEvent(upEvent)
        upEvent.recycle()
    }

    fun dispatchRemoteBack() {
        runOnUiThread { onBackPressedDispatcher.onBackPressed() }
    }
}

@Composable
private fun QuestBridgeApp(activity: MainActivity) {
    var page by remember { mutableStateOf(Page.UPDATE) }
    var connectionStatus by remember { mutableStateOf("Bağlı değil") }
    var lastInput by remember { mutableStateOf("") }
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
    var screenBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    var screenStatus by remember { mutableStateOf("Henüz görüntü alınmadı") }
    var pairCode by remember { mutableStateOf(newPairCode()) }
    val main = remember { Handler(Looper.getMainLooper()) }
    val transport = remember(activity) {
        ControlTransport(
            onStatus = { connectionStatus = it },
            onInput = { message ->
                lastInput = message.optString("type", "komut")
                when (message.optString("type")) {
                    "tap" -> activity.dispatchRemoteTap(message.optDouble("x").toFloat(), message.optDouble("y").toFloat())
                    "swipe" -> activity.dispatchRemoteSwipe(
                        message.optDouble("x1").toFloat(), message.optDouble("y1").toFloat(),
                        message.optDouble("x2").toFloat(), message.optDouble("y2").toFloat()
                    )
                    "back" -> { page = Page.UPDATE; lastInput = "Geri" }
                    "screen_frame" -> {
                        runCatching {
                            val bytes = Base64.decode(message.getString("data"), Base64.NO_WRAP)
                            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (bitmap != null) {
                                screenBitmap = bitmap.asImageBitmap()
                                screenStatus = "Quest görüntüsü canlı"
                            }
                        }
                    }
                    "stream_stopped" -> screenStatus = "Quest paylaşımı durdu"
                }
            }
        )
    }
    DisposableEffect(transport) { onDispose { transport.stop(); FrameRelay.sink = null } }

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
                refreshDownloadFiles()
                downloadProgress = 1f
                downloadText = "İndirildi; arşiv SHA-256 değeri eşleşti"
            },
            onError = { error ->
                downloadText = "İndirme hatası: $error"
            }
        )
    }

    LaunchedEffect(Unit) { reloadCatalog(); refreshDownloadFiles() }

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
                            { selected = it }, startDownload, downloadText, downloadProgress
                        )
                        Page.REMOTE -> RemotePage(transport, connectionStatus)
                        Page.DOWNLOADS -> DownloadsPage(
                            downloadText, downloadProgress, downloadReceived, downloadTotal,
                            downloadStarted, downloadFiles,
                            onDelete = { file -> if (file.delete()) refreshDownloadFiles() }
                        )
                        Page.PAIR -> PairPage(
                            activity, transport, connectionStatus, lastInput, pairCode,
                            onNewCode = { transport.stop(); connectionStatus = "Yeni kod hazır"; pairCode = newPairCode() }
                        )
                        Page.SCREEN -> ScreenPage(activity, transport, connectionStatus, screenStatus, screenBitmap, pairCode)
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
    progress: Float
) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Yazılım merkezi", color = SoftWhite, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("Quest 3 arşiv sürümleri · indirmeden sonra SHA-256 kontrolü", color = Muted)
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
        Text(
            "Bu arşiv Meta'nın resmi dağıtım aracı değildir. ZIP indirmek başlığa kurmaz; sürüm düşürme veya yanlış paket cihazı kullanılamaz hale getirebilir.",
            color = Muted, fontSize = 12.sp, lineHeight = 18.sp
        )
    }
}

@Composable
private fun RemotePage(transport: ControlTransport, status: String) {
    var padSize by remember { mutableStateOf(IntSize.Zero) }
    var dragStart by remember { mutableStateOf(Offset.Zero) }
    var dragEnd by remember { mutableStateOf(Offset.Zero) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Dokunmatik kumanda", color = SoftWhite, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text(status, color = if (status.contains("bağlandı", true)) Color(0xFF66E0A3) else Muted)
        Surface(
            Modifier.fillMaxWidth().height(280.dp)
                .onSizeChanged { padSize = it }
                .pointerInput(padSize) {
                    detectTapGestures { point ->
                        if (padSize.width > 0 && padSize.height > 0) {
                            transport.sendTap(point.x / padSize.width, point.y / padSize.height)
                        }
                    }
                }
                .pointerInput(padSize) {
                    detectDragGestures(
                        onDragStart = { dragStart = it; dragEnd = it },
                        onDragEnd = {
                            if (padSize.width > 0 && padSize.height > 0) {
                                transport.sendSwipe(
                                    dragStart.x / padSize.width, dragStart.y / padSize.height,
                                    dragEnd.x / padSize.width, dragEnd.y / padSize.height
                                )
                            }
                        }
                    ) { change, _ -> dragEnd = change.position; change.consume() }
                },
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF121015),
            border = BorderStroke(1.dp, Color(0xFF48202B))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("DOKUN · SÜRÜKLE", color = Muted, fontSize = 13.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(10.dp))
                    Text("◎", color = Red, fontSize = 42.sp)
                    Text("Gönderilen hareket QuestBridge penceresine gider.", color = Muted, fontSize = 11.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { transport.sendBack() }, modifier = Modifier.weight(1f)) { Text("Geri") }
            Button(onClick = { transport.sendTap(0.5f, 0.5f) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Red)) {
                Text("Dokun")
            }
        }
        Text("Başlıkta Eşleştir bölümünden alıcıyı başlat; telefonda aynı IP ve kodu gir.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun PairPage(
    activity: Activity,
    transport: ControlTransport,
    status: String,
    lastInput: String,
    pairCode: String,
    onNewCode: () -> Unit
) {
    var host by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val localIp = remember { findLocalIpv4(activity) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Cihaz eşleştir", color = SoftWhite, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("İki cihazda da QuestBridge açık ve aynı Wi‑Fi ağında olmalı.", color = Muted)
        InfoCard("Bağlantı", status, null) {}
        InfoCard(
            "Başlık alıcısı",
            "Quest'te bu APK'yı açıp alıcıyı başlat. Telefonun bağlanması için uygulama başlıkta açık kalmalı.",
            null
        ) {}
        Text("Başlık IP: ${localIp ?: "Wi‑Fi IP bulunamadı"}", color = SoftWhite, fontWeight = FontWeight.Bold)
        Text("Eşleştirme kodu: $pairCode", color = Red, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { transport.startReceiver(pairCode, activity) }, colors = ButtonDefaults.buttonColors(containerColor = Red)) {
                Text("Bu cihaz alıcı olsun")
            }
            OutlinedButton(onClick = onNewCode) { Text("Yeni kod") }
        }
        OutlinedTextField(
            value = host, onValueChange = { host = it }, label = { Text("Başlık IP adresi") },
            singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = code, onValueChange = { code = it.filter(Char::isDigit).take(6) },
            label = { Text("6 haneli kod") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = { transport.connect(host, code) },
            enabled = host.isNotBlank() && code.length == 6,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Red)
        ) { Text("Başlığa bağlan") }
        if (lastInput.isNotBlank()) Text("Son kumanda hareketi: $lastInput", color = Muted)
        Text(
            "Bu kumanda QuestBridge'in açık penceresindeki dokunmaları aktarır; Quest ana menüsünü veya başka oyunları kontrol etmez.",
            color = Muted, fontSize = 12.sp, lineHeight = 18.sp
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
    onDelete: (File) -> Unit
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
                    OutlinedButton(onClick = { pendingDelete = file }, border = BorderStroke(1.dp, Red)) {
                        Text("Sil", color = Red)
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
private fun ScreenPage(
    activity: MainActivity,
    transport: ControlTransport,
    connection: String,
    status: String,
    bitmap: ImageBitmap?,
    pairCode: String
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Quest ekranı", color = SoftWhite, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Bağlantı: $connection", color = Muted, fontSize = 12.sp)
        Text(status, color = if (bitmap != null) Color(0xFF66E0A3) else Muted)
        Surface(
            Modifier.fillMaxWidth().height(290.dp),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF121015),
            border = BorderStroke(1.dp, Color(0xFF48202B))
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Meta Quest 3 canlı ekran görüntüsü",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Box(contentAlignment = Alignment.Center) {
                    Text("Görüntü bekleniyor\nÖnce Quest'te paylaşımı başlat.", color = Muted)
                }
            }
        }
        Button(
            onClick = { activity.discoverQuest(transport) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Red)
        ) { Text("Quest'i otomatik bul ve bağlan") }
        Button(
            onClick = { transport.startReceiver(pairCode, activity); activity.startQuestCapture(transport) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Red)
        ) { Text("Bu Quest'ten ekran paylaş") }
        OutlinedButton(onClick = { activity.stopQuestCapture() }, modifier = Modifier.fillMaxWidth()) {
            Text("Paylaşımı durdur", color = Red)
        }
        Text(
            "Paylaşım izni Quest ekranını yakalar, telefon ekranını değil. Bu düğmeye Quest üzerinde bas; telefonda Quest'i otomatik bul düğmesini kullan.",
            color = Muted, fontSize = 12.sp, lineHeight = 18.sp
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

private fun findLocalIpv4(context: Context): String? {
    return try {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val properties = manager.getLinkProperties(manager.activeNetwork) ?: return null
        properties.linkAddresses
            .mapNotNull { it.address as? Inet4Address }
            .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
            ?.hostAddress
    } catch (_: Exception) { null }
}

private fun newPairCode(): String = (100000 + SecureRandom().nextInt(900000)).toString()

private fun formatBytes(value: Long): String {
    if (value <= 0L) return "—"
    val mb = value / (1024.0 * 1024.0)
    return if (mb >= 1024) "${"%.2f".format(mb / 1024)} GB" else "${"%.1f".format(mb)} MB"
}
