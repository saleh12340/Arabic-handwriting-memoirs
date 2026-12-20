package com.example.engine

import com.example.model.VecPoint
import com.example.model.VirtualPenSettings
import com.example.model.WritingDirection

/**
 * Lightweight immutable snapshot of the live virtual mediator pen rendered by VirtualPenOverlay.
 * Updated directly on touch events without triggering full-screen recompositions.
 */
data class VirtualPenVisualState(
    val isActive: Boolean = false,
    val fingerX: Float = 0f,
    val fingerY: Float = 0f,
    val tipX: Float = 0f,
    val tipY: Float = 0f,
    val velocityPxPerMs: Float = 0f,
    val tiltDegrees: Float = 38f
)

/**
 * Coordinates the full Smart Virtual Mediator Pen pipeline:
 * raw finger touch -> [TouchInputProcessor] -> [StrokeSmoothingEngine] -> ink point + live pen visual state.
 *
 * The virtual pen graphic is strictly a live UI mediator and is never stored inside [VectorStroke]
 * or exported to PDF/PNG/thermal print outputs.
 */
class VirtualPenController(
    private val inputProcessor: TouchInputProcessor = TouchInputProcessor(),
    private val smoothingEngine: StrokeSmoothingEngine = StrokeSmoothingEngine()
) {

    private val activeRawStabilizedPoints = ArrayList<VecPoint>(128)
    private var currentTiltDegrees: Float = 38f

    var visualState: VirtualPenVisualState = VirtualPenVisualState()
        private set

    private fun baseTiltForDirection(direction: WritingDirection): Float =
        // Slight angle away from written ink so the pen body never covers Arabic (RTL) or English (LTR) text
        if (direction == WritingDirection.RTL) -36f else 36f

    private fun resolveOffsetsPx(
        settings: VirtualPenSettings,
        direction: WritingDirection,
        density: Float
    ): Pair<Float, Float> {
        if (!settings.enabled) return 0f to 0f
        val d = density.coerceAtLeast(1f)
        // Subtle lateral default keeps the nib unobstructed for right-handed RTL writers when offsetX == 0
        val effectiveX = if (settings.offsetXdp == 0f && direction == WritingDirection.RTL) {
            0f
        } else {
            settings.offsetXdp * d
        }
        val effectiveY = settings.offsetYdp * d
        return effectiveX to effectiveY
    }

    fun onTouchDown(
        rawX: Float,
        rawY: Float,
        timestampMs: Long,
        padWidthPx: Float,
        padHeightPx: Float,
        settings: VirtualPenSettings,
        direction: WritingDirection,
        density: Float
    ): VecPoint? {
        activeRawStabilizedPoints.clear()
        smoothingEngine.reset()
        currentTiltDegrees = baseTiltForDirection(direction)

        val (offX, offY) = resolveOffsetsPx(settings, direction, density)
        val sample = inputProcessor.onDown(rawX, rawY, timestampMs, offX, offY, padWidthPx, padHeightPx)
            ?: return null

        val startPoint = smoothingEngine.startStroke(sample)
        activeRawStabilizedPoints.add(startPoint)

        visualState = VirtualPenVisualState(
            isActive = true,
            fingerX = sample.fingerX,
            fingerY = sample.fingerY,
            tipX = startPoint.x,
            tipY = startPoint.y,
            velocityPxPerMs = 0f,
            tiltDegrees = currentTiltDegrees
        )
        return startPoint
    }

    fun onTouchMove(
        rawX: Float,
        rawY: Float,
        timestampMs: Long,
        padWidthPx: Float,
        padHeightPx: Float,
        settings: VirtualPenSettings,
        direction: WritingDirection,
        density: Float
    ): VecPoint? {
        val (offX, offY) = resolveOffsetsPx(settings, direction, density)
        val sample = inputProcessor.onMove(
            rawX = rawX,
            rawY = rawY,
            timestampMs = timestampMs,
            offsetXPx = offX,
            offsetYPx = offY,
            padWidthPx = padWidthPx,
            padHeightPx = padHeightPx,
            settings = settings,
            density = density
        ) ?: return null

        val smoothedPoint = smoothingEngine.addSample(sample, settings)
        activeRawStabilizedPoints.add(smoothedPoint)

        val predictedTip = smoothingEngine.predictVisualTip(settings, padWidthPx, padHeightPx)
        val baseTilt = baseTiltForDirection(direction)
        val speedLean = (sample.velocityPxPerMs * 3.5f).coerceIn(0f, 8f)
        val targetTilt = if (direction == WritingDirection.RTL) {
            baseTilt - speedLean
        } else {
            baseTilt + speedLean
        }
        currentTiltDegrees = currentTiltDegrees * 0.78f + targetTilt * 0.22f

        visualState = VirtualPenVisualState(
            isActive = true,
            fingerX = sample.fingerX,
            fingerY = sample.fingerY,
            tipX = predictedTip.x,
            tipY = predictedTip.y,
            velocityPxPerMs = sample.velocityPxPerMs,
            tiltDegrees = currentTiltDegrees
        )
        return smoothedPoint
    }

    fun onTouchUp(
        rawX: Float?,
        rawY: Float?,
        timestampMs: Long,
        padWidthPx: Float,
        padHeightPx: Float,
        settings: VirtualPenSettings,
        direction: WritingDirection,
        density: Float
    ): List<VecPoint> {
        val (offX, offY) = resolveOffsetsPx(settings, direction, density)
        val endSample = inputProcessor.onUp(rawX, rawY, timestampMs, offX, offY, padWidthPx, padHeightPx)
        val finalized = smoothingEngine.finalizeStroke(activeRawStabilizedPoints, endSample, settings)
        activeRawStabilizedPoints.clear()
        visualState = visualState.copy(isActive = false, velocityPxPerMs = 0f)
        return finalized
    }

    fun cancel() {
        inputProcessor.reset()
        smoothingEngine.reset()
        activeRawStabilizedPoints.clear()
        visualState = visualState.copy(isActive = false, velocityPxPerMs = 0f)
    }

    fun currentStrokePreview(): List<VecPoint> = activeRawStabilizedPoints.toList()
}
