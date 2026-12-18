package com.gaitinsight.core

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * One body landmark as MediaPipe Pose Landmarker returns it:
 * x and y are normalised to the image (0..1, y pointing down),
 * visibility is the model's confidence that the point is in view.
 */
data class Landmark(
    val x: Float,
    val y: Float,
    val z: Float = 0f,
    val visibility: Float = 1f,
)

/** All 33 landmarks for one video frame, or an empty list when no person was found. */
data class PoseFrame(
    val timestampMs: Long,
    val landmarks: List<Landmark>,
)

/** MediaPipe Pose landmark indices used by GaitInsight. */
object PoseIndex {
    const val NOSE = 0
    const val LEFT_SHOULDER = 11
    const val RIGHT_SHOULDER = 12
    const val LEFT_HIP = 23
    const val RIGHT_HIP = 24
    const val LEFT_KNEE = 25
    const val RIGHT_KNEE = 26
    const val LEFT_ANKLE = 27
    const val RIGHT_ANKLE = 28
    const val LEFT_HEEL = 29
    const val RIGHT_HEEL = 30
    const val LEFT_FOOT_INDEX = 31
    const val RIGHT_FOOT_INDEX = 32
    const val COUNT = 33
}

enum class Side { LEFT, RIGHT }

/** A point in image pixels (y points down). */
data class Point(val x: Double, val y: Double) {
    operator fun minus(o: Point) = Point(x - o.x, y - o.y)
    operator fun plus(o: Point) = Point(x + o.x, y + o.y)
    operator fun times(k: Double) = Point(x * k, y * k)
    fun length() = hypot(x, y)
}

object Geometry {
    /** Angle at [b] in the triangle a-b-c, in degrees (180 = straight line). Same as angle_between() in gaitinsight_phase1.py. */
    fun angleAt(a: Point, b: Point, c: Point): Double {
        val ba = a - b
        val bc = c - b
        val denom = ba.length() * bc.length() + 1e-8
        val cos = ((ba.x * bc.x + ba.y * bc.y) / denom).coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cos))
    }

    /** Knee flexion in degrees: 0 = straight leg. */
    fun kneeFlexion(hip: Point, knee: Point, ankle: Point): Double = 180.0 - angleAt(hip, knee, ankle)

    fun midpoint(a: Point, b: Point) = Point((a.x + b.x) / 2, (a.y + b.y) / 2)

    fun distance(a: Point, b: Point) = (a - b).length()

    /**
     * Trunk lean from vertical in degrees. Positive = leaning in the direction
     * of travel ([direction] is +1 when running towards image right, -1 towards left).
     */
    fun trunkLean(shoulderMid: Point, hipMid: Point, direction: Int): Double {
        val dx = (shoulderMid.x - hipMid.x) * direction
        val dy = hipMid.y - shoulderMid.y // positive when shoulders are above hips
        return Math.toDegrees(atan2(dx, abs(dy)))
    }

    /** Symmetry index: |a - b| as a percentage of their mean. 0 = perfectly symmetrical. */
    fun symmetryIndex(a: Double, b: Double): Double {
        val mean = (abs(a) + abs(b)) / 2
        return if (mean < 1e-9) 0.0 else abs(a - b) / mean * 100.0
    }
}
