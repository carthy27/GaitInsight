package com.gaitinsight.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Makes fake MediaPipe pose sequences of a runner on a treadmill, filmed side-on,
 * with known cadence, bounce, lean, overstride and left/right imbalance.
 * The analyser must recover these values, which tests it without any real video.
 */
data class SyntheticRunner(
    val cadenceSpm: Double = 170.0,
    /** Left vs right step time symmetry index, %. Left steps are the longer ones. */
    val stepAsymmetryPct: Double = 0.0,
    /** Peak-to-peak hip bounce as % of leg length. */
    val verticalOscillationPct: Double = 8.0,
    val trunkLeanDeg: Double = 6.0,
    /** How far ahead of the hips the foot lands, % of leg length. */
    val overstridePct: Double = 20.0,
    val direction: Int = 1,
    val legLengthPx: Double = 400.0,
    val heelStrike: Boolean = false,
    val fps: Double = 30.0,
    val durationSec: Double = 20.0,
    val noisePx: Double = 0.0,
    val seed: Int = 1,
    val imageWidth: Int = 1920,
    val imageHeight: Int = 1080,
) {
    private val cx = imageWidth / 2.0
    private val baseHipY = imageHeight / 2.0 - legLengthPx * 0.35
    private val groundY = baseHipY + legLengthPx * 0.9
    private val amplitude = verticalOscillationPct / 200.0 * legLengthPx
    private val reach = overstridePct / 100.0 * legLengthPx

    /** Mid-stance times and the side on the ground, covering a margin either side of the clip. */
    private val steps: List<Pair<Double, Side>> = run {
        val mean = 60.0 / cadenceSpm
        val leftStep = mean * (1 + stepAsymmetryPct / 200.0)
        val rightStep = mean * (1 - stepAsymmetryPct / 200.0)
        val out = mutableListOf<Pair<Double, Side>>()
        var t = -1.0
        var side = Side.RIGHT
        while (t < durationSec + 1.0) {
            out += t to side
            side = if (side == Side.RIGHT) Side.LEFT else Side.RIGHT
            t += if (side == Side.LEFT) leftStep else rightStep
        }
        out
    }

    fun frames(): List<PoseFrame> {
        val rnd = java.util.Random(seed.toLong())
        val count = (durationSec * fps).toInt() + 1
        return (0 until count).map { i ->
            val t = i / fps
            val points = pose(t).map { p ->
                if (noisePx > 0) Point(p.x + rnd.nextGaussian() * noisePx, p.y + rnd.nextGaussian() * noisePx) else p
            }
            PoseFrame(
                timestampMs = (t * 1000).toLong(),
                landmarks = points.map { Landmark((it.x / imageWidth).toFloat(), (it.y / imageHeight).toFloat()) },
            )
        }
    }

    private fun hipY(t: Double): Double {
        val k = steps.indexOfLast { it.first <= t }
        val (a, b) = steps[k].first to steps[k + 1].first
        val phase = (t - a) / (b - a)
        return baseHipY + amplitude * cos(2 * PI * phase)
    }

    private fun ankle(side: Side, t: Double): Point {
        val mids = steps.filter { it.second == side }.map { it.first }
        val j = mids.indexOfLast { it <= t }
        val (m0, m1) = mids[j] to mids[j + 1]
        val stride = m1 - m0
        val half = 0.2 * stride
        return when {
            t - m0 <= half -> stance(0.5 + (t - m0) / (2 * half))
            m1 - t <= half -> stance(0.5 - (m1 - t) / (2 * half))
            else -> {
                val q = (t - m0 - half) / (stride - 2 * half)
                Point(cx + direction * reach * (-1 + 2 * q), groundY - legLengthPx * 0.25 * sin(PI * q))
            }
        }
    }

    /** s = 0 at foot contact (in front), 1 at toe-off (behind). */
    private fun stance(s: Double) = Point(cx + direction * reach * (1 - 2 * s), groundY)

    private fun knee(hip: Point, ankle: Point): Point {
        val seg = legLengthPx / 2
        val v = ankle - hip
        val d = v.length().coerceAtMost(legLengthPx * 0.999)
        val mid = hip + v * 0.5
        val h = sqrt(seg * seg - (d / 2) * (d / 2))
        var nx = -v.y / v.length()
        var ny = v.x / v.length()
        if (nx * direction < 0) { nx = -nx; ny = -ny }
        return Point(mid.x + nx * h, mid.y + ny * h)
    }

    private fun pose(t: Double): List<Point> {
        val hip = Point(cx, hipY(t))
        val lean = Math.toRadians(trunkLeanDeg)
        val shoulder = Point(cx + direction * sin(lean) * 0.6 * legLengthPx, hip.y - cos(lean) * 0.6 * legLengthPx)
        val pts = MutableList(PoseIndex.COUNT) { shoulder }
        pts[PoseIndex.NOSE] = Point(shoulder.x + direction * 20, shoulder.y - 0.25 * legLengthPx)
        pts[PoseIndex.LEFT_SHOULDER] = shoulder
        pts[PoseIndex.RIGHT_SHOULDER] = shoulder
        for (side in Side.entries) {
            val a = ankle(side, t)
            val k = knee(hip, a)
            val toeLift = if (heelStrike) 0.08 * legLengthPx else 0.0
            val heel = Point(a.x - direction * 0.06 * legLengthPx, a.y + 0.04 * legLengthPx)
            val toe = Point(a.x + direction * 0.2 * legLengthPx, a.y + 0.04 * legLengthPx - toeLift)
            val left = side == Side.LEFT
            pts[if (left) PoseIndex.LEFT_HIP else PoseIndex.RIGHT_HIP] = hip
            pts[if (left) PoseIndex.LEFT_KNEE else PoseIndex.RIGHT_KNEE] = k
            pts[if (left) PoseIndex.LEFT_ANKLE else PoseIndex.RIGHT_ANKLE] = a
            pts[if (left) PoseIndex.LEFT_HEEL else PoseIndex.RIGHT_HEEL] = heel
            pts[if (left) PoseIndex.LEFT_FOOT_INDEX else PoseIndex.RIGHT_FOOT_INDEX] = toe
        }
        return pts
    }
}
