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
    private var currentTiltDegrees: Float = -36f
    private var lastSmoothedX: Float = 0f
    private var lastSmoothedY: Float = 0f

    var visualState: VirtualPenVisualState = VirtualPenVisualState()
        private set

    private fun baseTiltForDirection(direction: WritingDirection): Float =
        // Angle the pen body naturally away from written ink so Arabic (RTL) or English (LTR) letters & dots stay unobstructed
        if (direction == WritingDirection.RTL) -36f else 36f

    private fun resolveOffsetsPx(
        settings: VirtualPenSettings,
        direction: WritingDirection,
        density: Float
    ): Pair<Float, Float> {
        if (!settings.enabled) return 0f to 0f
        val d = density.coerceAtLeast(1f)
        val effectiveX = if (settings.offsetXdp == 0f && direction == WritingDirection.RTL) {
            0f
        } else {
            settings.offsetXdp * d
        }
        val effectiveY = settings.offsetYdp * d
        return effectiveX to effectiveY
    }

    private fun computeEdgeAwareTilt(
        rawTilt: Float,
        tipX: Float,
        tipY: Float,
        padWidthPx: Float,
        padHeightPx: Float
    ): Float {
        if (padWidthPx <= 0f) return rawTilt
        val normalizedX = (tipX / padWidthPx).coerceIn(0f, 1f)
        val sideAdjusted = when {
            normalizedX < 0.16f && rawTilt < 0f -> {
                val blend = ((0.16f - normalizedX) / 0.16f).coerceIn(0f, 1f)
                rawTilt * (1f - blend) + 30f * blend
            }
            normalizedX > 0.84f && rawTilt > 0f -> {
                val blend = ((normalizedX - 0.84f) / 0.16f).coerceIn(0f, 1f)
                rawTilt * (1f - blend) + (-30f) * blend
            }
            else -> rawTilt
        }
        // When writing very near the top edge of a compact pad, rotate the pen slightly downward-sideways
        // so the barrel remains clearly visible instead of clipping completely above the top border.
        val topAdjusted = if (padHeightPx > 0f && tipY < padHeightPx * 0.28f) {
            val topBlend = ((padHeightPx * 0.28f - tipY) / (padHeightPx * 0.28f)).coerceIn(0f, 1f)
            val downwardSide = if (sideAdjusted <= 0f) -112f else 112f
            sideAdjusted * (1f - topBlend) + downwardSide * topBlend
        } else {
            sideAdjusted
        }
        return topAdjusted.coerceIn(-128f, 128f)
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

        val (offX, offY) = resolveOffsetsPx(settings, direction, density)
        val sample = inputProcessor.onDown(rawX, rawY, timestampMs, offX, offY, padWidthPx, padHeightPx)
            ?: return null

        val startPoint = smoothingEngine.startStroke(sample)
        activeRawStabilizedPoints.add(startPoint)
        lastSmoothedX = startPoint.x
        lastSmoothedY = startPoint.y
        currentTiltDegrees = computeEdgeAwareTilt(
            rawTilt = baseTiltForDirection(direction),
            tipX = startPoint.x,
            tipY = startPoint.y,
            padWidthPx = padWidthPx,
            padHeightPx = padHeightPx
        )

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
        val clampedTipX = smoothedPoint.x.coerceIn(0f, padWidthPx.coerceAtLeast(1f))
        val clampedTipY = smoothedPoint.y.coerceIn(0f, padHeightPx.coerceAtLeast(1f))
        val dx = clampedTipX - lastSmoothedX
        val dy = clampedTipY - lastSmoothedY
        lastSmoothedX = clampedTipX
        lastSmoothedY = clampedTipY

        val anchoredPoint = VecPoint(clampedTipX, clampedTipY)
        activeRawStabilizedPoints.add(anchoredPoint)

        // Direction- & speed-aware tilt leaning gently away from the active stroke path
        val baseTilt = baseTiltForDirection(direction)
        val safeVelocity = if (sample.velocityPxPerMs.isFinite()) sample.velocityPxPerMs else 0f
        val speedLean = (safeVelocity * 3.0f).coerceIn(0f, 7f)
        val directionalHint = (dx * 0.18f).coerceIn(-6f, 6f)
        val verticalHint = (dy * 0.08f).coerceIn(-3f, 3f)
        val targetTilt = computeEdgeAwareTilt(
            rawTilt = if (direction == WritingDirection.RTL) {
                baseTilt - speedLean + directionalHint - verticalHint
            } else {
                baseTilt + speedLean + directionalHint + verticalHint
            },
            tipX = clampedTipX,
            tipY = clampedTipY,
            padWidthPx = padWidthPx,
            padHeightPx = padHeightPx
        )
        currentTiltDegrees = if (currentTiltDegrees.isFinite()) {
            (currentTiltDegrees * 0.80f + targetTilt * 0.20f).coerceIn(-128f, 128f)
        } else {
            targetTilt
        }

        // Exact nib-to-ink lock: tipX/tipY ALWAYS match the exact stabilized ink point (zero drift)
        visualState = VirtualPenVisualState(
            isActive = true,
            fingerX = sample.fingerX,
            fingerY = sample.fingerY,
            tipX = clampedTipX,
            tipY = clampedTipY,
            velocityPxPerMs = safeVelocity,
            tiltDegrees = currentTiltDegrees
        )
        return anchoredPoint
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
        val endPt = finalized.lastOrNull()
        visualState = visualState.copy(
            isActive = false,
            tipX = endPt?.x ?: visualState.tipX,
            tipY = endPt?.y ?: visualState.tipY,
            velocityPxPerMs = 0f
        )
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
