package com.example.engine

import com.example.model.StabilizationLevel
import com.example.model.VecPoint
import com.example.model.VirtualPenSettings
import kotlin.math.hypot

/**
 * Velocity-aware adaptive stroke smoothing engine for finger handwriting.
 *
 * Key behaviors tuned for Arabic cursive & mixed financial digits:
 * - Exact start & end points are always preserved (no floating or shrunken tails).
 * - Sharp direction reversals (e.g., ك، د، ذ، ص، م teeth, 7, 4, 2) relax smoothing so
 *   corners stay crisp instead of rounding into mushy curves.
 * - Tiny 1–2 point strokes (Arabic dots & hamzas) pass through untouched.
 * - Bounded lookahead prediction moves ONLY the live virtual pen tip indicator to reduce
 *   perceived touch lag without distorting stored vector ink.
 */
class StrokeSmoothingEngine {

    private var hasState: Boolean = false
    private var prevRawX: Float = 0f
    private var prevRawY: Float = 0f
    private var smoothX: Float = 0f
    private var smoothY: Float = 0f
    private var prevSmoothX: Float = 0f
    private var prevSmoothY: Float = 0f
    private var smoothedVelocityX: Float = 0f
    private var smoothedVelocityY: Float = 0f
    private var hasDirectionVector: Boolean = false
    private var prevDirX: Float = 0f
    private var prevDirY: Float = 0f

    fun reset() {
        hasState = false
        hasDirectionVector = false
        prevRawX = 0f
        prevRawY = 0f
        smoothX = 0f
        smoothY = 0f
        prevSmoothX = 0f
        prevSmoothY = 0f
        smoothedVelocityX = 0f
        smoothedVelocityY = 0f
        prevDirX = 0f
        prevDirY = 0f
    }

    fun startStroke(sample: ProcessedTouchSample): VecPoint {
        hasState = true
        hasDirectionVector = false
        prevRawX = sample.tipX
        prevRawY = sample.tipY
        smoothX = sample.tipX
        smoothY = sample.tipY
        prevSmoothX = sample.tipX
        prevSmoothY = sample.tipY
        smoothedVelocityX = 0f
        smoothedVelocityY = 0f
        return VecPoint(sample.tipX, sample.tipY)
    }

    /**
     * Filters a moving sample using velocity-aware exponential blending plus sharp-corner
     * detection so Arabic teeth, loops, and digits remain authentic.
     */
    fun addSample(
        sample: ProcessedTouchSample,
        settings: VirtualPenSettings
    ): VecPoint {
        if (!hasState) return startStroke(sample)

        if (!settings.enabled) {
            prevSmoothX = smoothX
            prevSmoothY = smoothY
            smoothX = sample.tipX
            smoothY = sample.tipY
            prevRawX = sample.tipX
            prevRawY = sample.tipY
            return VecPoint(smoothX, smoothY)
        }

        val profile = settings.stabilizationLevel
        val dx = sample.tipX - prevRawX
        val dy = sample.tipY - prevRawY
        val segLen = hypot(dx.toDouble(), dy.toDouble()).toFloat()

        // Detect sharp corners (direction change) so smoothing relaxes right at the turn
        var isSharpCorner = false
        if (segLen > 0.5f) {
            val ndx = dx / segLen
            val ndy = dy / segLen
            if (hasDirectionVector) {
                val dot = prevDirX * ndx + prevDirY * ndy
                if (dot < profile.cornerBreakCos) {
                    isSharpCorner = true
                }
            }
            prevDirX = ndx
            prevDirY = ndy
            hasDirectionVector = true
        }

        // Velocity-aware alpha: slow careful strokes get steadier filtering; fast sweeps stay responsive
        val speedNorm = (sample.velocityPxPerMs / profile.velocityRefPxPerMs).coerceIn(0f, 1f)
        val baseAlpha = profile.minAlpha + (profile.maxAlpha - profile.minAlpha) * speedNorm
        val responseBias = (settings.responsiveness.coerceIn(0.3f, 1.0f) - 0.5f) * 0.28f
        val cornerBoost = if (isSharpCorner) 0.30f else 0f
        val alpha = (baseAlpha + responseBias + cornerBoost).coerceIn(0.18f, 0.96f)

        prevSmoothX = smoothX
        prevSmoothY = smoothY
        smoothX += (sample.tipX - smoothX) * alpha
        smoothY += (sample.tipY - smoothY) * alpha

        val stepVx = smoothX - prevSmoothX
        val stepVy = smoothY - prevSmoothY
        smoothedVelocityX = smoothedVelocityX * 0.65f + stepVx * 0.35f
        smoothedVelocityY = smoothedVelocityY * 0.65f + stepVy * 0.35f

        prevRawX = sample.tipX
        prevRawY = sample.tipY

        return VecPoint(smoothX, smoothY)
    }

    /**
     * Computes a bounded, conservative visual lookahead point strictly for the live virtual
     * pen tip overlay so fast finger strokes feel immediately connected to the nib.
     */
    fun predictVisualTip(
        settings: VirtualPenSettings,
        padWidthPx: Float,
        padHeightPx: Float
    ): VecPoint {
        if (!hasState) return VecPoint(0f, 0f)
        if (!settings.enabled) return VecPoint(smoothX, smoothY)

        val scale = settings.stabilizationLevel.predictionScale *
            settings.responsiveness.coerceIn(0.3f, 1.0f)
        val maxLeadPx = 11f
        val rawLeadX = smoothedVelocityX * scale * 2.1f
        val rawLeadY = smoothedVelocityY * scale * 2.1f
        val leadMag = hypot(rawLeadX.toDouble(), rawLeadY.toDouble()).toFloat()
        val factor = if (leadMag > maxLeadPx && leadMag > 0f) maxLeadPx / leadMag else 1f

        val maxW = padWidthPx.coerceAtLeast(1f)
        val maxH = padHeightPx.coerceAtLeast(1f)
        return VecPoint(
            x = (smoothX + rawLeadX * factor).coerceIn(0f, maxW),
            y = (smoothY + rawLeadY * factor).coerceIn(0f, maxH)
        )
    }

    /**
     * Finalizes the stroke, preserving the exact lift-off endpoint when meaningfully separated
     * from the last smoothed point, and lightly refining interior wobble for longer strokes.
     */
    fun finalizeStroke(
        points: List<VecPoint>,
        endSample: ProcessedTouchSample?,
        settings: VirtualPenSettings
    ): List<VecPoint> {
        if (points.isEmpty()) {
            reset()
            return emptyList()
        }
        val clean = ArrayList<VecPoint>(points.size + 1)
        for (i in points.indices) {
            val pt = points[i]
            if (!pt.x.isFinite() || !pt.y.isFinite()) continue
            val prev = clean.lastOrNull()
            if (prev == null || hypot((pt.x - prev.x).toDouble(), (pt.y - prev.y).toDouble()) > 0.25) {
                clean.add(pt)
            }
        }
        if (clean.isEmpty()) {
            val firstFinite = points.firstOrNull { it.x.isFinite() && it.y.isFinite() }
            if (firstFinite != null) clean.add(firstFinite)
        }
        if (endSample != null && endSample.tipX.isFinite() && endSample.tipY.isFinite()) {
            val last = clean.lastOrNull()
            if (last == null || hypot((endSample.tipX - last.x).toDouble(), (endSample.tipY - last.y).toDouble()) > 0.6) {
                clean.add(VecPoint(endSample.tipX, endSample.tipY))
            }
        }
        reset()
        if (!settings.enabled || clean.size < 4) return clean

        // Gentle single Laplacian refinement pass for BALANCED/PRECISE levels while pinning
        // exact start/end points and sharp corners so letter shapes never drift.
        val weight = when (settings.stabilizationLevel) {
            StabilizationLevel.NATURAL -> 0.0f
            StabilizationLevel.BALANCED -> 0.16f
            StabilizationLevel.PRECISE -> 0.28f
        }
        if (weight <= 0f) return clean

        val refined = ArrayList<VecPoint>(clean.size)
        refined.add(clean.first())
        for (i in 1 until clean.lastIndex) {
            val prev = clean[i - 1]
            val curr = clean[i]
            val next = clean[i + 1]

            val v1x = curr.x - prev.x
            val v1y = curr.y - prev.y
            val v2x = next.x - curr.x
            val v2y = next.y - curr.y
            val l1 = hypot(v1x.toDouble(), v1y.toDouble()).toFloat()
            val l2 = hypot(v2x.toDouble(), v2y.toDouble()).toFloat()

            val isCorner = if (l1 > 0.5f && l2 > 0.5f) {
                val cos = (v1x * v2x + v1y * v2y) / (l1 * l2)
                cos < settings.stabilizationLevel.cornerBreakCos
            } else {
                false
            }

            if (isCorner) {
                refined.add(curr)
            } else {
                val avgX = (prev.x + next.x) * 0.5f
                val avgY = (prev.y + next.y) * 0.5f
                refined.add(
                    VecPoint(
                        x = curr.x + (avgX - curr.x) * weight,
                        y = curr.y + (avgY - curr.y) * weight
                    )
                )
            }
        }
        refined.add(clean.last())
        return refined
    }

    companion object {
        /**
         * Pure Catmull-Rom to cubic Bezier segment control-point computation.
         * Returns Pair(controlPoint1, controlPoint2) for curve P1 -> P2 using neighbors P0, P3.
         */
        fun catmullRomControlPoints(
            p0: VecPoint,
            p1: VecPoint,
            p2: VecPoint,
            p3: VecPoint,
            tension: Float = 0.5f
        ): Pair<VecPoint, VecPoint> {
            val factor = tension / 3f
            val cp1 = VecPoint(
                x = p1.x + (p2.x - p0.x) * factor,
                y = p1.y + (p2.y - p0.y) * factor
            )
            val cp2 = VecPoint(
                x = p2.x - (p3.x - p1.x) * factor,
                y = p2.y - (p3.y - p1.y) * factor
            )
            return cp1 to cp2
        }

        /**
         * Allocation-free Catmull-Rom control point writer for hot drawing loops.
         * Writes [cp1x, cp1y, cp2x, cp2y] into [out] (must have length >= 4).
         */
        fun catmullRomWrite(
            p0: VecPoint,
            p1: VecPoint,
            p2: VecPoint,
            p3: VecPoint,
            out: FloatArray,
            tension: Float = 0.5f
        ) {
            val factor = tension / 3f
            out[0] = p1.x + (p2.x - p0.x) * factor
            out[1] = p1.y + (p2.y - p0.y) * factor
            out[2] = p2.x - (p3.x - p1.x) * factor
            out[3] = p2.y - (p3.y - p1.y) * factor
        }

        /**
         * Safe live stroke-width multiplier for devices/styluses reporting meaningful pressure.
         * Returns 1.0f for standard finger devices reporting 0f, 1f, or invalid values so
         * chosen pen thickness always stays faithful.
         */
        fun pressureWidthMultiplier(rawPressure: Float): Float {
            if (!rawPressure.isFinite() || rawPressure <= 0.02f || rawPressure >= 0.99f) {
                return 1f
            }
            return (0.72f + rawPressure * 0.56f).coerceIn(0.72f, 1.28f)
        }
    }
}
