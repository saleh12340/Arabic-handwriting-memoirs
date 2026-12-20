package com.example

import com.example.engine.StrokeSmoothingEngine
import com.example.engine.VirtualPenController
import com.example.model.StabilizationLevel
import com.example.model.VecPoint
import com.example.model.VirtualPenSettings
import com.example.model.WritingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class VirtualPenEngineTest {

    private fun runJitteryHorizontalStroke(level: StabilizationLevel): List<VecPoint> {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(
            enabled = true,
            showPenVisual = true,
            offsetXdp = 0f,
            offsetYdp = 20f,
            stabilizationLevel = level,
            responsiveness = 0.65f,
            touchSensitivity = 0.70f
        )
        val density = 2f
        val padW = 800f
        val padH = 400f
        var t = 0L

        controller.onTouchDown(100f, 220f, t, padW, padH, settings, WritingDirection.RTL, density)
        for (i in 1..24) {
            t += 16L
            val jitterY = if (i % 2 == 0) 6f else -6f
            controller.onTouchMove(100f + i * 18f, 220f + jitterY, t, padW, padH, settings, WritingDirection.RTL, density)
        }
        return controller.onTouchUp(532f, 220f, t + 16L, padW, padH, settings, WritingDirection.RTL, density)
    }

    @Test
    fun `offset lifts tip above finger and clamps strictly inside pad edges`() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(enabled = true, offsetXdp = 10f, offsetYdp = 30f)
        val density = 2f
        val start = controller.onTouchDown(200f, 180f, 0L, 600f, 300f, settings, WritingDirection.RTL, density)
        assertNotNull(start)
        // tipX = 200 + 20 = 220, tipY = 180 - 60 = 120
        assertEquals(220f, start!!.x, 0.01f)
        assertEquals(120f, start.y, 0.01f)
        assertTrue(controller.visualState.isActive)

        // Near top-right edge must clamp safely within [0, 600] x [0, 300]
        val edge = controller.onTouchDown(595f, 10f, 10L, 600f, 300f, settings, WritingDirection.RTL, density)
        assertNotNull(edge)
        assertEquals(600f, edge!!.x, 0.01f)
        assertEquals(0f, edge.y, 0.01f)
    }

    @Test
    fun `precise stabilization reduces hand tremor more than natural while anchoring endpoints`() {
        val naturalPts = runJitteryHorizontalStroke(StabilizationLevel.NATURAL)
        val precisePts = runJitteryHorizontalStroke(StabilizationLevel.PRECISE)

        assertTrue(naturalPts.size >= 10)
        assertTrue(precisePts.size >= 10)

        // Endpoints must remain anchored at lifted baseline (220 - 20*2 = 180)
        assertEquals(180f, naturalPts.first().y, 0.01f)
        assertEquals(180f, naturalPts.last().y, 0.01f)
        assertEquals(180f, precisePts.first().y, 0.01f)
        assertEquals(180f, precisePts.last().y, 0.01f)

        val naturalVariance = naturalPts.drop(1).dropLast(1).map { abs(it.y - 180f) }.average()
        val preciseVariance = precisePts.drop(1).dropLast(1).map { abs(it.y - 180f) }.average()

        assertTrue(
            "Expected PRECISE ($preciseVariance) to dampen jitter more than NATURAL ($naturalVariance)",
            preciseVariance < naturalVariance
        )
    }

    @Test
    fun `single tap Arabic dot is preserved without crashing`() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(enabled = true, offsetYdp = 16f)
        val start = controller.onTouchDown(300f, 150f, 0L, 600f, 300f, settings, WritingDirection.RTL, 2f)
        assertNotNull(start)
        val finalized = controller.onTouchUp(300f, 150f, 25L, 600f, 300f, settings, WritingDirection.RTL, 2f)
        assertEquals(1, finalized.size)
        assertEquals(300f, finalized.first().x, 0.01f)
        assertEquals(118f, finalized.first().y, 0.01f)
        assertFalse(controller.visualState.isActive)
    }

    @Test
    fun `sharp corner direction reversal stays crisp and preserves apex`() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(
            enabled = true,
            offsetYdp = 0f,
            stabilizationLevel = StabilizationLevel.PRECISE,
            responsiveness = 0.75f
        )
        var t = 0L
        controller.onTouchDown(100f, 100f, t, 600f, 400f, settings, WritingDirection.RTL, 1f)
        // Straight right then sharp 90-degree drop down (like digit 7 or Arabic د)
        for (x in 110..200 step 10) {
            t += 12L
            controller.onTouchMove(x.toFloat(), 100f, t, 600f, 400f, settings, WritingDirection.RTL, 1f)
        }
        for (y in 110..200 step 10) {
            t += 12L
            controller.onTouchMove(200f, y.toFloat(), t, 600f, 400f, settings, WritingDirection.RTL, 1f)
        }
        val finalized = controller.onTouchUp(200f, 200f, t + 12L, 600f, 400f, settings, WritingDirection.RTL, 1f)

        val cornerCandidates = finalized.filter { it.x > 180f && it.y < 125f }
        assertTrue("Expected sharp corner points near (200, 100)", cornerCandidates.isNotEmpty())
        assertEquals(200f, finalized.last().x, 0.01f)
        assertEquals(200f, finalized.last().y, 0.01f)
    }

    @Test
    fun `disabling smart pen passes raw finger coordinates without offset`() {
        val controller = VirtualPenController()
        val disabled = VirtualPenSettings(enabled = false, offsetXdp = 18f, offsetYdp = 40f)
        val start = controller.onTouchDown(120f, 200f, 0L, 600f, 400f, disabled, WritingDirection.RTL, 2f)
        assertNotNull(start)
        assertEquals(120f, start!!.x, 0.01f)
        assertEquals(200f, start.y, 0.01f)
    }

    @Test
    fun `catmullRomControlPoints produces finite bezier handles`() {
        val (cp1, cp2) = StrokeSmoothingEngine.catmullRomControlPoints(
            VecPoint(0f, 0f),
            VecPoint(10f, 12f),
            VecPoint(25f, 8f),
            VecPoint(40f, 20f)
        )
        assertTrue(cp1.x.isFinite() && cp1.y.isFinite())
        assertTrue(cp2.x.isFinite() && cp2.y.isFinite())
    }

    @Test
    fun `settings clamping keeps all pen parameters in safe ranges`() {
        val clamped = VirtualPenSettings(
            penSizeScale = 9.9f,
            offsetXdp = -120f,
            offsetYdp = 200f,
            responsiveness = 0.01f,
            touchSensitivity = 5.0f
        ).clamped()

        assertEquals(1.45f, clamped.penSizeScale, 0.001f)
        assertEquals(-32f, clamped.offsetXdp, 0.001f)
        assertEquals(56f, clamped.offsetYdp, 0.001f)
        assertEquals(0.30f, clamped.responsiveness, 0.001f)
        assertEquals(1.00f, clamped.touchSensitivity, 0.001f)
    }

    @Test
    fun `nib visual tip locks accurately to emerging ink point during fast and slow strokes`() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(
            enabled = true,
            showPenVisual = true,
            offsetXdp = 0f,
            offsetYdp = 24f,
            stabilizationLevel = StabilizationLevel.BALANCED,
            responsiveness = 0.85f
        )
        val density = 2f
        val padW = 900f
        val padH = 420f
        var t = 0L

        val start = controller.onTouchDown(800f, 240f, t, padW, padH, settings, WritingDirection.RTL, density)
        assertNotNull(start)
        assertEquals(start!!.x, controller.visualState.tipX, 0.001f)
        assertEquals(start.y, controller.visualState.tipY, 0.001f)

        // Rapid RTL sweep — visual tip must stay locked to actual ink point with zero lead drift
        for (i in 1..20) {
            t += 12L
            val pt = controller.onTouchMove(
                rawX = 800f - i * 32f,
                rawY = 240f + if (i % 3 == 0) 14f else -8f,
                timestampMs = t,
                padWidthPx = padW,
                padHeightPx = padH,
                settings = settings,
                direction = WritingDirection.RTL,
                density = density
            )
            assertNotNull(pt)
            assertEquals("tipX drifted from ink point on step $i", pt!!.x, controller.visualState.tipX, 0.001f)
            assertEquals("tipY drifted from ink point on step $i", pt.y, controller.visualState.tipY, 0.001f)
            assertTrue("tilt must remain finite", controller.visualState.tiltDegrees.isFinite())
            assertTrue("tilt must stay in safe bounds", controller.visualState.tiltDegrees in -128f..128f)
        }

        val finalized = controller.onTouchUp(160f, 240f, t + 12L, padW, padH, settings, WritingDirection.RTL, density)
        assertFalse(controller.visualState.isActive)
        assertEquals(0f, controller.visualState.velocityPxPerMs, 0.001f)
        assertEquals(finalized.last().x, controller.visualState.tipX, 0.001f)
        assertEquals(finalized.last().y, controller.visualState.tipY, 0.001f)
    }

    @Test
    fun `bottom edge touch reaches full bottom line of compact writing pad`() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(enabled = true, offsetYdp = 24f)
        val padH = 220f
        val bottom = controller.onTouchDown(300f, padH, 0L, 600f, padH, settings, WritingDirection.RTL, 2f)
        assertNotNull(bottom)
        assertEquals(padH, bottom!!.y, 0.01f)
    }

    @Test
    fun `edge aware tilt keeps pen barrel inside pad bounds near left and right edges`() {
        val controller = VirtualPenController()
        val settings = VirtualPenSettings(enabled = true, offsetYdp = 16f)

        // RTL near far-left edge should tilt positively toward pad interior
        controller.onTouchDown(8f, 200f, 0L, 600f, 300f, settings, WritingDirection.RTL, 2f)
        assertTrue(
            "Expected RTL pen near left edge to steer inward (>0), got ${controller.visualState.tiltDegrees}",
            controller.visualState.tiltDegrees > 0f
        )

        // LTR near far-right edge should tilt negatively toward pad interior
        controller.onTouchDown(592f, 200f, 20L, 600f, 300f, settings, WritingDirection.LTR, 2f)
        assertTrue(
            "Expected LTR pen near right edge to steer inward (<0), got ${controller.visualState.tiltDegrees}",
            controller.visualState.tiltDegrees < 0f
        )
    }
}
