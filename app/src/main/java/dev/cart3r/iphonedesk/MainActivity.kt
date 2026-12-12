package dev.cart3r.iphonedesk

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.util.EnumMap
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class MainActivity : Activity() {
    private val bg = Color.rgb(10, 10, 12)
    private val panel = Color.rgb(22, 22, 26)
    private val red = Color.rgb(230, 38, 55)
    private val muted = Color.rgb(165, 165, 174)
    private val white = Color.rgb(245, 245, 248)
    private val bluetoothPermissionRequest = 410
    private val discoverabilityRequest = 411
    private var bluetoothAdapter: BluetoothAdapter? = null
    private val hidExecutor = Executors.newSingleThreadExecutor()
    private var hidDevice: BluetoothHidDevice? = null
    private var profileRequested = false
    private var appRegistered = false
    private var connected = false
    private var selectedDevice: BluetoothDevice? = null
    private var showPairGuideAfterPermission = false
    private var forwardPhysicalKeyboard = false
    private var forwardPhysicalMouse = false
    private var forwardPhysicalGamepad = false
    private var rightDragCameraMode = true
    private var mouseSensitivity = 1f
    private var invertMouseY = false
    private var physicalGamepadKeyButtons = 0
    private var physicalGamepadHatButtons = 0
    private var gamepadX = 0
    private var gamepadY = 0
    private var gamepadRx = 0
    private var gamepadRy = 0
    private var gamepadLeftTrigger = 0
    private var gamepadRightTrigger = 0
    private val pressedKeyboardUsages = linkedSetOf<Int>()
    private val pressedModifierKeyCodes = linkedSetOf<Int>()
    private var lastPhysicalMouseX: Float? = null
    private var lastPhysicalMouseY: Float? = null
    private var physicalMouseButtons = 0
    private var rightDragScrolling = false
    private var rightDragScrollRemainder = 0f

    private lateinit var statusLabel: TextView
    private lateinit var deviceList: LinearLayout
    private lateinit var padView: TouchPadView
    private lateinit var textInput: EditText
    private lateinit var gamepadStatusLabel: TextView
    private lateinit var sensitivityLabel: TextView

    private val mouseDescriptor = byteArrayOf(
        0x05,0x01,0x09,0x02,0xA1.toByte(),0x01,0x85.toByte(),0x01,0x09,0x01,0xA1.toByte(),0x00,
        0x05,0x09,0x19,0x01,0x29,0x03,0x15,0x00,0x25,0x01,0x95.toByte(),0x03,0x75,0x01,0x81.toByte(),0x02,
        0x95.toByte(),0x01,0x75,0x05,0x81.toByte(),0x03,0x05,0x01,0x09,0x30,0x09,0x31,0x09,0x38,
        0x15,0x81.toByte(),0x25,0x7F,0x75,0x08,0x95.toByte(),0x03,0x81.toByte(),0x06,0xC0.toByte(),0xC0.toByte()
    )
    private val keyboardDescriptor = byteArrayOf(
        0x05,0x01,0x09,0x06,0xA1.toByte(),0x01,0x85.toByte(),0x02,0x05,0x07,0x19,0xE0.toByte(),0x29,0xE7.toByte(),
        0x15,0x00,0x25,0x01,0x75,0x01,0x95.toByte(),0x08,0x81.toByte(),0x02,0x95.toByte(),0x01,0x75,0x08,0x81.toByte(),0x03,
        0x95.toByte(),0x06,0x75,0x08,0x15,0x00,0x25,0x65,0x05,0x07,0x19,0x00,0x29,0x65,0x81.toByte(),0x00,0xC0.toByte()
    )
    private val gamepadDescriptor = byteArrayOf(
        0x05,0x01,0x09,0x05,0xA1.toByte(),0x01,0x85.toByte(),0x03,
        0x05,0x09,0x19,0x01,0x29,0x10,0x15,0x00,0x25,0x01,0x75,0x01,0x95.toByte(),0x10,0x81.toByte(),0x02,
        0x05,0x01,0x09,0x30,0x09,0x31,0x09,0x33,0x09,0x34,
        0x15,0x81.toByte(),0x25,0x7F,0x75,0x08,0x95.toByte(),0x04,0x81.toByte(),0x02,
        0x09,0x32,0x09,0x35,0x15,0x00,0x26,0xFF.toByte(),0x00,0x75,0x08,0x95.toByte(),0x02,0x81.toByte(),0x02,
        0xC0.toByte()
    )
    private val hidDescriptor: ByteArray
        get() = mouseDescriptor + keyboardDescriptor + gamepadDescriptor

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            runOnUiThread {
                appRegistered = registered
                setStatus(if (registered) "Bluetooth klavye/fare/kontrolcü profili hazır" else "Bluetooth profili hazır değil")
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            runOnUiThread {
                connected = state == BluetoothProfile.STATE_CONNECTED
                if (connected) selectedDevice = device
                setStatus(
                    if (connected) "Bağlandı: " + safeDeviceName(device)
                    else if (state == BluetoothProfile.STATE_CONNECTING) "iPhone'a bağlanıyor…"
                    else "Bağlantı yok · iPhone'u Bluetooth ayarlarından eşleştir"
                )
                padView.invalidate()
                refreshPairedDevices()
            }
        }

        override fun onGetReport(device: BluetoothDevice, type: Byte, id: Byte, bufferSize: Int) {
            try {
                hidDevice?.replyReport(device, type, id, ByteArray(bufferSize))
            } catch (_: SecurityException) {
                setStatus("Bluetooth izni gerekli")
            }
        }

        override fun onSetReport(device: BluetoothDevice, type: Byte, id: Byte, data: ByteArray) { }
        override fun onSetProtocol(device: BluetoothDevice, protocol: Byte) { }
        override fun onInterruptData(device: BluetoothDevice, reportId: Byte, data: ByteArray) { }
        override fun onVirtualCableUnplug(device: BluetoothDevice) {
            runOnUiThread {
                connected = false
                selectedDevice = null
                setStatus("iPhone bağlantıyı kapattı")
                padView.invalidate()
                refreshPairedDevices()
            }
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile != BluetoothProfile.HID_DEVICE) return
            hidDevice = proxy as BluetoothHidDevice
            registerHidProfile()
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null
                appRegistered = false
                connected = false
                runOnUiThread {
                    setStatus("Bluetooth profili bağlantısı kesildi")
                    padView.invalidate()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        val preferences = getSharedPreferences("controls", MODE_PRIVATE)
        rightDragCameraMode = preferences.getBoolean("right_drag_camera", true)
        mouseSensitivity = preferences.getFloat("mouse_sensitivity", 1f).coerceIn(0.25f, 3f)
        invertMouseY = preferences.getBoolean("invert_mouse_y", false)
        buildScreen()
        if (hasBluetoothPermission()) {
            startHidProfile()
            refreshPairedDevices()
        } else {
            setStatus("Başlamak için Bluetooth izni ver")
        }
    }

    override fun onResume() {
        super.onResume()
        if (::deviceList.isInitialized && hasBluetoothPermission()) {
            if (hidDevice != null && !appRegistered) registerHidProfile() else startHidProfile()
            refreshPairedDevices()
        }
    }

    override fun onPause() {
        clearPhysicalKeyboardState()
        clearPhysicalMouseState()
        clearPhysicalGamepadState()
        super.onPause()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (forwardPhysicalGamepad && connected && isGamepadKeyEvent(event) && sendPhysicalGamepadKeyEvent(event)) {
            return true
        }
        val isHardwareKeyboard = event.deviceId != KeyCharacterMap.VIRTUAL_KEYBOARD &&
            event.isFromSource(InputDevice.SOURCE_KEYBOARD)
        if (forwardPhysicalKeyboard && connected && isHardwareKeyboard && sendPhysicalKeyboardEvent(event)) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (forwardPhysicalMouse && connected && isPhysicalMouseEvent(event) && handlePhysicalMouseEvent(event)) {
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        val isGamepadMotion = event.isFromSource(InputDevice.SOURCE_JOYSTICK) ||
            event.isFromSource(InputDevice.SOURCE_GAMEPAD)
        if (forwardPhysicalGamepad && connected && isGamepadMotion &&
            event.actionMasked == MotionEvent.ACTION_MOVE && handlePhysicalGamepadMotion(event)) {
            return true
        }
        if (forwardPhysicalMouse && connected && isPhysicalMouseEvent(event) && handlePhysicalMouseEvent(event)) {
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == bluetoothPermissionRequest) {
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED } && hasBluetoothPermission()) {
                startHidProfile()
                refreshPairedDevices()
                if (showPairGuideAfterPermission) {
                    showPairGuideAfterPermission = false
                    showPairInstructions()
                    requestDiscoverability()
                }
            } else {
                showPairGuideAfterPermission = false
                setStatus("Bluetooth izni verilmedi")
            }
        }
    }

    override fun onDestroy() {
        try {
            if (appRegistered) hidDevice?.unregisterApp()
            if (hidDevice != null) bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice)
        } catch (_: Exception) { }
        hidExecutor.shutdown()
        super.onDestroy()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(32))
        }
        scroll.addView(column)
        setContentView(scroll)
        val preferences = getSharedPreferences("controls", MODE_PRIVATE)

        val brand = TextView(this).apply {
            text = "CART3R  /  iPHONE DESK"
            setTextColor(red)
            textSize = 12f
            letterSpacing = 0.18f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }
        column.addView(brand)

        val title = TextView(this).apply {
            text = "Telefonunu\ntabletten kullan"
            setTextColor(white)
            textSize = 30f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(4))
        }
        column.addView(title)
        column.addView(label("iPhone için Bluetooth fare ve klavye denetimi", 14f, muted))

        column.addView(sectionHeader("KURULUM QR KODU"))
        val qrCard = card()
        qrCard.orientation = LinearLayout.HORIZONTAL
        qrCard.gravity = Gravity.CENTER_VERTICAL
        qrCard.setPadding(dp(14), dp(14), dp(14), dp(14))
        val qrImage = ImageView(this).apply {
            setImageBitmap(makeQr(
                "iPhone Desk kurulumu: iPhone Ayarlar > Erişilebilirlik > Dokunma > AssistiveTouch > Aygıtlar > Bluetooth Aygıtları bölümünü aç ve iPhone Desk'i seç. QR kod yalnızca kurulum bilgisini taşır; eşleştirmeyi veya ekran yansıtmasını başlatmaz."
            ))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackground(roundDrawable(Color.WHITE, dp(12), Color.WHITE, 0))
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        qrCard.addView(qrImage, LinearLayout.LayoutParams(dp(126), dp(126)))
        val qrInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, 0, 0)
        }
        qrInfo.addView(label("Kurulum bilgisini tara", 16f, white, true))
        qrInfo.addView(label("AssistiveTouch içindeki Bluetooth Aygıtları ekranında iPhone Desk'i seç.", 13f, muted))
        qrCard.addView(qrInfo, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        column.addView(qrCard, spaced())

        column.addView(sectionHeader("BAĞLANTI"))
        val statusCard = card()
        statusLabel = label("Bluetooth hazırlanıyor…", 14f, white, true)
        statusLabel.setPadding(dp(14), dp(14), dp(14), dp(14))
        statusCard.addView(statusLabel)
        column.addView(statusCard, spaced())

        val connectButton = button("iPhone'u Bluetooth ile eşleştir", true)
        connectButton.setOnClickListener { startPairingFlow() }
        column.addView(connectButton, spaced())

        val refreshButton = button("Eşleşmiş cihazları yenile", false)
        refreshButton.setOnClickListener {
            if (!ensureBluetoothPermission()) return@setOnClickListener
            startHidProfile()
            refreshPairedDevices()
        }
        column.addView(refreshButton, spaced())

        deviceList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(deviceList, spaced())

        column.addView(sectionHeader("KONTROL"))
        val padCard = card()
        padCard.setPadding(dp(12), dp(12), dp(12), dp(12))
        padCard.addView(label("Dokunmatik yüzey · basılı tutup sürükle", 13f, muted))
        padView = TouchPadView(this)
        padCard.addView(padView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(190)).apply {
            topMargin = dp(10)
        })
        column.addView(padCard, spaced())

        val physicalInputCard = card()
        physicalInputCard.setPadding(dp(14), dp(12), dp(14), dp(12))
        physicalInputCard.addView(label("TABLET GİRDİLERİ", 12f, red, true))
        val physicalKeyboardSwitch = Switch(this).apply {
            text = "Fiziksel klavyeyi iPhone'a aktar"
            setTextColor(white)
            textSize = 14f
            setOnCheckedChangeListener { _, enabled ->
                forwardPhysicalKeyboard = enabled
                if (!enabled) clearPhysicalKeyboardState()
                setStatus(
                    if (enabled && connected) "Fiziksel klavye iPhone'a aktarılıyor"
                    else if (enabled) "Önce iPhone'u Bluetooth ile bağla"
                    else "Fiziksel klavye aktarımı kapalı"
                )
            }
        }
        physicalInputCard.addView(physicalKeyboardSwitch)
        val physicalMouseSwitch = Switch(this).apply {
            text = "Fiziksel fareyi iPhone'a aktar"
            setTextColor(white)
            textSize = 14f
            setOnCheckedChangeListener { _, enabled ->
                forwardPhysicalMouse = enabled
                if (!enabled) clearPhysicalMouseState()
                setStatus(
                    if (enabled && connected) "Fiziksel fare iPhone'a aktarılıyor"
                    else if (enabled) "Önce iPhone'u Bluetooth ile bağla"
                    else "Fiziksel fare aktarımı kapalı"
                )
            }
        }
        physicalInputCard.addView(physicalMouseSwitch)
        val rightDragCameraSwitch = Switch(this).apply {
            text = "Sağ tuş + sürükle: oyun kamerası"
            setTextColor(white)
            textSize = 14f
            isChecked = rightDragCameraMode
            setOnCheckedChangeListener { _, enabled ->
                rightDragCameraMode = enabled
                preferences.edit().putBoolean("right_drag_camera", enabled).apply()
                rightDragScrollRemainder = 0f
                sendMouseReport(physicalMouseButtons, 0, 0)
                setStatus(if (enabled) "Sağ tuş sürükleme: kamera hareketi" else "Sağ tuş sürükleme: dikey kaydırma")
            }
        }
        physicalInputCard.addView(rightDragCameraSwitch)
        sensitivityLabel = label("Fare hassasiyeti " + (mouseSensitivity * 100f).roundToInt() + "%", 12f, muted)
        physicalInputCard.addView(sensitivityLabel)
        val sensitivitySeekBar = SeekBar(this).apply {
            max = 275
            progress = ((mouseSensitivity * 100f).roundToInt() - 25).coerceIn(0, max)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    mouseSensitivity = (progress + 25) / 100f
                    sensitivityLabel.text = "Fare hassasiyeti " + (mouseSensitivity * 100f).roundToInt() + "%"
                    preferences.edit().putFloat("mouse_sensitivity", mouseSensitivity).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) { }
                override fun onStopTrackingTouch(seekBar: SeekBar?) { }
            })
        }
        physicalInputCard.addView(sensitivitySeekBar)
        val invertMouseYSwitch = Switch(this).apply {
            text = "Fare Y eksenini ters çevir"
            setTextColor(white)
            textSize = 14f
            isChecked = invertMouseY
            setOnCheckedChangeListener { _, enabled ->
                invertMouseY = enabled
                preferences.edit().putBoolean("invert_mouse_y", enabled).apply()
            }
        }
        physicalInputCard.addView(invertMouseYSwitch)
        physicalInputCard.addView(label(
            "Sol tık: bas/tıkla · sağ tuş + hareket: kamera modu açıkken bakış, kapalıyken dikey kaydırma · tekerlek: kaydırma. Hassasiyet ve Y yönü ayarlanabilir.",
            12f, muted
        ))
        val releaseInputsButton = button("Basılı girdileri bırak", false)
        releaseInputsButton.setOnClickListener {
            clearPhysicalKeyboardState()
            clearPhysicalMouseState()
            clearPhysicalGamepadState()
            setStatus("Basılı tuş ve düğmeler bırakıldı")
        }
        physicalInputCard.addView(releaseInputsButton, spaced())
        column.addView(physicalInputCard, spaced())

        val controllerCard = card()
        controllerCard.setPadding(dp(14), dp(12), dp(14), dp(12))
        controllerCard.addView(label("PS / XBOX KOLU", 12f, red, true))
        gamepadStatusLabel = label("Kontrolcü bekleniyor · tablete USB veya Bluetooth ile bağla", 12f, muted)
        gamepadStatusLabel.setPadding(0, dp(6), 0, dp(4))
        controllerCard.addView(gamepadStatusLabel)
        val gamepadSwitch = Switch(this).apply {
            text = "Tablet kontrolcüsünü iPhone'a aktar"
            setTextColor(white)
            textSize = 14f
            setOnCheckedChangeListener { _, enabled ->
                forwardPhysicalGamepad = enabled
                if (!enabled) clearPhysicalGamepadState()
                setStatus(
                    if (enabled && connected) "Kontrolcü aktarımı açık · oyun desteği gerekir"
                    else if (enabled) "Önce iPhone'u Bluetooth ile bağla"
                    else "Kontrolcü aktarımı kapalı"
                )
            }
        }
        controllerCard.addView(gamepadSwitch)
        controllerCard.addView(label(
            "PS kolunu önce tabletin Bluetooth ayarlarında eşleştir veya USB ile tak. Aktarım deneysel; iPhone ve oyunun genel HID kolunu tanıması gerekir.",
            12f, muted
        ))
        val bluetoothSettingsButton = button("Tablet Bluetooth ayarlarını aç", false)
        bluetoothSettingsButton.setOnClickListener {
            try {
                startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
            } catch (_: Exception) {
                setStatus("Bluetooth ayarları açılamadı")
            }
        }
        controllerCard.addView(bluetoothSettingsButton, spaced())
        column.addView(controllerCard, spaced())

        column.addView(sectionHeader("EKRAN YANSITMA"))
        val mirrorCard = card()
        mirrorCard.setPadding(dp(14), dp(14), dp(14), dp(14))
        mirrorCard.addView(label("Bu uygulama iPhone görüntüsünü tablete almıyor.", 15f, white, true))
        mirrorCard.addView(label(
            "iPhone'daki Ekran Yansıtma menüsü Apple TV, AirPlay uyumlu TV veya Mac gibi bir AirPlay alıcısı ister. Bu tablet sürümü AirPlay alıcısı değildir; görüntüyü uygulama içinde gösteremez.",
            12f, muted
        ))
        val airPlayGuideButton = button("Apple'ın AirPlay kılavuzunu aç", false)
        airPlayGuideButton.setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://support.apple.com/guide/iphone/stream-video-and-audio-from-your-iphone-iphd668e80e6/ios")))
            } catch (_: Exception) {
                setStatus("Kılavuz açılmadı")
            }
        }
        mirrorCard.addView(airPlayGuideButton, spaced())
        column.addView(mirrorCard, spaced())

        val keyboardCard = card()
        keyboardCard.setPadding(dp(14), dp(12), dp(14), dp(12))
        keyboardCard.addView(label("KLAVYE", 12f, red, true))
        textInput = EditText(this).apply {
            hint = "Metin göndermek için dokun…"
            setHintTextColor(muted)
            setTextColor(white)
            textSize = 16f
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_DONE
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setBackgroundColor(Color.TRANSPARENT)
            setPadding(0, dp(10), 0, dp(4))
        }
        keyboardCard.addView(textInput)
        column.addView(keyboardCard, spaced())
        installTypingBridge()

        column.addView(sectionHeader("ÖNEMLİ BİLGİ"))
        val note = card()
        note.setPadding(dp(14), dp(14), dp(14), dp(14))
        note.addView(label(
            "Klavye, fare ve deneysel gamepad aktarımı Bluetooth HID kullanır; uygulama önde kalmalı ve oyunlar bu girdileri desteklemelidir. Uygulama girdileri ekrana dokunma hareketine dönüştürmez. iPhone görüntüsü AirPlay alıcısı olmadan bu tablette gösterilemez. AssistiveTouch'ı iPhone'da sen açmalısın.",
            13f, muted
        ))
        column.addView(note, spaced())
    }

    private fun sectionHeader(text: String): TextView =
        label(text, 11f, red, true).apply {
            setPadding(2, dp(20), 0, dp(9))
            letterSpacing = 0.12f
        }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = roundDrawable(panel, dp(18), Color.rgb(50, 32, 36), dp(1))
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setLineSpacing(dp(3).toFloat(), 1f)
        }

    private fun button(text: String, primary: Boolean): Button = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 14f
        setTextColor(if (primary) Color.WHITE else white)
        background = roundDrawable(
            if (primary) red else panel,
            dp(14),
            if (primary) red else Color.rgb(72, 58, 62),
            dp(1)
        )
        minHeight = dp(50)
        stateListAnimator = null
    }

    private fun spaced(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        }

    private fun roundDrawable(fill: Int, radius: Int, stroke: Int, strokeWidth: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radius.toFloat()
            if (strokeWidth > 0) setStroke(strokeWidth, stroke)
        }

    private fun makeQr(text: String): Bitmap? {
        return try {
            val hints = EnumMap<EncodeHintType, Any>(EncodeHintType::class.java)
            hints[EncodeHintType.MARGIN] = 1
            val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 420, 420, hints)
            val pixels = IntArray(matrix.width * matrix.height)
            for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                pixels[y * matrix.width + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            }
            Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
        } catch (_: Exception) {
            null
        }
    }

    private fun setStatus(message: String) {
        if (::statusLabel.isInitialized) statusLabel.text = message
    }

    private fun hasBluetoothPermission(): Boolean =
        Build.VERSION.SDK_INT < 31 || (
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
            )

    private fun ensureBluetoothPermission(): Boolean {
        if (hasBluetoothPermission()) return true
        if (Build.VERSION.SDK_INT >= 31) {
            requestPermissions(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE),
                bluetoothPermissionRequest
            )
        }
        return false
    }

    private fun startPairingFlow() {
        if (!hasBluetoothPermission()) {
            showPairGuideAfterPermission = true
            ensureBluetoothPermission()
            return
        }
        startHidProfile()
        showPairInstructions()
        requestDiscoverability()
    }

    private fun requestDiscoverability() {
        if (!hasBluetoothPermission()) return
        try {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
            }
            startActivityForResult(intent, discoverabilityRequest)
        } catch (_: Exception) {
            setStatus("Bluetooth görünürlüğü açılamadı; sistem ayarlarını kontrol et")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == discoverabilityRequest) {
            setStatus(
                if (resultCode != RESULT_CANCELED) "Tablet 2 dakika görünür · iPhone'da AssistiveTouch aygıtlarından seç"
                else "Bluetooth görünürlüğü reddedildi"
            )
        }
    }

    private fun showPairInstructions() {
        AlertDialog.Builder(this)
            .setTitle("iPhone'u eşleştir")
            .setMessage("1. Tabletin görünür olması için Android'in Bluetooth penceresinde İzin ver'e dokun; tablet 2 dakika görünür kalır.\n2. iPhone'da Ayarlar > Erişilebilirlik > Dokunma > AssistiveTouch > Aygıtlar > Bluetooth Aygıtları bölümüne git.\n3. Listede iPhone Desk'i seç. Önceki denemeden kalan eski iPhone Desk kaydını unutup yeniden eşleştir; HID tanımını düzelttim.\n\nEşleştirme tamamlanınca bu ekrandaki dokunmatik yüzeyi ve klavyeyi kullan. Tablet Bluetooth HID desteği sunmuyorsa eşleştirme yapılamaz.")
            .setPositiveButton("Tamam", null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun startHidProfile() {
        if (!hasBluetoothPermission() || profileRequested) return
        val adapter = bluetoothAdapter
        if (adapter == null) {
            setStatus("Bu tablette Bluetooth bulunamadı")
            return
        }
        if (!adapter.isEnabled) {
            setStatus("Önce Bluetooth'u aç")
            return
        }
        profileRequested = true
        try {
            val accepted = adapter.getProfileProxy(this, profileListener, BluetoothProfile.HID_DEVICE)
            if (!accepted) {
                profileRequested = false
                setStatus("Bu tablet Bluetooth HID cihaz profilini desteklemiyor")
            } else {
                setStatus("Bluetooth klavye/fare profili açılıyor…")
            }
        } catch (_: SecurityException) {
            profileRequested = false
            setStatus("Bluetooth izni gerekli")
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerHidProfile() {
        val hid = hidDevice ?: return
        try {
            val sdp = BluetoothHidDeviceAppSdpSettings(
                "iPhone Desk",
                "Bluetooth keyboard, mouse and gamepad for iPhone",
                "CART3R",
                BluetoothHidDevice.SUBCLASS1_COMBO,
                hidDescriptor
            )
            val registered = hid.registerApp(sdp, null, null, hidExecutor, hidCallback)
            if (!registered) setStatus("Tablet HID klavye/fare profilini kaydedemedi")
            else setStatus("iPhone'u Bluetooth ayarlarından eşleştir")
        } catch (_: SecurityException) {
            setStatus("Bluetooth izni gerekli")
        } catch (error: Exception) {
            setStatus("Bluetooth HID kullanılamıyor: " + (error.message ?: "destek yok"))
        }
    }

    @SuppressLint("MissingPermission")
    private fun refreshPairedDevices() {
        if (!::deviceList.isInitialized || !hasBluetoothPermission()) return
        deviceList.removeAllViews()
        val devices = try {
            bluetoothAdapter?.bondedDevices?.toList().orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        }
        if (devices.isEmpty()) {
            deviceList.addView(label("Henüz eşleşmiş cihaz yok. Önce Bluetooth eşleştirmesini yap.", 13f, muted))
            return
        }
        for (device in devices) {
            val row = button(
                (if (device == selectedDevice && connected) "●  " else "○  ") + safeDeviceName(device) + "  ·  bağlan",
                device == selectedDevice && connected
            )
            row.setOnClickListener {
                if (!hasBluetoothPermission()) return@setOnClickListener
                val hid = hidDevice
                if (hid == null || !appRegistered) {
                    setStatus("Bluetooth profili hazırlanıyor; biraz bekleyip yenile")
                    startHidProfile()
                    return@setOnClickListener
                }
                selectedDevice = device
                try {
                    val ok = hid.connect(device)
                    setStatus(if (ok) "Cihaza bağlanıyor…" else "Bağlantı başlatılamadı; iPhone'u yeniden eşleştir")
                } catch (_: SecurityException) {
                    setStatus("Bluetooth izni gerekli")
                }
            }
            deviceList.addView(row, spaced())
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeDeviceName(device: BluetoothDevice): String =
        try { device.name ?: "Bluetooth cihazı" } catch (_: SecurityException) { "Bluetooth cihazı" }

    private fun installTypingBridge() {
        textInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) { }
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (count > 0 && before == 0) {
                    val added = s?.subSequence(start, start + count)?.toString().orEmpty()
                    added.forEach { sendCharacter(it) }
                } else if (before > count) {
                    repeat(before - count) { sendKeyboardReport(42, 0) }
                }
            }
            override fun afterTextChanged(s: Editable?) { }
        })
    }

    private fun sendCharacter(character: Char) {
        val mapped = mapCharacter(character) ?: return
        sendKeyboardReport(mapped.first, mapped.second)
    }

    private fun mapCharacter(char: Char): Pair<Int, Int>? {
        if (char in 'a'..'z') return Pair(4 + char.code - 'a'.code, 0)
        if (char in 'A'..'Z') return Pair(4 + char.code - 'A'.code, 2)
        if (char in '1'..'9') return Pair(30 + char.code - '1'.code, 0)
        if (char == '0') return Pair(39, 0)
        return when (char) {
            ' ' -> Pair(44, 0)
            '\n' -> Pair(40, 0)
            '!' -> Pair(30, 2); '@' -> Pair(31, 2); '#' -> Pair(32, 2); '$' -> Pair(33, 2)
            '%' -> Pair(34, 2); '^' -> Pair(35, 2); '&' -> Pair(36, 2); '*' -> Pair(37, 2)
            '(' -> Pair(38, 2); ')' -> Pair(39, 2)
            '-' -> Pair(45, 0); '_' -> Pair(45, 2); '=' -> Pair(46, 0); '+' -> Pair(46, 2)
            '[' -> Pair(47, 0); '{' -> Pair(47, 2); ']' -> Pair(48, 0); '}' -> Pair(48, 2)
            '\\' -> Pair(49, 0); '|' -> Pair(49, 2); ';' -> Pair(51, 0); ':' -> Pair(51, 2)
            '\'' -> Pair(52, 0); '"' -> Pair(52, 2); 0x60.toChar() -> Pair(53, 0); '~' -> Pair(53, 2)
            ',' -> Pair(54, 0); '<' -> Pair(54, 2); '.' -> Pair(55, 0); '>' -> Pair(55, 2)
            '/' -> Pair(56, 0); '?' -> Pair(56, 2)
            else -> null
        }
    }

    private fun sendPhysicalKeyboardEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return false
        val keyCode = event.keyCode
        if (modifierMaskForKey(keyCode) != 0) {
            if (event.action == KeyEvent.ACTION_DOWN) pressedModifierKeyCodes.add(keyCode)
            else pressedModifierKeyCodes.remove(keyCode)
        } else {
            val usage = mapPhysicalKeyCode(keyCode) ?: return false
            if (event.action == KeyEvent.ACTION_DOWN) pressedKeyboardUsages.add(usage)
            else pressedKeyboardUsages.remove(usage)
        }
        sendPhysicalKeyboardReport()
        return true
    }

    private fun modifierMaskForKey(keyCode: Int): Int = when (keyCode) {
        KeyEvent.KEYCODE_CTRL_LEFT -> 0x01
        KeyEvent.KEYCODE_SHIFT_LEFT -> 0x02
        KeyEvent.KEYCODE_ALT_LEFT -> 0x04
        KeyEvent.KEYCODE_META_LEFT -> 0x08
        KeyEvent.KEYCODE_CTRL_RIGHT -> 0x10
        KeyEvent.KEYCODE_SHIFT_RIGHT -> 0x20
        KeyEvent.KEYCODE_ALT_RIGHT -> 0x40
        KeyEvent.KEYCODE_META_RIGHT -> 0x80
        else -> 0
    }

    private fun mapPhysicalKeyCode(keyCode: Int): Int? {
        if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) return 4 + keyCode - KeyEvent.KEYCODE_A
        if (keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) return 30 + keyCode - KeyEvent.KEYCODE_1
        if (keyCode == KeyEvent.KEYCODE_0) return 39
        if (keyCode in KeyEvent.KEYCODE_F1..KeyEvent.KEYCODE_F12) return 58 + keyCode - KeyEvent.KEYCODE_F1
        if (keyCode in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9) return 89 + keyCode - KeyEvent.KEYCODE_NUMPAD_1
        return when (keyCode) {
            KeyEvent.KEYCODE_ENTER -> 40
            KeyEvent.KEYCODE_ESCAPE -> 41
            KeyEvent.KEYCODE_DEL -> 42
            KeyEvent.KEYCODE_TAB -> 43
            KeyEvent.KEYCODE_SPACE -> 44
            KeyEvent.KEYCODE_MINUS -> 45
            KeyEvent.KEYCODE_EQUALS -> 46
            KeyEvent.KEYCODE_LEFT_BRACKET -> 47
            KeyEvent.KEYCODE_RIGHT_BRACKET -> 48
            KeyEvent.KEYCODE_BACKSLASH -> 49
            KeyEvent.KEYCODE_SEMICOLON -> 51
            KeyEvent.KEYCODE_APOSTROPHE -> 52
            KeyEvent.KEYCODE_GRAVE -> 53
            KeyEvent.KEYCODE_COMMA -> 54
            KeyEvent.KEYCODE_PERIOD -> 55
            KeyEvent.KEYCODE_SLASH -> 56
            KeyEvent.KEYCODE_CAPS_LOCK -> 57
            KeyEvent.KEYCODE_INSERT -> 73
            KeyEvent.KEYCODE_MOVE_HOME -> 74
            KeyEvent.KEYCODE_PAGE_UP -> 75
            KeyEvent.KEYCODE_FORWARD_DEL -> 76
            KeyEvent.KEYCODE_MOVE_END -> 77
            KeyEvent.KEYCODE_PAGE_DOWN -> 78
            KeyEvent.KEYCODE_DPAD_RIGHT -> 79
            KeyEvent.KEYCODE_DPAD_LEFT -> 80
            KeyEvent.KEYCODE_DPAD_DOWN -> 81
            KeyEvent.KEYCODE_DPAD_UP -> 82
            KeyEvent.KEYCODE_NUMPAD_DIVIDE -> 84
            KeyEvent.KEYCODE_NUMPAD_MULTIPLY -> 85
            KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> 86
            KeyEvent.KEYCODE_NUMPAD_ADD -> 87
            KeyEvent.KEYCODE_NUMPAD_ENTER -> 88
            KeyEvent.KEYCODE_NUMPAD_0 -> 98
            KeyEvent.KEYCODE_NUMPAD_DOT -> 99
            KeyEvent.KEYCODE_NUMPAD_COMMA -> 54
            KeyEvent.KEYCODE_NUMPAD_EQUALS -> 103
            else -> null
        }
    }

    private fun sendPhysicalKeyboardReport() {
        val device = selectedDevice ?: return
        if (!connected) return
        val report = ByteArray(8)
        report[0] = pressedModifierKeyCodes.fold(0) { mask, keyCode -> mask or modifierMaskForKey(keyCode) }.toByte()
        pressedKeyboardUsages.take(6).forEachIndexed { index, usage ->
            report[index + 2] = usage.toByte()
        }
        try {
            hidDevice?.sendReport(device, 2, report)
        } catch (_: SecurityException) {
            setStatus("Bluetooth izni gerekli")
        }
    }

    private fun clearPhysicalKeyboardState() {
        pressedKeyboardUsages.clear()
        pressedModifierKeyCodes.clear()
        sendPhysicalKeyboardReport()
    }

    private fun isGamepadKeyEvent(event: KeyEvent): Boolean =
        event.isFromSource(InputDevice.SOURCE_GAMEPAD) ||
            event.isFromSource(InputDevice.SOURCE_DPAD) ||
            event.isFromSource(InputDevice.SOURCE_JOYSTICK)

    private fun gamepadButtonIndex(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER -> 0
        KeyEvent.KEYCODE_BUTTON_B -> 1
        KeyEvent.KEYCODE_BUTTON_X -> 2
        KeyEvent.KEYCODE_BUTTON_Y -> 3
        KeyEvent.KEYCODE_BUTTON_L1 -> 4
        KeyEvent.KEYCODE_BUTTON_R1 -> 5
        KeyEvent.KEYCODE_BUTTON_L2 -> 6
        KeyEvent.KEYCODE_BUTTON_R2 -> 7
        KeyEvent.KEYCODE_BUTTON_SELECT -> 8
        KeyEvent.KEYCODE_BUTTON_START -> 9
        KeyEvent.KEYCODE_BUTTON_THUMBL -> 10
        KeyEvent.KEYCODE_BUTTON_THUMBR -> 11
        KeyEvent.KEYCODE_DPAD_UP -> 12
        KeyEvent.KEYCODE_DPAD_DOWN -> 13
        KeyEvent.KEYCODE_DPAD_LEFT -> 14
        KeyEvent.KEYCODE_DPAD_RIGHT -> 15
        else -> null
    }

    private fun sendPhysicalGamepadKeyEvent(event: KeyEvent): Boolean {
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) return false
        val index = gamepadButtonIndex(event.keyCode) ?: return false
        val mask = 1 shl index
        physicalGamepadKeyButtons = if (event.action == KeyEvent.ACTION_DOWN) {
            physicalGamepadKeyButtons or mask
        } else {
            physicalGamepadKeyButtons and mask.inv()
        }
        val deviceName = InputDevice.getDevice(event.deviceId)?.name ?: "Gamepad"
        updateGamepadStatus(deviceName)
        sendGamepadReport()
        return true
    }

    private fun handlePhysicalGamepadMotion(event: MotionEvent): Boolean {
        gamepadX = axisToHid(event.getAxisValue(MotionEvent.AXIS_X))
        gamepadY = axisToHid(event.getAxisValue(MotionEvent.AXIS_Y))
        gamepadRx = axisToHid(event.getAxisValue(MotionEvent.AXIS_RX))
        gamepadRy = axisToHid(event.getAxisValue(MotionEvent.AXIS_RY))
        gamepadLeftTrigger = triggerToHid(
            event.getAxisValue(MotionEvent.AXIS_LTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_BRAKE)
        )
        gamepadRightTrigger = triggerToHid(
            event.getAxisValue(MotionEvent.AXIS_RTRIGGER),
            event.getAxisValue(MotionEvent.AXIS_GAS)
        )
        var hat = 0
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        if (hatY < -0.5f) hat = hat or (1 shl 12)
        if (hatY > 0.5f) hat = hat or (1 shl 13)
        if (hatX < -0.5f) hat = hat or (1 shl 14)
        if (hatX > 0.5f) hat = hat or (1 shl 15)
        physicalGamepadHatButtons = hat
        val deviceName = InputDevice.getDevice(event.deviceId)?.name ?: "Gamepad"
        updateGamepadStatus(deviceName)
        sendGamepadReport()
        return true
    }

    private fun axisToHid(value: Float): Int {
        if (value > -0.035f && value < 0.035f) return 0
        return (value.coerceIn(-1f, 1f) * 127f).roundToInt().coerceIn(-127, 127)
    }

    private fun triggerToHid(primary: Float, fallback: Float): Int {
        val value = if (primary != 0f) primary else fallback
        val normalized = if (value < 0f) (value + 1f) / 2f else value
        return (normalized.coerceIn(0f, 1f) * 255f).roundToInt()
    }

    private fun updateGamepadStatus(deviceName: String) {
        if (::gamepadStatusLabel.isInitialized) gamepadStatusLabel.text = "Tablette algılandı: " + deviceName
    }

    private fun sendGamepadReport() {
        val device = selectedDevice ?: return
        if (!connected) return
        val buttons = physicalGamepadKeyButtons or physicalGamepadHatButtons
        try {
            hidDevice?.sendReport(device, 3, byteArrayOf(
                buttons.toByte(),
                (buttons shr 8).toByte(),
                gamepadX.toByte(),
                gamepadY.toByte(),
                gamepadRx.toByte(),
                gamepadRy.toByte(),
                gamepadLeftTrigger.toByte(),
                gamepadRightTrigger.toByte()
            ))
        } catch (_: SecurityException) {
            setStatus("Bluetooth izni gerekli")
        }
    }

    private fun clearPhysicalGamepadState() {
        physicalGamepadKeyButtons = 0
        physicalGamepadHatButtons = 0
        gamepadX = 0
        gamepadY = 0
        gamepadRx = 0
        gamepadRy = 0
        gamepadLeftTrigger = 0
        gamepadRightTrigger = 0
        sendGamepadReport()
    }

    private fun isPhysicalMouseEvent(event: MotionEvent): Boolean =
        event.isFromSource(InputDevice.SOURCE_MOUSE) ||
            event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)

    private fun handlePhysicalMouseEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER -> {
                lastPhysicalMouseX = event.x
                lastPhysicalMouseY = event.y
                updatePhysicalMouseButtons(event.buttonState, preserveRightDrag = true)
                return true
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                lastPhysicalMouseX = null
                lastPhysicalMouseY = null
                return true
            }
            MotionEvent.ACTION_DOWN -> {
                lastPhysicalMouseX = event.x
                lastPhysicalMouseY = event.y
                val state = if (event.buttonState == 0) MotionEvent.BUTTON_PRIMARY else event.buttonState
                updatePhysicalMouseButtons(state)
                sendMouseReport(physicalMouseButtons, 0, 0)
                return true
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_HOVER_MOVE -> {
                forwardPhysicalMouseMove(event)
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                physicalMouseButtons = 0
                rightDragScrolling = false
                rightDragScrollRemainder = 0f
                lastPhysicalMouseX = null
                lastPhysicalMouseY = null
                sendMouseReport(0, 0, 0)
                return true
            }
            MotionEvent.ACTION_BUTTON_PRESS, MotionEvent.ACTION_BUTTON_RELEASE -> {
                updatePhysicalMouseButtons(event.buttonState)
                sendMouseReport(physicalMouseButtons, 0, 0)
                return true
            }
            MotionEvent.ACTION_SCROLL -> {
                val wheel = event.getAxisValue(MotionEvent.AXIS_VSCROLL).roundToInt().coerceIn(-127, 127)
                if (wheel != 0) sendMouseReport(physicalMouseButtons, 0, 0, wheel)
                return true
            }
            else -> return false
        }
    }

    private fun updatePhysicalMouseButtons(state: Int, preserveRightDrag: Boolean = false) {
        val hasRightButton = state and MotionEvent.BUTTON_SECONDARY != 0
        if (hasRightButton && !rightDragScrolling) rightDragScrollRemainder = 0f
        rightDragScrolling = hasRightButton || (preserveRightDrag && rightDragScrolling)
        var buttons = 0
        if (state and MotionEvent.BUTTON_PRIMARY != 0) buttons = buttons or 0x01
        if (rightDragScrolling && rightDragCameraMode) buttons = buttons or 0x02
        if (state and MotionEvent.BUTTON_TERTIARY != 0) buttons = buttons or 0x04
        physicalMouseButtons = buttons
    }

    private fun forwardPhysicalMouseMove(event: MotionEvent) {
        val relativeSource = event.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)
        var dx = if (relativeSource) event.getAxisValue(MotionEvent.AXIS_RELATIVE_X).roundToInt() else 0
        var dy = if (relativeSource) event.getAxisValue(MotionEvent.AXIS_RELATIVE_Y).roundToInt() else 0
        val x = event.x
        val y = event.y
        if (!relativeSource) {
            val oldX = lastPhysicalMouseX
            val oldY = lastPhysicalMouseY
            if (oldX != null) dx = (x - oldX).roundToInt()
            if (oldY != null) dy = (y - oldY).roundToInt()
        } else if (dx == 0 && dy == 0) {
            val oldX = lastPhysicalMouseX
            val oldY = lastPhysicalMouseY
            if (oldX != null) dx = (x - oldX).roundToInt()
            if (oldY != null) dy = (y - oldY).roundToInt()
        }
        lastPhysicalMouseX = x
        lastPhysicalMouseY = y
        updatePhysicalMouseButtons(event.buttonState, preserveRightDrag = true)
        if (rightDragScrolling && !rightDragCameraMode) {
            if (dy != 0) sendRightDragScroll(dy)
            if (physicalMouseButtons != 0 && dx != 0) sendMouseReport(physicalMouseButtons, dx, 0)
        } else {
            sendMouseReport(physicalMouseButtons, dx, dy)
        }
    }

    private fun sendRightDragScroll(deltaY: Int) {
        rightDragScrollRemainder += -deltaY.toFloat() / dp(16).coerceAtLeast(1).toFloat()
        val wheel = rightDragScrollRemainder.toInt()
        if (wheel != 0) {
            rightDragScrollRemainder -= wheel
            sendMouseReport(physicalMouseButtons, 0, 0, wheel)
        }
    }

    private fun clearPhysicalMouseState() {
        physicalMouseButtons = 0
        rightDragScrolling = false
        rightDragScrollRemainder = 0f
        lastPhysicalMouseX = null
        lastPhysicalMouseY = null
        sendMouseReport(0, 0, 0)
    }

    private fun sendKeyboardReport(usage: Int, modifier: Int) {
        val device = selectedDevice ?: return
        if (!connected) return
        try {
            hidDevice?.sendReport(device, 2, byteArrayOf(modifier.toByte(), 0, usage.toByte(), 0, 0, 0, 0, 0))
            hidDevice?.sendReport(device, 2, ByteArray(8))
        } catch (_: SecurityException) {
            setStatus("Bluetooth izni gerekli")
        }
    }

    private fun sendMouseReport(buttons: Int, dx: Int, dy: Int, wheel: Int = 0) {
        val device = selectedDevice ?: return
        if (!connected) return
        try {
            val scaledX = (dx * mouseSensitivity).roundToInt().coerceIn(-127, 127)
            val directionY = if (invertMouseY) -1 else 1
            val scaledY = (dy * mouseSensitivity * directionY).roundToInt().coerceIn(-127, 127)
            hidDevice?.sendReport(device, 1, byteArrayOf(
                buttons.toByte(),
                scaledX.toByte(),
                scaledY.toByte(),
                wheel.coerceIn(-127, 127).toByte()
            ))
        } catch (_: SecurityException) {
            setStatus("Bluetooth izni gerekli")
        }
    }

    private inner class TouchPadView(context: Context) : View(context) {
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(31, 25, 28) }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(106, 42, 53)
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = muted
            textSize = dp(14).toFloat()
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        private var lastX = 0f
        private var lastY = 0f
        private var down = false

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val rect = RectF(0f, 0f, width.toFloat(), height.toFloat())
            canvas.drawRoundRect(rect, dp(14).toFloat(), dp(14).toFloat(), fillPaint)
            canvas.drawRoundRect(rect, dp(14).toFloat(), dp(14).toFloat(), borderPaint)
            textPaint.color = if (connected) white else muted
            canvas.drawText(
                if (connected) "Bağlandı · dokun ve sürükle" else "iPhone bağlanınca burada denetle",
                width / 2f, height / 2f, textPaint
            )
            if (connected) {
                val cx = width / 2f
                val cy = height / 2f + dp(30)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = red; style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat() }
                canvas.drawCircle(cx, cy, dp(8).toFloat(), p)
                canvas.drawLine(cx - dp(14), cy, cx + dp(14), cy, p)
                canvas.drawLine(cx, cy - dp(14), cx, cy + dp(14), p)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!connected) return true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    lastX = event.x
                    lastY = event.y
                    down = true
                    sendMouseReport(1, 0, 0)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (down) {
                        val dx = ((event.x - lastX) * 1.5f).roundToInt()
                        val dy = ((event.y - lastY) * 1.5f).roundToInt()
                        if (dx != 0 || dy != 0) sendMouseReport(1, dx, dy)
                        lastX = event.x
                        lastY = event.y
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    down = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    sendMouseReport(0, 0, 0)
                    performClick()
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    down = false
                    parent?.requestDisallowInterceptTouchEvent(false)
                    sendMouseReport(0, 0, 0)
                    return true
                }
            }
            return true
        }

        override fun performClick(): Boolean {
            super.performClick()
            return true
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
