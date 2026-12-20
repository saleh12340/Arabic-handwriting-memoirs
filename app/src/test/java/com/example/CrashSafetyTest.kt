package com.example

import com.example.data.VectorSerializer
import com.example.engine.EscPosConnection
import com.example.engine.EscPosTransport
import com.example.engine.ThermalPrintEngine
import com.example.engine.ThermalPrintJobRunner
import com.example.engine.ThermalPrintResult
import com.example.model.LiftedToken
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WordTokenType
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashSafetyTest {

    @Test
    fun `VectorSerializer sanitizes NaN and infinite values without throwing`() {
        val corruptedToken = LiftedToken(
            id = "tok_nan",
            type = WordTokenType.WORD,
            strokes = listOf(
                VectorStroke(
                    points = listOf(
                        VecPoint(Float.NaN, 12f),
                        VecPoint(10f, Float.POSITIVE_INFINITY),
                        VecPoint(20f, 30f),
                        VecPoint(40f, Float.NEGATIVE_INFINITY)
                    )
                )
            ),
            width = Float.NaN,
            height = Float.POSITIVE_INFINITY,
            baselineRatio = Float.NaN,
            scaleFactor = Float.NEGATIVE_INFINITY
        )

        val json = VectorSerializer.serialize(listOf(corruptedToken))
        assertTrue(json.isNotBlank())
        assertFalse("Serialized JSON must not contain NaN", json.contains("NaN"))
        assertFalse("Serialized JSON must not contain Infinity", json.contains("Infinity"))

        val restored = VectorSerializer.deserialize(json)
        assertEquals(1, restored.size)
        assertEquals(1, restored.first().strokes.size)
        assertEquals(1, restored.first().strokes.first().points.size)
        assertEquals(20f, restored.first().strokes.first().points.first().x, 0.001f)
        assertEquals(30f, restored.first().strokes.first().points.first().y, 0.001f)
    }

    @Test
    fun `ThermalPrintJobRunner releases mutex cleanly after coroutine cancellation`() = runTest {
        val fakeTransport = object : EscPosTransport {
            override fun openConnection(deviceAddress: String): EscPosConnection {
                return object : EscPosConnection {
                    override fun writeChunk(data: ByteArray, offset: Int, count: Int) = Unit
                    override fun flush() = Unit
                    override fun close() = Unit
                }
            }
        }

        val runner = ThermalPrintJobRunner(
            transport = fakeTransport,
            chunkSize = 8,
            defaultPacingMs = 50L,
            drainBeforeCloseMs = 50L,
            postCloseCooldownMs = 10L
        )

        val payload = ThermalPrintEngine.encodeMonochromeRasterToEscPos(
            width = 64,
            height = 48,
            isDarkPixel = { x, _ -> x % 4 == 0 }
        )

        val job = launch {
            runner.sendJob(
                deviceAddress = "00:11:22:33:44:55",
                payloadBuilder = { payload },
                pacingMs = 50L
            )
        }
        job.cancelAndJoin()

        assertFalse("Runner must not remain stuck busy after cancellation", runner.isBusy)

        val secondResult = runner.sendJob(
            deviceAddress = "00:11:22:33:44:55",
            payloadBuilder = { payload },
            pacingMs = 0L
        )
        assertTrue("Second print job must succeed after cancelled job", secondResult is ThermalPrintResult.Success)
    }
}
