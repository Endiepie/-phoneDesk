package app.cart3r.questbridge

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import org.java_websocket.WebSocket
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.handshake.ServerHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI

class ControlTransport(
    private val onStatus: (String) -> Unit,
    private val onInput: (JSONObject) -> Unit
) {
    companion object {
        const val PORT = 45832
        private const val SERVICE_TYPE = "_questbridge._tcp."
    }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var server: WebSocketServer? = null
    @Volatile private var client: WebSocketClient? = null
    @Volatile private var peer: WebSocket? = null
    @Volatile private var receiverCode: String = ""
    @Volatile private var nsdManager: NsdManager? = null
    @Volatile private var registrationListener: NsdManager.RegistrationListener? = null
    @Volatile private var discoveryListener: NsdManager.DiscoveryListener? = null

    private fun status(message: String) { main.post { onStatus(message) } }
    private fun input(message: JSONObject) { main.post { onInput(message) } }

    fun startReceiver(code: String, context: Context) {
        if (server != null) return
        receiverCode = code
        try {
            val receiver = object : WebSocketServer(InetSocketAddress(PORT)) {
                override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
                    val query = conn.resourceDescriptor.substringAfter('?', "")
                    val suppliedCode = query.split('&').firstOrNull { it.startsWith("code=") }?.substringAfter('=')
                    if (suppliedCode != receiverCode) {
                        conn.close(1008, "invalid code")
                        status("Eşleştirme doğrulanamadı")
                        return
                    }
                    peer = conn
                    status("Telefon bağlandı")
                }
                override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
                    if (peer == conn) peer = null
                    status("Bağlantı kapandı")
                }
                override fun onMessage(conn: WebSocket, message: String) {
                    try { input(JSONObject(message)) } catch (_: Exception) {
                        status("Geçersiz kumanda mesajı")
                    }
                }
                override fun onError(conn: WebSocket?, error: Exception) {
                    status("Bağlantı hatası: ${error.message ?: "bilinmiyor"}")
                }
                override fun onStart() { status("Başlık alıcısı hazır · $PORT") }
            }
            server = receiver
            receiver.setReuseAddr(true)
            receiver.start()
            publishReceiver(context, code)
        } catch (error: Exception) {
            server = null
            status("Alıcı açılamadı: ${error.message ?: "bilinmiyor"}")
        }
    }

    private fun publishReceiver(context: Context, code: String) {
        val manager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        nsdManager = manager
        val service = NsdServiceInfo().apply {
            serviceName = "QuestBridge-${android.os.Build.MODEL.take(18).replace(" ", "")}"
            serviceType = SERVICE_TYPE
            port = PORT
            setAttribute("code", code)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) { status("Quest alıcısı ağda görünür") }
            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) { status("Otomatik bulma açılamadı") }
            override fun onServiceUnregistered(info: NsdServiceInfo) {}
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        manager.registerService(service, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    fun discoverQuest(context: Context) {
        val manager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        nsdManager = manager
        try { discoveryListener?.let { manager.stopServiceDiscovery(it) } } catch (_: Exception) {}
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) { status("Aynı Wi‑Fi'da Quest aranıyor…") }
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType.contains("_questbridge._tcp")) {
                    status("Quest bulundu; bağlanıyor…")
                    manager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) { status("Quest bağlantısı çözümlenemedi") }
                        override fun onServiceResolved(info: NsdServiceInfo) {
                            val host = info.host?.hostAddress
                            val code = info.attributes["code"]?.toString(Charsets.UTF_8)
                            if (!host.isNullOrBlank() && !code.isNullOrBlank()) {
                                connect(host, code)
                                try { discoveryListener?.let { manager.stopServiceDiscovery(it) } } catch (_: Exception) {}
                            } else status("Quest bağlantı bilgisi eksik")
                        }
                    })
                }
            }
            override fun onServiceLost(service: NsdServiceInfo) {}
            override fun onDiscoveryStopped(type: String) {}
            override fun onStartDiscoveryFailed(type: String, errorCode: Int) { status("Quest araması başlatılamadı") }
            override fun onStopDiscoveryFailed(type: String, errorCode: Int) { status("Quest araması durdurulamadı") }
        }
        discoveryListener = listener
        manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
    }

    fun connect(host: String, code: String) {
        disconnectClient()
        val address = host.trim()
        val pin = code.trim()
        if (address.isBlank() || pin.length != 6) {
            status("Quest bağlantı bilgisi geçersiz")
            return
        }
        try {
            val octets = address.split(".").mapNotNull { it.toIntOrNull() }
            if (octets.size != 4 || octets.any { it !in 0..255 }) {
                status("Yerel IPv4 adresi geçersiz")
                return
            }
            val target = InetAddress.getByAddress(octets.map { it.toByte() }.toByteArray())
            if (!target.isSiteLocalAddress) {
                status("Yalnız yerel Wi‑Fi IP adresleri kullanılabilir")
                return
            }
            val uri = URI("ws://$address:$PORT/?code=$pin")
            val outgoing = object : WebSocketClient(uri) {
                override fun onOpen(handshakedata: ServerHandshake) { status("Quest'e bağlandı") }
                override fun onMessage(message: String) {
                    try { input(JSONObject(message)) } catch (_: Exception) {}
                }
                override fun onClose(code: Int, reason: String, remote: Boolean) { status("Bağlantı kapandı") }
                override fun onError(ex: Exception) { status("Bağlantı kurulamadı: ${ex.message ?: "bilinmiyor"}") }
            }
            client = outgoing
            outgoing.connect()
            status("Quest'e bağlanıyor…")
        } catch (error: Exception) {
            status("Adres geçersiz: ${error.message ?: "bilinmiyor"}")
        }
    }

    fun sendTap(x: Float, y: Float) = send(JSONObject().put("type", "tap").put("x", x.coerceIn(0f, 1f)).put("y", y.coerceIn(0f, 1f)))

    fun sendSwipe(x1: Float, y1: Float, x2: Float, y2: Float) = send(
        JSONObject().put("type", "swipe").put("x1", x1.coerceIn(0f, 1f)).put("y1", y1.coerceIn(0f, 1f))
            .put("x2", x2.coerceIn(0f, 1f)).put("y2", y2.coerceIn(0f, 1f))
    )

    fun sendBack() = send(JSONObject().put("type", "back"))

    fun sendFrame(jpeg: ByteArray, width: Int, height: Int) {
        if (jpeg.isEmpty()) send(JSONObject().put("type", "stream_stopped"))
        else send(JSONObject().put("type", "screen_frame").put("width", width).put("height", height)
            .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP)))
    }

    private fun send(message: JSONObject) {
        try {
            val socket = client?.takeIf { it.isOpen } ?: peer?.takeIf { it.isOpen }
            if (socket == null) status("Önce Quest'i bul")
            else socket.send(message.toString())
        } catch (error: Exception) { status("Gönderim başarısız: ${error.message ?: "bilinmiyor"}") }
    }

    private fun disconnectClient() {
        try { client?.close() } catch (_: Exception) {}
        client = null
    }

    fun stop() {
        disconnectClient()
        try { registrationListener?.let { nsdManager?.unregisterService(it) } } catch (_: Exception) {}
        try { discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) } } catch (_: Exception) {}
        try { server?.stop(500) } catch (_: Exception) {}
        server = null
        peer = null
        registrationListener = null
        discoveryListener = null
    }
}
