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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class PairedPrinterDevice(
    val name: String,
    val address: String
)

sealed interface ThermalPrintResult {
    data class Success(val jobId: Long) : ThermalPrintResult
    data object Stopped : ThermalPrintResult
    data class Error(
        val message: String,
        val isConnectionLost: Boolean = false,
        val isPrinterMissing: Boolean = false,
        val isPermissionMissing: Boolean = false
    ) : ThermalPrintResult
}

sealed interface PrintJobStatus {
    data object Idle : PrintJobStatus
    data object Preparing : PrintJobStatus
    data class Connecting(val printerName: String) : PrintJobStatus
    data class Sending(val progress: Float) : PrintJobStatus
    data class Success(val jobId: Long, val linesCount: Int, val lengthMm: Float) : PrintJobStatus
    data object Stopped : PrintJobStatus
    data class Error(
        val message: String,
        val isConnectionLost: Boolean = false,
        val isPrinterMissing: Boolean = false,
        val isPermissionMissing: Boolean = false
    ) : PrintJobStatus
}

/**
 * Abstraction over a single-use thermal printer stream so job isolation,
 * zero accumulation, and non-overlapping lock semantics can be verified in JVM tests.
 */
interface EscPosConnection : AutoCloseable {
    fun writeChunk(data: ByteArray, offset: Int, count: Int)
    fun flush()
}

interface EscPosTransport {
    fun openConnection(deviceAddress: String): EscPosConnection
}

/**
 * Pure job runner enforcing:
 * - Global single-job Mutex + AtomicBoolean duplicate-tap guard
 * - Brand-new connection & stream per job (never reused)
 * - Small chunk pacing so small thermal printer buffers never drop bytes
 * - Drain delay before closing so printers finish parsing the last GS v 0 band
 * - Zero partial retries on error
 */
class ThermalPrintJobRunner(
    private val transport: EscPosTransport,
    private val chunkSize: Int = 256,
    private val defaultPacingMs: Long = 14L,
    private val drainBeforeCloseMs: Long = 450L,
    private val postCloseCooldownMs: Long = 350L
) {
    private val jobMutex = Mutex()
    private val isActive = AtomicBoolean(false)
    private val stopRequested = AtomicBoolean(false)
    private val jobCounter = AtomicLong(0L)
    private val lastJobAborted = AtomicBoolean(false)

    @Volatile
    private var activeConnection: EscPosConnection? = null

    val isBusy: Boolean get() = isActive.get()

    fun requestStop() {
        stopRequested.set(true)
        runCatching { activeConnection?.close() }
    }

    suspend fun sendJob(
        deviceAddress: String,
        payloadBuilder: () -> ByteArray,
        pacingMs: Long = defaultPacingMs,
        onConnecting: () -> Unit = {},
        onProgress: (Float) -> Unit = {}
    ): ThermalPrintResult = withContext(Dispatchers.IO) {
        if (!jobMutex.tryLock()) {
            return@withContext ThermalPrintResult.Error("توجد عملية طباعة جارية بالفعل")
        }
        if (!isActive.compareAndSet(false, true)) {
            jobMutex.unlock()
            return@withContext ThermalPrintResult.Error("توجد عملية طباعة جارية بالفعل")
        }

        stopRequested.set(false)
        var connection: EscPosConnection? = null
        val jobId = jobCounter.incrementAndGet()
        var builtBytes = ByteArray(0)

        try {
            // Build a brand-new, clean ByteArray for this job only
            val bytes = payloadBuilder()
            builtBytes = bytes
            if (bytes.isEmpty()) {
                return@withContext ThermalPrintResult.Error("لا يوجد محتوى للطباعة في النطاق المحدد")
            }

            // Extra settle delay if the previous job ended abnormally or was aborted mid-raster
            if (lastJobAborted.getAndSet(false) && postCloseCooldownMs > 0L) {
                delay(postCloseCooldownMs * 2)
            }

            onConnecting()
            connection = transport.openConnection(deviceAddress)
            activeConnection = connection

            if (stopRequested.get()) {
                lastJobAborted.set(true)
                ThermalPrintDiagnostics.record(jobId, builtBytes, "STOPPED_BEFORE_SEND")
                return@withContext ThermalPrintResult.Stopped
            }

            val total = bytes.size
            var offset = 0
            while (offset < total) {
                if (stopRequested.get()) {
                    lastJobAborted.set(true)
                    ThermalPrintDiagnostics.record(jobId, builtBytes, "STOPPED_MID_SEND")
                    return@withContext ThermalPrintResult.Stopped
                }
                val count = minOf(chunkSize, total - offset)
                connection.writeChunk(bytes, offset, count)
                offset += count
                onProgress(offset.toFloat() / total.toFloat())
                if (offset < total && pacingMs > 0L) {
                    delay(pacingMs)
                }
            }

            connection.flush()
            // Allow BT RFCOMM stack and printer firmware to finish draining the final band
            // before tearing down the socket (prevents truncating GS v 0 and corrupting the next job!)
            if (drainBeforeCloseMs > 0L && !stopRequested.get()) {
                delay(drainBeforeCloseMs)
            }

            ThermalPrintDiagnostics.record(jobId, builtBytes, "SUCCESS")
            ThermalPrintResult.Success(jobId)
        } catch (ioe: IOException) {
            lastJobAborted.set(true)
            if (stopRequested.get()) {
                ThermalPrintDiagnostics.record(jobId, builtBytes, "STOPPED_IO")
                ThermalPrintResult.Stopped
            } else {
                ThermalPrintDiagnostics.record(jobId, builtBytes, "ERROR_IO")
                ThermalPrintResult.Error(
                    message = ioe.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: "فقد الاتصال بالطابعة — تحقق من تشغيلها ثم أعد المحاولة",
                    isConnectionLost = true
                )
            }
        } catch (ce: CancellationException) {
            lastJobAborted.set(true)
            ThermalPrintDiagnostics.record(jobId, builtBytes, "CANCELLED")
            ThermalPrintResult.Stopped
        } catch (se: SecurityException) {
            lastJobAborted.set(true)
            ThermalPrintDiagnostics.record(jobId, builtBytes, "ERROR_PERMISSION")
            ThermalPrintResult.Error(
                message = "تم رفض إذن البلوتوث",
                isPermissionMissing = true
            )
        } catch (t: Throwable) {
            lastJobAborted.set(true)
            ThermalPrintDiagnostics.record(jobId, builtBytes, "ERROR_UNKNOWN")
            ThermalPrintResult.Error(
                message = t.localizedMessage?.takeIf { it.isNotBlank() } ?: "تعذّر إرسال مهمة الطباعة",
                isConnectionLost = true
            )
        } finally {
            try {
                runCatching { connection?.close() }
                activeConnection = null
                stopRequested.set(false)
                if (postCloseCooldownMs > 0L) {
                    withContext(NonCancellable) {
                        delay(postCloseCooldownMs)
                    }
                }
            } finally {
                isActive.set(false)
                if (jobMutex.isLocked) {
                    runCatching { jobMutex.unlock() }
                }
            }
        }
    }
}

private class BluetoothEscPosConnection(
    private val socket: BluetoothSocket,
    private val output: OutputStream
) : EscPosConnection {
    override fun writeChunk(data: ByteArray, offset: Int, count: Int) {
        output.write(data, offset, count)
    }

    override fun flush() {
        output.flush()
    }

    override fun close() {
        runCatching { output.flush() }
        runCatching { output.close() }
        runCatching { socket.close() }
    }
}

/**
 * Process-wide singleton Bluetooth SPP ESC/POS client shared between the Editor one-tap
 * print action and ThermalPrintScreen so two jobs can NEVER collide on the same printer.
 */
class ThermalPrinterClient(private val context: Context) {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private val _status = MutableStateFlow<PrintJobStatus>(PrintJobStatus.Idle)
    val status: StateFlow<PrintJobStatus> = _status.asStateFlow()

    @SuppressLint("MissingPermission")
    private val bluetoothTransport = object : EscPosTransport {
        override fun openConnection(deviceAddress: String): EscPosConnection {
            val adapter = bluetoothAdapter()
                ?: throw IOException("الجهاز لا يدعم البلوتوث")
            if (!adapter.isEnabled) {
                throw IOException("يرجى تشغيل البلوتوث أولاً")
            }
            val device = adapter.getRemoteDevice(deviceAddress)
            val socket = device.createRfcommSocketToServiceRecord(sppUuid)
            runCatching { adapter.cancelDiscovery() }
            try {
                socket.connect()
                val out = socket.outputStream
                return BluetoothEscPosConnection(socket, out)
            } catch (e: Exception) {
                runCatching { socket.close() }
                throw e
            }
        }
    }

    private val jobRunner = ThermalPrintJobRunner(
        transport = bluetoothTransport,
        chunkSize = 256,
        defaultPacingMs = 14L,
        drainBeforeCloseMs = 450L,
        postCloseCooldownMs = 350L
    )

    val isPrinting: Boolean get() = jobRunner.isBusy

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

    fun isBluetoothEnabled(): Boolean = runCatching {
        bluetoothAdapter()?.isEnabled == true
    }.getOrDefault(false)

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

    fun isPrinterPaired(address: String): Boolean {
        if (address.isBlank()) return false
        return listPairedPrinters().any { it.address.equals(address, ignoreCase = true) }
    }

    fun requestStop() {
        jobRunner.requestStop()
    }

    fun clearStatus() {
        if (!jobRunner.isBusy) {
            _status.value = PrintJobStatus.Idle
        }
    }

    suspend fun printIsolatedPayload(
        printerName: String,
        deviceAddress: String,
        pacingMs: Long,
        buildPayload: () -> ThermalPrintPayload
    ): ThermalPrintResult {
        if (!hasBluetoothPermission()) {
            val err = ThermalPrintResult.Error(
                message = "يرجى منح إذن الاتصال بالبلوتوث",
                isPermissionMissing = true
            )
            _status.value = PrintJobStatus.Error(err.message, isPermissionMissing = true)
            return err
        }
        val adapter = bluetoothAdapter()
        if (adapter == null) {
            val err = ThermalPrintResult.Error("الجهاز لا يدعم البلوتوث")
            _status.value = PrintJobStatus.Error(err.message)
            return err
        }
        val btEnabled = runCatching { adapter.isEnabled }.getOrDefault(false)
        if (!btEnabled) {
            val err = ThermalPrintResult.Error(
                message = "البلوتوث متوقف — شغّل البلوتوث لإعادة الاتصال بالطابعة",
                isConnectionLost = true
            )
            _status.value = PrintJobStatus.Error(err.message, isConnectionLost = true)
            return err
        }
        if (!isPrinterPaired(deviceAddress)) {
            val err = ThermalPrintResult.Error(
                message = "الطابعة المحفوظة ($printerName) غير متاحة أو تم إلغاء اقترانها",
                isPrinterMissing = true
            )
            _status.value = PrintJobStatus.Error(err.message, isPrinterMissing = true)
            return err
        }

        _status.value = PrintJobStatus.Preparing
        var renderedLines = 0
        var renderedLengthMm = 0f
        var emptyPayload = false

        val result = jobRunner.sendJob(
            deviceAddress = deviceAddress,
            pacingMs = pacingMs,
            payloadBuilder = {
                val payload = buildPayload()
                renderedLines = payload.linesCount
                renderedLengthMm = payload.estimatedLengthMm
                emptyPayload = payload.isEmpty
                payload.escPosBytes
            },
            onConnecting = {
                _status.value = PrintJobStatus.Connecting(printerName)
            },
            onProgress = { progress ->
                _status.value = PrintJobStatus.Sending(progress)
            }
        )

        when (result) {
            is ThermalPrintResult.Success -> {
                _status.value = PrintJobStatus.Success(
                    jobId = result.jobId,
                    linesCount = renderedLines,
                    lengthMm = renderedLengthMm
                )
            }
            ThermalPrintResult.Stopped -> {
                _status.value = PrintJobStatus.Stopped
            }
            is ThermalPrintResult.Error -> {
                val finalMessage = if (emptyPayload) {
                    "لا توجد كتابة في الصفحة الحالية — لن تُرسل صفحة فارغة"
                } else {
                    result.message
                }
                _status.value = PrintJobStatus.Error(
                    message = finalMessage,
                    isConnectionLost = result.isConnectionLost,
                    isPrinterMissing = result.isPrinterMissing,
                    isPermissionMissing = result.isPermissionMissing
                )
            }
        }
        return result
    }
}
