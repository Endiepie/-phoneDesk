package app.cart3r.questbridge

import android.util.Base64
import android.os.Handler
import android.os.Looper
import org.java_websocket.WebSocket
import org.java_websocket.client.WebSocketClient
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.handshake.ServerHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.URI
import java.net.InetAddress

class ControlTransport(
    private val onStatus: (String) -> Unit,
    private val onInput: (JSONObject) -> Unit
) {
    companion object { const val PORT = 45832 }

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var server: WebSocketServer? = null
    @Volatile private var client: WebSocketClient? = null
    @Volatile private var peer: WebSocket? = null
    @Volatile private var receiverCode: String = ""

    private fun status(message: String) { main.post { onStatus(message) } }
    private fun input(message: JSONObject) { main.post { onInput(message) } }

    fun startReceiver(code: String) {
        if (server != null) return
        receiverCode = code
        try {
            val receiver = object : WebSocketServer(InetSocketAddress(PORT)) {
                override fun onOpen(conn: WebSocket, handshake: ClientHandshake) {
                    val query = conn.resourceDescriptor.substringAfter('?', "")
                    val suppliedCode = query.split('&').firstOrNull { it.startsWith("code=") }?.substringAfter('=')
                    if (suppliedCode != receiverCode) {
                        conn.close(1008, "invalid code")
                        status("Eşleştirme kodu hatalı")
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
                override fun onStart() { status("Başlık alıcısı hazır · ${PORT}") }
            }
            server = receiver
            receiver.setReuseAddr(true)
            receiver.start()
        } catch (error: Exception) {
            server = null
            status("Alıcı açılamadı: ${error.message ?: "bilinmiyor"}")
        }
    }

    fun connect(host: String, code: String) {
        disconnectClient()
        val address = host.trim()
        val pin = code.trim()
        if (address.isBlank() || pin.length != 6) {
            status("Başlığın IP adresini ve 6 haneli kodu gir")
            return
        }
        try {
            val uri = URI("ws://$address:${PORT}/?code=$pin")
            val outgoing = object : WebSocketClient(uri) {
                override fun onOpen(handshakedata: ServerHandshake) {
                    status("Başlığa bağlandı")
                }
                override fun onMessage(message: String) {
                    try { input(JSONObject(message)) } catch (_: Exception) {}
                }
                override fun onClose(code: Int, reason: String, remote: Boolean) {
                    status("Bağlantı kapandı")
                }
                override fun onError(ex: Exception) {
                    status("Bağlantı kurulamadı: ${ex.message ?: "bilinmiyor"}")
                }
            }
            client = outgoing
            outgoing.connect()
            status("Bağlanıyor…")
        } catch (error: Exception) {
            status("Adres geçersiz: ${error.message ?: "bilinmiyor"}")
        }
    }

    fun sendTap(x: Float, y: Float) = send(
        JSONObject().put("type", "tap").put("x", x.coerceIn(0f, 1f)).put("y", y.coerceIn(0f, 1f))
    )

    fun sendSwipe(x1: Float, y1: Float, x2: Float, y2: Float) = send(
        JSONObject().put("type", "swipe").put("x1", x1.coerceIn(0f, 1f)).put("y1", y1.coerceIn(0f, 1f))
            .put("x2", x2.coerceIn(0f, 1f)).put("y2", y2.coerceIn(0f, 1f))
    )

    fun sendBack() = send(JSONObject().put("type", "back"))

    fun sendFrame(jpeg: ByteArray, width: Int, height: Int) {
        if (jpeg.isEmpty()) {
            send(JSONObject().put("type", "stream_stopped"))
        } else {
            send(
                JSONObject().put("type", "screen_frame")
                    .put("width", width).put("height", height)
                    .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
            )
        }
    }

    private fun send(message: JSONObject) {
        try {
            val socket = client?.takeIf { it.isOpen } ?: peer?.takeIf { it.isOpen }
            if (socket == null) status("Önce eşleştirme yap")
            else socket.send(message.toString())
        } catch (error: Exception) {
            status("Gönderim başarısız: ${error.message ?: "bilinmiyor"}")
        }
    }

    private fun disconnectClient() {
        try { client?.close() } catch (_: Exception) {}
        client = null
    }

    fun stop() {
        disconnectClient()
        try { server?.stop(500) } catch (_: Exception) {}
        server = null
        peer = null
    }
}
