package com.example

import com.example.data.VectorSerializer
import com.example.engine.EscPosConnection
import com.example.engine.EscPosTransport
import com.example.engine.LineHitTester
import com.example.engine.NotebookLayoutEngine
import com.example.engine.ThermalPrintEngine
import com.example.engine.ThermalPrintJobRunner
import com.example.engine.ThermalPrintResult
import com.example.model.LiftedToken
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.WordTokenType
import com.example.model.WritingDirection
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

    @Test
    fun `computeClampedMenuOffset never throws on narrow high-density sheets`() {
        // Exact failing phone geometry: 265dp sheet @ 3x (795px), 316dp menu (948px), 6dp margin (18px)
        val (x, y) = LineHitTester.computeClampedMenuOffset(
            targetCenterX = 400f,
            targetTop = 120f,
            targetBottom = 220f,
            sheetWidthPx = 795,
            sheetHeightPx = 1200,
            menuWidthPx = 948,
            menuHeightPx = 144,
            marginPx = 18,
            gapPx = 24,
            scrollY = 0
        )
        assertEquals(18, x)
        assertTrue("Y offset must stay within sheet bounds", y in 18..1038)

        // Non-finite coordinates must safely return (0, 0)
        val nanResult = LineHitTester.computeClampedMenuOffset(
            targetCenterX = Float.NaN,
            targetTop = Float.POSITIVE_INFINITY,
            targetBottom = Float.NEGATIVE_INFINITY,
            sheetWidthPx = 500,
            sheetHeightPx = 800,
            menuWidthPx = 300,
            menuHeightPx = 120,
            marginPx = 18,
            gapPx = 12,
            scrollY = 0
        )
        assertEquals(0 to 0, nanResult)
    }

    @Test
    fun `layoutTokens never throws when canvasWidthPx is zero before first measure`() {
        val layout = NotebookLayoutEngine.layoutTokens(
            tokens = emptyList(),
            direction = WritingDirection.RTL,
            canvasWidthPx = 0f,
            lineHeightPx = 120f,
            topPaddingPx = 36f,
            horizontalPaddingPx = 72f,
            wordSpacingPx = 24f,
            liftedWordScale = 0.68f,
            padReferenceHeightPx = 300f
        )
        assertTrue(layout.totalLines >= 1)
        assertTrue(layout.cursorAnchor.x.isFinite())
    }
}
