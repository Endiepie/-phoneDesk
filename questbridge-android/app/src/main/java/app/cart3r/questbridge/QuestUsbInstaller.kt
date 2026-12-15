package app.cart3r.questbridge

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import app.cart3r.questbridge.adb.AdbSideloadProgress
import app.cart3r.questbridge.adb.AdbUsbDevice
import app.cart3r.questbridge.adb.FastbootMode
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileInputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class QuestUsbInstaller(context: Context) {
    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as UsbManager

    fun findAdbDevices(): List<UsbDevice> = usbManager.deviceList.values
        .filter { adbInterface(it) != null }
        .sortedBy { it.deviceName }

    fun hasPermission(device: UsbDevice): Boolean = usbManager.hasPermission(device)

    fun installFromRecovery(
        device: UsbDevice,
        firmwareZip: File,
        onStatus: (String) -> Unit,
        onProgress: (AdbSideloadProgress) -> Unit,
        onFinished: (Boolean, String) -> Unit
    ) {
        if (!firmwareZip.isFile || firmwareZip.length() <= 0L) {
            onFinished(false, "Firmware ZIP bulunamadı veya boş.")
            return
        }
        val adb = adbInterface(device)
        if (adb == null) {
            onFinished(false, "USB ADB arayüzü bulunamadı. USB-C veri/OTG kablosunu kontrol et.")
            return
        }
        val connection: UsbDeviceConnection = usbManager.openDevice(device)
            ?: run {
                onFinished(false, "Quest USB bağlantısı açılamadı.")
                return
            }
        if (!connection.claimInterface(adb.usbInterface, true)) {
            connection.close()
            onFinished(false, "Quest USB arayüzüne erişilemedi.")
            return
        }

        val present = AtomicBoolean(true)
        val protocol = AdbUsbDevice(
            usbDevice = device,
            connection = connection,
            usbInterface = adb.usbInterface,
            inEndpoint = adb.inEndpoint,
            outEndpoint = adb.outEndpoint,
            keyStorageDir = File(appContext.filesDir, "adb-keys"),
            isDevicePresent = {
                present.get() && usbManager.deviceList.containsKey(device.deviceName)
            }
        )

        thread(name = "quest-firmware-sideload") {
            try {
                onStatus("Quest USB bağlantısı kontrol ediliyor…")
                val banner = runBlocking {
                    protocol.connectHandshake(waitForUserAuthMs = 1500L)
                }
                if (banner == null) {
                    onFinished(false, "Quest yanıt vermedi. Recovery menüsünde ADB sideload modunu seç.")
                    return@thread
                }
                if (banner.mode != FastbootMode.ADB_SIDELOAD) {
                    onFinished(
                        false,
                        "USB cihazı ADB modunda, Recovery sideload modunda değil. Quest'i kapat; güç + ses kısma ile Recovery'yi aç ve “Sideload update / Apply update from ADB” seç."
                    )
                    return@thread
                }

                onStatus("Quest bulundu · ${banner.productName}. Paket gönderiliyor…")
                val (ok, message) = runBlocking {
                    protocol.sideloadZip(
                        fileName = firmwareZip.name,
                        totalBytes = firmwareZip.length(),
                        openSeekableChannel = {
                            val input = FileInputStream(firmwareZip)
                            Pair(input, input.channel)
                        },
                        isCancelled = { !present.get() },
                        onProgress = onProgress
                    )
                }
                onFinished(ok, message)
            } catch (error: Exception) {
                onFinished(false, error.message ?: "USB kurulum hatası.")
            } finally {
                present.set(false)
                protocol.close()
            }
        }
    }

    private data class AdbInterface(
        val usbInterface: UsbInterface,
        val inEndpoint: UsbEndpoint,
        val outEndpoint: UsbEndpoint
    )

    private fun adbInterface(device: UsbDevice): AdbInterface? {
        for (index in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(index)
            if (usbInterface.interfaceClass != 255 ||
                usbInterface.interfaceSubclass != 66 ||
                usbInterface.interfaceProtocol != 1
            ) continue

            var input: UsbEndpoint? = null
            var output: UsbEndpoint? = null
            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                if (endpoint.direction == UsbConstants.USB_DIR_IN) input = endpoint
                if (endpoint.direction == UsbConstants.USB_DIR_OUT) output = endpoint
            }
            if (input != null && output != null) {
                return AdbInterface(usbInterface, input, output)
            }
        }
        return null
    }
}
