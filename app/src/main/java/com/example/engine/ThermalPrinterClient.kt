package com.example.engine

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class PairedPrinterDevice(
    val name: String,
    val address: String
)

sealed interface ThermalPrintResult {
    data object Success : ThermalPrintResult
    data object Stopped : ThermalPrintResult
    data class Error(val message: String) : ThermalPrintResult
}

class ThermalPrinterClient(private val context: Context) {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val isPrintingGuard = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)

    @Volatile
    private var activeSocket: BluetoothSocket? = null

    fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun bluetoothAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    fun isBluetoothAvailable(): Boolean = bluetoothAdapter() != null

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter()?.isEnabled == true

    @SuppressLint("MissingPermission")
    fun listPairedPrinters(): List<PairedPrinterDevice> {
        if (!hasBluetoothPermission()) return emptyList()
        val adapter = bluetoothAdapter() ?: return emptyList()
        if (!adapter.isEnabled) return emptyList()
        return runCatching {
            adapter.bondedDevices.orEmpty()
                .map { device ->
                    PairedPrinterDevice(
                        name = device.name?.takeIf { it.isNotBlank() } ?: "Bluetooth Printer",
                        address = device.address
                    )
                }
                .sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    fun requestStop() {
        stopRequested.set(true)
        runCatching { activeSocket?.close() }
    }

    @SuppressLint("MissingPermission")
    suspend fun printBytes(
        deviceAddress: String,
        escPosBytes: ByteArray,
        onStatusChanged: (String) -> Unit
    ): ThermalPrintResult = withContext(Dispatchers.IO) {
        if (!isPrintingGuard.compareAndSet(false, true)) {
            return@withContext ThermalPrintResult.Error("توجد عملية طباعة جارية بالفعل")
        }
        stopRequested.set(false)
        var socket: BluetoothSocket? = null
        try {
            if (!hasBluetoothPermission()) {
                return@withContext ThermalPrintResult.Error("يرجى منح إذن الاتصال بالبلوتوث")
            }
            val adapter = bluetoothAdapter()
                ?: return@withContext ThermalPrintResult.Error("الجهاز لا يدعم البلوتوث")
            if (!adapter.isEnabled) {
                return@withContext ThermalPrintResult.Error("يرجى تشغيل البلوتوث أولاً")
            }

            onStatusChanged("جاري الاتصال بالطابعة…")
            val device = adapter.getRemoteDevice(deviceAddress)
            socket = device.createRfcommSocketToServiceRecord(sppUuid)
            activeSocket = socket
            runCatching { adapter.cancelDiscovery() }
            socket.connect()

            if (stopRequested.get()) {
                return@withContext ThermalPrintResult.Stopped
            }

            onStatusChanged("جاري إرسال البيانات للطابعة…")
            val output = socket.outputStream
            val chunkSize = 512
            var offset = 0
            while (offset < escPosBytes.size) {
                if (stopRequested.get()) {
                    return@withContext ThermalPrintResult.Stopped
                }
                val count = minOf(chunkSize, escPosBytes.size - offset)
                output.write(escPosBytes, offset, count)
                offset += count
            }
            output.flush()
            onStatusChanged("تمت الطباعة بنجاح")
            ThermalPrintResult.Success
        } catch (ioe: IOException) {
            if (stopRequested.get()) {
                ThermalPrintResult.Stopped
            } else {
                ThermalPrintResult.Error(ioe.localizedMessage ?: "تعذّر الاتصال بالطابعة")
            }
        } catch (se: SecurityException) {
            ThermalPrintResult.Error("تم رفض إذن البلوتوث")
        } finally {
            runCatching { socket?.close() }
            activeSocket = null
            isPrintingGuard.set(false)
            stopRequested.set(false)
        }
    }
}
