package com.example.engine

import com.example.model.VecPoint
import com.example.model.VirtualPenSettings
import kotlin.math.hypot

/**
 * Processed touch sample emitted by [TouchInputProcessor].
 */
data class ProcessedTouchSample(
    val fingerX: Float,
    val fingerY: Float,
    val tipX: Float,
    val tipY: Float,
    val timestampMs: Long,
    val velocityPxPerMs: Float,
    val distanceFromLastPx: Float
)

/**
 * Captures raw finger coordinates, applies the mediator finger-to-tip offset strictly within
 * writing-pad bounds, measures movement velocity, and filters sub-threshold micro-jitter
 * while always preserving exact touchdown/liftoff points and Arabic dots.
 */
class TouchInputProcessor {

    private var lastRawX: Float = 0f
    private var lastRawY: Float = 0f
    private var lastTipX: Float = 0f
    private var lastTipY: Float = 0f
    private var lastTimestampMs: Long = 0L
    private var hasLastSample: Boolean = false

    fun reset() {
        hasLastSample = false
        lastRawX = 0f
        lastRawY = 0f
        lastTipX = 0f
        lastTipY = 0f
        lastTimestampMs = 0L
    }

    /**
     * Converts raw finger position into a clamped mediator tip position.
     * Offset is subtracted on Y so positive [VirtualPenSettings.offsetYdp] lifts the
     * pen tip ABOVE the user's finger for unobstructed Arabic writing visibility.
     */
    fun applyMediatorOffset(
        rawX: Float,
        rawY: Float,
        offsetXPx: Float,
        offsetYPx: Float,
        padWidthPx: Float,
        padHeightPx: Float
    ): VecPoint {
        val maxW = padWidthPx.coerceAtLeast(1f)
        val maxH = padHeightPx.coerceAtLeast(1f)
        val safeRawX = rawX.coerceIn(0f, maxW)
        val safeRawY = rawY.coerceIn(0f, maxH)

        // Taper vertical lift near the bottom edge so users can comfortably write
        // descenders and numbers all the way down to the bottom of a compact pad.
        val bottomStart = maxH * 0.84f
        val effectiveOffsetY = if (safeRawY > bottomStart && offsetYPx > 0f) {
            val remaining = (maxH - safeRawY) / (maxH - bottomStart).coerceAtLeast(1f)
            offsetYPx * remaining.coerceIn(0f, 1f)
        } else {
            offsetYPx
        }

        return VecPoint(
            x = (safeRawX + offsetXPx).coerceIn(0f, maxW),
            y = (safeRawY - effectiveOffsetY).coerceIn(0f, maxH)
        )
    }

    fun onDown(
        rawX: Float,
        rawY: Float,
        timestampMs: Long,
        offsetXPx: Float,
        offsetYPx: Float,
        padWidthPx: Float,
        padHeightPx: Float
    ): ProcessedTouchSample? {
        if (!rawX.isFinite() || !rawY.isFinite()) return null
        val maxW = padWidthPx.coerceAtLeast(1f)
        val maxH = padHeightPx.coerceAtLeast(1f)
        val safeFingerX = rawX.coerceIn(0f, maxW)
        val safeFingerY = rawY.coerceIn(0f, maxH)
        val tip = applyMediatorOffset(safeFingerX, safeFingerY, offsetXPx, offsetYPx, maxW, maxH)

        lastRawX = safeFingerX
        lastRawY = safeFingerY
        lastTipX = tip.x
        lastTipY = tip.y
        lastTimestampMs = timestampMs
        hasLastSample = true

        return ProcessedTouchSample(
            fingerX = safeFingerX,
            fingerY = safeFingerY,
            tipX = tip.x,
            tipY = tip.y,
            timestampMs = timestampMs,
            velocityPxPerMs = 0f,
            distanceFromLastPx = 0f
        )
    }

    /**
     * Returns a [ProcessedTouchSample] if movement exceeds the sensitivity-adjusted deadzone,
     * or null when the finger merely trembled in place.
     */
    fun onMove(
        rawX: Float,
        rawY: Float,
        timestampMs: Long,
        offsetXPx: Float,
        offsetYPx: Float,
        padWidthPx: Float,
        padHeightPx: Float,
        settings: VirtualPenSettings,
        density: Float
    ): ProcessedTouchSample? {
        if (!rawX.isFinite() || !rawY.isFinite()) return null
        if (!hasLastSample) {
            return onDown(rawX, rawY, timestampMs, offsetXPx, offsetYPx, padWidthPx, padHeightPx)
        }

        val maxW = padWidthPx.coerceAtLeast(1f)
        val maxH = padHeightPx.coerceAtLeast(1f)
        val safeFingerX = rawX.coerceIn(0f, maxW)
        val safeFingerY = rawY.coerceIn(0f, maxH)
        val tip = applyMediatorOffset(safeFingerX, safeFingerY, offsetXPx, offsetYPx, maxW, maxH)

        val dist = hypot((tip.x - lastTipX).toDouble(), (tip.y - lastTipY).toDouble()).toFloat()
        val safeDensity = density.coerceAtLeast(1f)

        // Higher touchSensitivity = smaller deadzone (easier tiny Arabic dots/teeth/hamzas)
        val sensitivityFactor = (1.35f - settings.touchSensitivity.coerceIn(0.2f, 1.0f) * 0.95f)
        val minStepPx = if (settings.enabled) {
            (0.65f * safeDensity * settings.stabilizationLevel.jitterDeadzoneMultiplier * sensitivityFactor)
                .coerceIn(0.6f, 4.5f * safeDensity)
        } else {
            (0.5f * safeDensity).coerceAtLeast(0.5f)
        }

        if (dist < minStepPx) return null

        val dtMs = (timestampMs - lastTimestampMs).coerceAtLeast(1L).toFloat()
        val velocity = (dist / dtMs).coerceIn(0f, 12f)

        lastRawX = safeFingerX
        lastRawY = safeFingerY
        lastTipX = tip.x
        lastTipY = tip.y
        lastTimestampMs = timestampMs

        return ProcessedTouchSample(
            fingerX = safeFingerX,
            fingerY = safeFingerY,
            tipX = tip.x,
            tipY = tip.y,
            timestampMs = timestampMs,
            velocityPxPerMs = velocity,
            distanceFromLastPx = dist
        )
    }

    fun onUp(
        rawX: Float?,
        rawY: Float?,
        timestampMs: Long,
        offsetXPx: Float,
        offsetYPx: Float,
        padWidthPx: Float,
        padHeightPx: Float
    ): ProcessedTouchSample? {
        if (!hasLastSample) return null
        val maxW = padWidthPx.coerceAtLeast(1f)
        val maxH = padHeightPx.coerceAtLeast(1f)
        val fingerX = if (rawX != null && rawX.isFinite()) rawX.coerceIn(0f, maxW) else lastRawX
        val fingerY = if (rawY != null && rawY.isFinite()) rawY.coerceIn(0f, maxH) else lastRawY
        val tip = applyMediatorOffset(fingerX, fingerY, offsetXPx, offsetYPx, maxW, maxH)
        val dist = hypot((tip.x - lastTipX).toDouble(), (tip.y - lastTipY).toDouble()).toFloat()
        val dtMs = (timestampMs - lastTimestampMs).coerceAtLeast(1L).toFloat()
        val velocity = (dist / dtMs).coerceIn(0f, 12f)

        reset()
        return ProcessedTouchSample(
            fingerX = fingerX,
            fingerY = fingerY,
            tipX = tip.x,
            tipY = tip.y,
            timestampMs = timestampMs,
            velocityPxPerMs = velocity,
            distanceFromLastPx = dist
        )
    }
}
