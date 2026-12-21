package com.example

import com.example.data.VectorSerializer
import com.example.engine.StrokeSmoothingEngine
import com.example.engine.TouchInputProcessor
import com.example.engine.VirtualPenController
import com.example.engine.WordLifterEngine
import com.example.model.InkColor
import com.example.model.StabilizationLevel
import com.example.model.StrokeThickness
import com.example.model.VecPoint
import com.example.model.VectorStroke
import com.example.model.VirtualPenSettings
import com.example.model.WritingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class WritingPadPerformanceAndIntegrityTest {

    private val padW = 900f
    private val padH = 260f
    private val density = 2.75f

    @Test
    fun catmullRomWriteMatchesAllocationVersionExactly() {
        val p0 = VecPoint(10f, 80f)
        val p1 = VecPoint(40f, 120f)
        val p2 = VecPoint(95f, 90f)
        val p3 = VecPoint(140f, 145f)
        val out = FloatArray(4)

        for (tension in listOf(0.2f, 0.5f, 0.8f)) {
            val (cp1, cp2) = StrokeSmoothingEngine.catmullRomControlPoints(p0, p1, p2, p3, tension)
            StrokeSmoothingEngine.catmullRomWrite(p0, p1, p2, p3, out, tension)
            assertEquals(cp1.x, out[0], 0.0001f)
            assertEquals(cp1.y, out[1], 0.0001f)
            assertEquals(cp2.x, out[2], 0.0001f)
            assertEquals(cp2.y, out[3], 0.0001f)
        }
    }

    @Test
    fun pressureWidthMultiplierHandlesFingerAndStylusSafely() {
        // Finger-only or invalid sensors MUST preserve exact chosen pen thickness (1.0f)
        assertEquals(1f, StrokeSmoothingEngine.pressureWidthMultiplier(0f), 0.0001f)
        assertEquals(1f, StrokeSmoothingEngine.pressureWidthMultiplier(0.01f), 0.0001f)
        assertEquals(1f, StrokeSmoothingEngine.pressureWidthMultiplier(1f), 0.0001f)
        assertEquals(1f, StrokeSmoothingEngine.pressureWidthMultiplier(-0.5f), 0.0001f)
        assertEquals(1f, StrokeSmoothingEngine.pressureWidthMultiplier(Float.NaN), 0.0001f)
        assertEquals(1f, StrokeSmoothingEngine.pressureWidthMultiplier(Float.POSITIVE_INFINITY), 0.0001f)

        // Active stylus pressure modulates smoothly inside safe bounds
        val light = StrokeSmoothingEngine.pressureWidthMultiplier(0.1f)
        val mid = StrokeSmoothingEngine.pressureWidthMultiplier(0.5f)
        val heavy = StrokeSmoothingEngine.pressureWidthMultiplier(0.95f)
        assertTrue(light in 0.72f..1.28f)
        assertTrue(mid in 0.72f..1.28f)
        assertTrue(heavy in 0.72f..1.28f)
        assertTrue(light < mid && mid < heavy)
    }

    @Test
    fun singlePointArabicDotIsPreservedExactly() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(
            enabled = true,
            offsetXdp = 0f,
            offsetYdp = 0f,
            stabilizationLevel = StabilizationLevel.PRECISE
        )

        val downPt = controller.onTouchDown(
            rawX = 420f,
            rawY = 115f,
            timestampMs = 1000L,
            padWidthPx = padW,
            padHeightPx = padH,
            settings = settings,
            direction = WritingDirection.RTL,
            density = density
        )
        assertNotNull(downPt)
        val finalized = controller.onTouchUp(
            rawX = 420f,
            rawY = 115f,
            timestampMs = 1045L,
            padWidthPx = padW,
            padHeightPx = padH,
            settings = settings,
            direction = WritingDirection.RTL,
            density = density
        )
        assertFalse(controller.visualState.isActive)
        assertEquals(1, finalized.size)
        assertEquals(420f, finalized[0].x, 0.01f)
        assertEquals(115f, finalized[0].y, 0.01f)
    }

    @Test
    fun fastAndSlowStrokesPreserveEndpointsAcrossAllLevels() {
        for (level in StabilizationLevel.entries) {
            val controller = VirtualPenController()
            val settings = VirtualPenSettings(
                enabled = true,
                offsetXdp = 0f,
                offsetYdp = 0f,
                stabilizationLevel = level
            )

            // Slow careful Arabic curve (right-to-left)
            val startX = 680f
            val startY = 140f
            val endX = 320f
            val endY = 165f
            controller.onTouchDown(startX, startY, 1000L, padW, padH, settings, WritingDirection.RTL, density)
            var t = 1016L
            for (i in 1..25) {
                val f = i / 25f
                val x = startX + (endX - startX) * f
                val y = startY + (endY - startY) * f + kotlin.math.sin(f * Math.PI).toFloat() * 18f
                controller.onTouchMove(x, y, t, padW, padH, settings, WritingDirection.RTL, density)
                t += 16L
            }
            val slowStroke = controller.onTouchUp(endX, endY, t + 16L, padW, padH, settings, WritingDirection.RTL, density)
            assertTrue("Expected non-trivial slow stroke for $level", slowStroke.size >= 4)
            assertEquals(startX, slowStroke.first().x, 0.01f)
            assertEquals(startY, slowStroke.first().y, 0.01f)
            assertEquals(endX, slowStroke.last().x, 0.01f)
            assertEquals(endY, slowStroke.last().y, 0.01f)

            // Fast sweeping stroke with rapid timestamp deltas (2ms)
            controller.onTouchDown(720f, 90f, 2000L, padW, padH, settings, WritingDirection.RTL, density)
            t = 2002L
            for (i in 1..15) {
                val f = i / 15f
                controller.onTouchMove(720f - f * 480f, 90f + f * 70f, t, padW, padH, settings, WritingDirection.RTL, density)
                t += 2L
            }
            val fastStroke = controller.onTouchUp(240f, 160f, t + 2L, padW, padH, settings, WritingDirection.RTL, density)
            assertTrue("Expected non-trivial fast stroke for $level", fastStroke.size >= 3)
            assertEquals(720f, fastStroke.first().x, 0.01f)
            assertEquals(90f, fastStroke.first().y, 0.01f)
            assertEquals(240f, fastStroke.last().x, 0.01f)
            assertEquals(160f, fastStroke.last().y, 0.01f)
        }
    }

    @Test
    fun rapidDirectionFlipsKeepFiniteCoordinatesAndPreserveTeeth() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(
            enabled = true,
            offsetXdp = 0f,
            offsetYdp = 0f,
            stabilizationLevel = StabilizationLevel.BALANCED
        )
        // Simulate Arabic "س" teeth moving right-to-left with sharp reversals
        val waypoints = listOf(
            VecPoint(600f, 150f),
            VecPoint(595f, 100f),
            VecPoint(585f, 150f),
            VecPoint(560f, 150f),
            VecPoint(555f, 98f),
            VecPoint(545f, 150f),
            VecPoint(520f, 150f),
            VecPoint(515f, 102f),
            VecPoint(490f, 165f),
            VecPoint(420f, 155f)
        )
        controller.onTouchDown(waypoints[0].x, waypoints[0].y, 0L, padW, padH, settings, WritingDirection.RTL, density)
        for (i in 1 until waypoints.size) {
            val pt = waypoints[i]
            controller.onTouchMove(pt.x, pt.y, i * 10L, padW, padH, settings, WritingDirection.RTL, density)
        }
        val finalized = controller.onTouchUp(
            waypoints.last().x,
            waypoints.last().y,
            waypoints.size * 10L,
            padW,
            padH,
            settings,
            WritingDirection.RTL,
            density
        )
        assertTrue(finalized.size >= 8)
        assertTrue(finalized.all { it.x.isFinite() && it.y.isFinite() })
        val minY = finalized.minOf { it.y }
        val maxY = finalized.maxOf { it.y }
        assertTrue("Vertical tooth amplitude should remain distinct, got ${maxY - minY}", maxY - minY > 40f)
    }

    @Test
    fun edgeClampingAndNonFiniteCoordinatesNeverLeakOrCrash() {
        val processor = TouchInputProcessor()
        val controller = VirtualPenController(processor)
        val settings = VirtualPenSettings(enabled = true, offsetXdp = 0f, offsetYdp = 0f)

        val badDown = controller.onTouchDown(Float.NaN, 100f, 0L, padW, padH, settings, WritingDirection.RTL, density)
        assertEquals(null, badDown)

        val start = controller.onTouchDown(-50f, -30f, 10L, padW, padH, settings, WritingDirection.RTL, density)
        assertNotNull(start)
        assertTrue(start!!.x in 0f..padW && start.y in 0f..padH)

        val moveNaN = controller.onTouchMove(Float.POSITIVE_INFINITY, 100f, 20L, padW, padH, settings, WritingDirection.RTL, density)
        assertEquals(null, moveNaN)

        val edgeMove = controller.onTouchMove(padW + 120f, padH + 90f, 30L, padW, padH, settings, WritingDirection.RTL, density)
        assertNotNull(edgeMove)
        assertTrue(edgeMove!!.x in 0f..padW && edgeMove.y in 0f..padH)

        val finalized = controller.onTouchUp(padW + 200f, -80f, 40L, padW, padH, settings, WritingDirection.RTL, density)
        assertTrue(finalized.isNotEmpty())
        assertTrue(finalized.all { it.x in 0f..padW && it.y in 0f..padH })
    }

    @Test
    fun cancelAndNextStrokeNeverJoinAccidentalLine() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(enabled = true, offsetXdp = 0f, offsetYdp = 0f)

        controller.onTouchDown(100f, 100f, 0L, padW, padH, settings, WritingDirection.RTL, density)
        controller.onTouchMove(150f, 110f, 16L, padW, padH, settings, WritingDirection.RTL, density)
        controller.cancel()
        assertFalse(controller.visualState.isActive)

        val nextStart = controller.onTouchDown(700f, 180f, 100L, padW, padH, settings, WritingDirection.RTL, density)
        assertNotNull(nextStart)
        val nextFinalized = controller.onTouchUp(720f, 185f, 116L, padW, padH, settings, WritingDirection.RTL, density)
        assertEquals(700f, nextFinalized.first().x, 0.01f)
        assertEquals(180f, nextFinalized.first().y, 0.01f)
        assertTrue(nextFinalized.all { abs(it.x - 100f) > 500f })
    }

    @Test
    fun longSessionStressTestAndSerializerRoundTrip() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(
            enabled = true,
            offsetXdp = 0f,
            offsetYdp = 0f,
            stabilizationLevel = StabilizationLevel.BALANCED
        )
        val strokes = mutableListOf<VectorStroke>()
        var timestamp = 1_000L

        val startMs = System.currentTimeMillis()
        for (s in 0 until 50) {
            val baseX = 780f - (s % 10) * 65f
            val baseY = 60f + (s / 10) * 38f
            controller.onTouchDown(baseX, baseY, timestamp, padW, padH, settings, WritingDirection.RTL, density)
            timestamp += 8L
            for (p in 1..78) {
                val x = (baseX - p * 0.7f).coerceIn(4f, padW - 4f)
                val y = (baseY + kotlin.math.sin(p * 0.25) * 14.0).toFloat().coerceIn(4f, padH - 4f)
                controller.onTouchMove(x, y, timestamp, padW, padH, settings, WritingDirection.RTL, density)
                timestamp += 8L
            }
            val endX = (baseX - 55f).coerceIn(4f, padW - 4f)
            val endY = baseY.coerceIn(4f, padH - 4f)
            val finalized = controller.onTouchUp(endX, endY, timestamp, padW, padH, settings, WritingDirection.RTL, density)
            timestamp += 20L
            assertTrue("Stroke $s should not be dropped", finalized.isNotEmpty())
            assertTrue(finalized.all { it.x.isFinite() && it.y.isFinite() })
            strokes.add(
                VectorStroke(
                    points = finalized,
                    colorName = InkColor.BLACK.name,
                    thicknessName = StrokeThickness.MEDIUM.name
                )
            )
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        assertEquals(50, strokes.size)
        assertTrue("Processing 50 long strokes took too long: ${elapsedMs}ms", elapsedMs < 1500L)

        // Verify VectorSerializer backward-compatible JSON round-trip
        val json = VectorSerializer.serializeStrokes(strokes)
        val decoded = VectorSerializer.deserializeStrokes(json)
        assertEquals(strokes.size, decoded.size)
        assertEquals(strokes.first().colorName, decoded.first().colorName)
        assertEquals(strokes.first().thicknessName, decoded.first().thicknessName)
        assertEquals(strokes.first().points.first().x, decoded.first().points.first().x, 0.01f)
        assertEquals(strokes.last().points.last().y, decoded.last().points.last().y, 0.01f)

        // Verify lifting and restoring keeps baseline and stroke count intact
        val baselineY = padH * WordLifterEngine.PAD_BASELINE_RATIO
        val normalized = WordLifterEngine.normalizeWord(strokes, padBaselineY = baselineY, tokenScale = 0.72f)
        assertNotNull(normalized)
        assertEquals(50, normalized!!.token.strokes.size)

        val restored = WordLifterEngine.denormalizeWordIntoPad(normalized.token, padW, padH)
        assertEquals(50, restored.size)
        assertTrue(restored.all { it.points.all { pt -> pt.x.isFinite() && pt.y.isFinite() } })
    }
}
