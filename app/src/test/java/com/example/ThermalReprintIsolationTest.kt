package com.example

import com.example.engine.EscPosConnection
import com.example.engine.EscPosTransport
import com.example.engine.ThermalPaperWidth
import com.example.engine.ThermalPrintEngine
import com.example.engine.ThermalPrintJobRunner
import com.example.engine.ThermalPrintResult
import com.example.model.ThermalPrinterSettings
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

class ThermalReprintIsolationTest {

    private class RecordedConnection(
        val buffer: ByteArrayOutputStream = ByteArrayOutputStream(),
        var closed: Boolean = false,
        var flushed: Boolean = false,
        private val failAfterBytes: Int = -1,
        private val writeDelayMs: Long = 0L
    ) : EscPosConnection {
        private var written = 0

        override fun writeChunk(data: ByteArray, offset: Int, count: Int) {
            if (writeDelayMs > 0L) Thread.sleep(writeDelayMs)
            if (failAfterBytes in 0 until (written + count)) {
                throw IOException("Simulated Bluetooth disconnect mid-stream")
            }
            buffer.write(data, offset, count)
            written += count
        }

        override fun flush() {
            flushed = true
        }

        override fun close() {
            closed = true
        }

        fun bytes(): ByteArray = buffer.toByteArray()
    }

    private class FakeTransport(
        private val connectionFactory: (Int) -> RecordedConnection = { RecordedConnection() }
    ) : EscPosTransport {
        val connections = mutableListOf<RecordedConnection>()
        val openCount = AtomicInteger(0)

        override fun openConnection(deviceAddress: String): EscPosConnection {
            val idx = openCount.incrementAndGet()
            val conn = connectionFactory(idx)
            synchronized(connections) {
                connections.add(conn)
            }
            return conn
        }
    }

    private fun renderSampleRaster(width: Int, height: Int, seed: Int, feedDots: Int = 0): ByteArray {
        return ThermalPrintEngine.encodeMonochromeRasterToEscPos(
            width = width,
            height = height,
            feedDotsAfterPrint = feedDots
        ) { x, y ->
            // Deterministic pattern representing Arabic strokes, numbers, and punctuation
            ((x * 7 + y * 13 + seed * 31) % 19 == 0) || (y == height / 2 && x % 3 == 0)
        }
    }

    @Test
    fun singlePrint_validEscPosFramingAndZeroExtraFeed() {
        val payload = renderSampleRaster(width = ThermalPaperWidth.MM_58.widthDots, height = 72, seed = 1, feedDots = 0)
        val validation = ThermalPrintEngine.validateEscPosRasterFraming(payload)
        assertTrue(validation.reason ?: "", validation.valid)
        assertEquals(3, validation.bandCount) // 72 / 24 = 3 bands
        assertEquals(72, validation.totalRows)
        assertEquals(48, validation.widthBytes) // 384 / 8 = 48
        assertEquals(0, validation.trailingFeedDots)
    }

    @Test
    fun reprintTwoAndFiveAndTenTimes_byteForByteIdenticalWithNoAccumulation() = runBlocking {
        val transport = FakeTransport()
        val runner = ThermalPrintJobRunner(
            transport = transport,
            chunkSize = 256,
            defaultPacingMs = 0L,
            drainBeforeCloseMs = 0L,
            postCloseCooldownMs = 0L
        )
        val reference = renderSampleRaster(384, 96, seed = 42, feedDots = 0)

        repeat(10) { idx ->
            val result = runner.sendJob(
                deviceAddress = "AA:BB:CC:DD:EE:FF",
                payloadBuilder = { renderSampleRaster(384, 96, seed = 42, feedDots = 0) },
                pacingMs = 0L
            )
            assertTrue("Print #${idx + 1} should succeed", result is ThermalPrintResult.Success)
            assertEquals((idx + 1).toLong(), (result as ThermalPrintResult.Success).jobId)
        }

        assertEquals(10, transport.connections.size)
        transport.connections.forEachIndexed { idx, conn ->
            assertTrue("Connection #${idx + 1} must be flushed", conn.flushed)
            assertTrue("Connection #${idx + 1} must be closed", conn.closed)
            assertArrayEquals("Print #${idx + 1} must be identical to Print #1", reference, conn.bytes())
            val validation = ThermalPrintEngine.validateEscPosRasterFraming(conn.bytes())
            assertTrue("Print #${idx + 1} framing must be valid: ${validation.reason}", validation.valid)
        }
    }

    @Test
    fun sequentialDifferentPages_neverCrossContaminate() = runBlocking {
        val transport = FakeTransport()
        val runner = ThermalPrintJobRunner(transport, chunkSize = 256, defaultPacingMs = 0L, drainBeforeCloseMs = 0L, postCloseCooldownMs = 0L)

        val pageA = renderSampleRaster(384, 48, seed = 1)
        val pageB = renderSampleRaster(384, 120, seed = 9)
        val pageARepeat = renderSampleRaster(384, 48, seed = 1)

        runner.sendJob("PRINTER", { renderSampleRaster(384, 48, seed = 1) }, pacingMs = 0L)
        runner.sendJob("PRINTER", { renderSampleRaster(384, 120, seed = 9) }, pacingMs = 0L)
        runner.sendJob("PRINTER", { renderSampleRaster(384, 48, seed = 1) }, pacingMs = 0L)

        assertArrayEquals(pageA, transport.connections[0].bytes())
        assertArrayEquals(pageB, transport.connections[1].bytes())
        assertArrayEquals(pageARepeat, transport.connections[2].bytes())
    }

    @Test
    fun shortAndLongPages_stayWithinSafeBandBufferLimit() {
        // Very short note (3 rows on 58mm)
        val shortPayload = renderSampleRaster(ThermalPaperWidth.MM_58.widthDots, height = 3, seed = 3, feedDots = 0)
        val shortVal = ThermalPrintEngine.validateEscPosRasterFraming(shortPayload)
        assertTrue(shortVal.valid)
        assertEquals(1, shortVal.bandCount)
        assertEquals(3, shortVal.totalRows)
        assertEquals(0, shortVal.trailingFeedDots)

        // Very long page (500 rows on 80mm) -> max band payload = 72 * 24 = 1,728 bytes (< 2 KB)
        val longPayload80 = renderSampleRaster(ThermalPaperWidth.MM_80.widthDots, height = 500, seed = 7, feedDots = 20)
        val longVal = ThermalPrintEngine.validateEscPosRasterFraming(longPayload80)
        assertTrue(longVal.reason ?: "", longVal.valid)
        assertEquals(21, longVal.bandCount) // ceil(500 / 24) = 21
        assertEquals(500, longVal.totalRows)
        assertEquals(72, longVal.widthBytes) // 576 / 8 = 72
        assertEquals(20, longVal.trailingFeedDots)
        assertTrue(longVal.widthBytes * ThermalPrintEngine.SAFE_BAND_HEIGHT <= 2048)
    }

    @Test
    fun duplicateConcurrentTap_executesOnlySinglePrintJob() = runBlocking {
        val transport = FakeTransport { RecordedConnection(writeDelayMs = 25L) }
        val runner = ThermalPrintJobRunner(transport, chunkSize = 256, defaultPacingMs = 10L, drainBeforeCloseMs = 0L, postCloseCooldownMs = 0L)

        val first = async {
            runner.sendJob("PRINTER", { renderSampleRaster(384, 96, seed = 5) })
        }
        delay(10L) // Ensure first job holds the Mutex lock
        val duplicate = async {
            runner.sendJob("PRINTER", { renderSampleRaster(384, 96, seed = 5) })
        }

        val r1 = first.await()
        val r2 = duplicate.await()

        assertTrue(r1 is ThermalPrintResult.Success)
        assertTrue(r2 is ThermalPrintResult.Error)
        assertEquals("Only one connection must be opened for overlapping taps", 1, transport.openCount.get())
    }

    @Test
    fun disconnectMidStream_doesNotRetryPartialData_andNextJobSucceedsCleanly() = runBlocking {
        val transport = FakeTransport { attempt ->
            if (attempt == 1) RecordedConnection(failAfterBytes = 300) else RecordedConnection()
        }
        val runner = ThermalPrintJobRunner(transport, chunkSize = 256, defaultPacingMs = 0L, drainBeforeCloseMs = 0L, postCloseCooldownMs = 0L)

        val failed = runner.sendJob("PRINTER", { renderSampleRaster(384, 72, seed = 11) }, pacingMs = 0L)
        assertTrue(failed is ThermalPrintResult.Error)
        assertTrue((failed as ThermalPrintResult.Error).isConnectionLost)
        assertTrue(transport.connections[0].closed)
        // Must NOT auto-retry inside sendJob
        assertEquals(1, transport.openCount.get())

        // Reconnect: fresh job must contain clean, complete, valid raster payload
        val retried = runner.sendJob("PRINTER", { renderSampleRaster(384, 72, seed = 11) }, pacingMs = 0L)
        assertTrue(retried is ThermalPrintResult.Success)
        assertEquals(2, transport.openCount.get())
        assertTrue(transport.connections[1].closed)
        assertArrayEquals(
            renderSampleRaster(384, 72, seed = 11),
            transport.connections[1].bytes()
        )
    }

    @Test
    fun validator_rejectsGarbledStrayBytesOrTruncatedStream() {
        val valid = renderSampleRaster(384, 24, seed = 1)
        assertTrue(ThermalPrintEngine.validateEscPosRasterFraming(valid).valid)

        val withStrayDigits = valid + "1234567890".toByteArray(Charsets.US_ASCII)
        assertFalse(ThermalPrintEngine.validateEscPosRasterFraming(withStrayDigits).valid)

        val missingHeader = valid.copyOfRange(2, valid.size)
        assertFalse(ThermalPrintEngine.validateEscPosRasterFraming(missingHeader).valid)

        val truncated = valid.copyOfRange(0, valid.size - 10)
        assertFalse(ThermalPrintEngine.validateEscPosRasterFraming(truncated).valid)
    }

    @Test
    fun printerSettings_defaultsAndSafeThresholds() {
        val defaults = ThermalPrinterSettings()
        assertFalse(defaults.hasSavedPrinter)
        assertEquals(58, defaults.paperWidthMm)
        assertEquals(0, defaults.effectiveTrailingFeedDots())
        assertEquals(182, defaults.monochromeLuminanceThreshold())

        val withTear = defaults.copy(minimalTearFeed = true)
        assertEquals(20, withTear.effectiveTrailingFeedDots())

        val withExplicitFeed = defaults.copy(feedDotsAfterPrint = 40, minimalTearFeed = true)
        assertEquals(40, withExplicitFeed.effectiveTrailingFeedDots())

        val dark = defaults.copy(printDensity = 5)
        val light = defaults.copy(printDensity = 1)
        assertTrue(dark.monochromeLuminanceThreshold() > light.monochromeLuminanceThreshold())

        val slow = defaults.copy(printSpeed = 1)
        val fast = defaults.copy(printSpeed = 3)
        assertTrue(slow.chunkPacingMs() > fast.chunkPacingMs())
    }
}
