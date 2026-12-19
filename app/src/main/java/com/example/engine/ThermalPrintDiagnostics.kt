package com.example.engine

import java.util.zip.CRC32

data class PrintJobDiagnosticEntry(
    val jobId: Long,
    val timestampMs: Long,
    val byteCount: Int,
    val bandCount: Int,
    val totalRows: Int,
    val crc32Hex: String,
    val framingValid: Boolean,
    val outcome: String
)

/**
 * Lightweight thread-safe diagnostic ring buffer for verifying that repeated thermal
 * print jobs produce strictly identical CRC32 checksums, valid ESC/POS framing,
 * and zero accumulated bytes across reprints.
 */
object ThermalPrintDiagnostics {
    private const val MAX_ENTRIES = 16
    private val entries = ArrayDeque<PrintJobDiagnosticEntry>()

    @Synchronized
    fun record(
        jobId: Long,
        bytes: ByteArray,
        outcome: String
    ): PrintJobDiagnosticEntry {
        val validation = ThermalPrintEngine.validateEscPosRasterFraming(bytes)
        val crc = CRC32().apply { update(bytes) }.value
        val entry = PrintJobDiagnosticEntry(
            jobId = jobId,
            timestampMs = System.currentTimeMillis(),
            byteCount = bytes.size,
            bandCount = validation.bandCount,
            totalRows = validation.totalRows,
            crc32Hex = "%08X".format(crc),
            framingValid = validation.valid,
            outcome = outcome
        )
        if (entries.size >= MAX_ENTRIES) {
            entries.removeFirst()
        }
        entries.addLast(entry)
        return entry
    }

    @Synchronized
    fun recentEntries(): List<PrintJobDiagnosticEntry> = entries.toList().reversed()

    @Synchronized
    fun latest(): PrintJobDiagnosticEntry? = entries.lastOrNull()

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
