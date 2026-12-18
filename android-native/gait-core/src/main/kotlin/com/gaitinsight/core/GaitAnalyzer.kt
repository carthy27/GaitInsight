package com.gaitinsight.core

import kotlin.math.abs
import kotlin.math.roundToInt

enum class FootStrike { HEEL, MIDFOOT, FOREFOOT }

/** Per-leg measurements, averaged over every detected foot contact of that leg. */
data class LegMetrics(
    val contacts: Int,
    /** Knee bend at foot contact in degrees (0 = straight). */
    val kneeFlexionAtContactDeg: Double?,
    /** Most knee bend during the swing in degrees. */
    val peakSwingKneeFlexionDeg: Double?,
    /** How far in front of the hips the foot lands, as % of leg length. */
    val overstridePct: Double?,
    val dominantFootStrike: FootStrike?,
)

/** Everything GaitInsight measures from one side-on running clip. */
data class GaitMetrics(
    val durationSec: Double,
    val validFrameFraction: Double,
    val stepCount: Int,
    val cadenceSpm: Double,
    /** Stride-to-stride variability: coefficient of variation of step times, %. */
    val stepTimeVariabilityPct: Double,
    /** Up and down movement of the hips per step, as % of leg length. */
    val verticalOscillationPct: Double,
    /** Median forward trunk lean in degrees. */
    val trunkLeanDeg: Double,
    /** Left vs right step time difference, symmetry index %. Null if sides could not be told apart. */
    val stepTimeAsymmetryPct: Double?,
    /** Left vs right knee flexion at contact, symmetry index %. */
    val kneeFlexionAsymmetryPct: Double?,
    val left: LegMetrics,
    val right: LegMetrics,
    /** +1 when running towards the right of the frame, -1 towards the left. */
    val direction: Int,
    /** Leg length (hip to ankle) in pixels, used to make metrics independent of camera distance. */
    val legLengthPx: Double,
) {
    /** Vertical oscillation in cm, if the runner's leg length is known. */
    fun verticalOscillationCm(legLengthCm: Double) = verticalOscillationPct / 100.0 * legLengthCm
}

sealed interface AnalysisResult {
    data class Success(val metrics: GaitMetrics) : AnalysisResult
    data class NotEnoughData(val reason: Reason) : AnalysisResult

    enum class Reason(val message: String) {
        NO_PERSON("We couldn't see a person in the video. Stand side-on with your whole body in frame."),
        BODY_NOT_VISIBLE("Your legs were hidden for too much of the clip. Make sure hips, knees and feet stay in frame."),
        TOO_FEW_STEPS("We need at least 8 steps. Record for 15 to 20 seconds of steady running."),
        TOO_SHORT("The clip is too short. Record for 15 to 20 seconds."),
        NOT_SIDE_ON("We need to see you from the side. Film side-on as you run past or on a treadmill, not from in front or behind."),
    }
}

/**
 * Turns a sequence of MediaPipe poses from a side-on running video into gait metrics.
 *
 * Builds on gaitinsight_phase1.py (knee angles, trunk lean, foot strike, hip height, cadence)
 * but measures per step instead of per frame, and scales distances by leg length so results
 * don't depend on how far the phone is from the runner.
 */
class GaitAnalyzer(private val config: Config = Config()) {

    data class Config(
        val minVisibility: Float = 0.5f,
        val minValidFrameFraction: Double = 0.6,
        val minSteps: Int = 8,
        val minDurationSec: Double = 4.0,
        /** Fastest plausible cadence (steps/min) sets the minimum gap between steps. */
        val maxCadenceSpm: Double = 260.0,
        /** Hip dip a step must show to count, as a fraction of leg length. */
        val minStepProminence: Double = 0.012,
        val smoothingWindowSec: Double = 0.1,
        /** Shoulder width / torso height above which the runner is facing towards or away from the camera. */
        val maxShoulderWidthToTorso: Double = 0.3,
        /** Gaps in usable frames shorter than this are filled in; longer gaps split the clip. */
        val maxGapSec: Double = 0.25,
        /** Heel-toe height difference (fraction of foot length) beyond which a strike is heel or forefoot. */
        val footStrikeThreshold: Double = 0.15,
    )

    private class Series(val x: DoubleArray, val y: DoubleArray) {
        fun at(i: Int) = Point(x[i], y[i])
    }

    fun analyze(allFrames: List<PoseFrame>, imageWidth: Int, imageHeight: Int): AnalysisResult {
        if (allFrames.size < 2) return AnalysisResult.NotEnoughData(AnalysisResult.Reason.TOO_SHORT)
        val clipSec = (allFrames.last().timestampMs - allFrames.first().timestampMs) / 1000.0
        if (clipSec < config.minDurationSec) return AnalysisResult.NotEnoughData(AnalysisResult.Reason.TOO_SHORT)
        if (allFrames.none { it.landmarks.size >= PoseIndex.COUNT }) {
            return AnalysisResult.NotEnoughData(AnalysisResult.Reason.NO_PERSON)
        }

        // Keep only frames where the legs are visible, inside the picture and seen from the side,
        // then analyse the longest unbroken stretch of them. Real clips often start from behind,
        // pan, or lose the feet at the edge, and stitching across those gaps would invent steps.
        val usable = allFrames.map { usableFrame(it, imageWidth, imageHeight) }
        val legsVisible = allFrames.indices.count { usable[it] != FrameIssue.LEGS_HIDDEN && usable[it] != FrameIssue.NO_PERSON }
        val segment = longestRun(allFrames, usable)
        val segmentSec = segment?.let { (allFrames[it.last].timestampMs - allFrames[it.first].timestampMs) / 1000.0 } ?: 0.0
        if (segment == null || segmentSec < config.minDurationSec) {
            val notSideOn = usable.count { it == FrameIssue.NOT_SIDE_ON }
            val reason = if (notSideOn > legsVisible / 2) AnalysisResult.Reason.NOT_SIDE_ON else AnalysisResult.Reason.BODY_NOT_VISIBLE
            return AnalysisResult.NotEnoughData(reason)
        }
        val frames = allFrames.subList(segment.first, segment.last + 1)
        val durationSec = segmentSec
        val validFraction = segment.count { usable[it] == FrameIssue.NONE }.toDouble() / allFrames.size
        if (segment.count { usable[it] == FrameIssue.NONE }.toDouble() / frames.size < config.minValidFrameFraction) {
            return AnalysisResult.NotEnoughData(AnalysisResult.Reason.BODY_NOT_VISIBLE)
        }

        val fps = (frames.size - 1) / durationSec
        val smoothWindow = maxOf(1, (config.smoothingWindowSec * fps).roundToInt()) or 1

        fun series(index: Int, smooth: Boolean = true): Series? {
            val xs = DoubleArray(frames.size) { Double.NaN }
            val ys = DoubleArray(frames.size) { Double.NaN }
            frames.forEachIndexed { i, f ->
                val lm = f.landmarks.getOrNull(index) ?: return@forEachIndexed
                if (lm.visibility >= config.minVisibility && usable[segment.first + i] == FrameIssue.NONE) {
                    xs[i] = lm.x.toDouble() * imageWidth
                    ys[i] = lm.y.toDouble() * imageHeight
                }
            }
            val fx = Signal.interpolateGaps(xs) ?: return null
            val fy = Signal.interpolateGaps(ys) ?: return null
            if (!smooth) return Series(fx, fy)
            return Series(Signal.movingAverage(fx, smoothWindow), Signal.movingAverage(fy, smoothWindow))
        }

        val hip = mapOf(Side.LEFT to series(PoseIndex.LEFT_HIP), Side.RIGHT to series(PoseIndex.RIGHT_HIP))
        val knee = mapOf(Side.LEFT to series(PoseIndex.LEFT_KNEE), Side.RIGHT to series(PoseIndex.RIGHT_KNEE))
        val ankle = mapOf(Side.LEFT to series(PoseIndex.LEFT_ANKLE), Side.RIGHT to series(PoseIndex.RIGHT_ANKLE))
        val heel = mapOf(Side.LEFT to series(PoseIndex.LEFT_HEEL), Side.RIGHT to series(PoseIndex.RIGHT_HEEL))
        val toe = mapOf(Side.LEFT to series(PoseIndex.LEFT_FOOT_INDEX), Side.RIGHT to series(PoseIndex.RIGHT_FOOT_INDEX))
        val shoulderL = series(PoseIndex.LEFT_SHOULDER)
        val shoulderR = series(PoseIndex.RIGHT_SHOULDER)
        if (listOf(hip, knee, ankle).any { m -> m.values.any { it == null } }) {
            return AnalysisResult.NotEnoughData(AnalysisResult.Reason.BODY_NOT_VISIBLE)
        }
        fun hipOf(s: Side) = hip.getValue(s)!!
        fun kneeOf(s: Side) = knee.getValue(s)!!
        fun ankleOf(s: Side) = ankle.getValue(s)!!

        val n = frames.size
        val hipMid = Array(n) { Geometry.midpoint(hipOf(Side.LEFT).at(it), hipOf(Side.RIGHT).at(it)) }

        // Leg length (hip-knee + knee-ankle), median over frames and both legs.
        val legLength = Signal.median(
            Side.entries.flatMap { s ->
                (0 until n).map {
                    Geometry.distance(hipOf(s).at(it), kneeOf(s).at(it)) + Geometry.distance(kneeOf(s).at(it), ankleOf(s).at(it))
                }
            },
        ) ?: return AnalysisResult.NotEnoughData(AnalysisResult.Reason.BODY_NOT_VISIBLE)

        // Direction of travel: toes point the way the runner is going.
        val toeVsHeel = Side.entries.flatMap { s ->
            val h = heel[s] ?: return@flatMap emptyList()
            val t = toe[s] ?: return@flatMap emptyList()
            (0 until n).map { t.x[it] - h.x[it] }
        }
        val direction = if ((Signal.median(toeVsHeel) ?: 1.0) >= 0) 1 else -1

        // Steps: the hips are lowest (largest image y) in mid-stance, once per step.
        val hipY = DoubleArray(n) { hipMid[it].y }
        val minGap = maxOf(1, (fps * 60.0 / config.maxCadenceSpm).toInt())
        val steps = Signal.findPeaks(hipY, minGap, config.minStepProminence * legLength)
        if (steps.size < config.minSteps) return AnalysisResult.NotEnoughData(AnalysisResult.Reason.TOO_FEW_STEPS)

        val t = DoubleArray(n) { (frames[it].timestampMs - frames.first().timestampMs) / 1000.0 }
        // Sub-frame step times (parabola through the peak and its neighbours) so 30 fps
        // rounding doesn't bias cadence or asymmetry.
        // Timing is refined on the unsmoothed signal: smoothing shifts lopsided peaks
        // towards the flatter side, which would hide left/right differences.
        val rawHipL = series(PoseIndex.LEFT_HIP, smooth = false)!!
        val rawHipR = series(PoseIndex.RIGHT_HIP, smooth = false)!!
        val rawHipY = DoubleArray(n) { (rawHipL.y[it] + rawHipR.y[it]) / 2 }
        val half = smoothWindow / 2
        val stepTime = steps.map { i ->
            val j = (maxOf(0, i - half)..minOf(n - 1, i + half)).maxBy { rawHipY[it] }
            t[j] + Signal.subSampleOffset(rawHipY, j) / fps
        }
        val intervals = stepTime.zipWithNext { a, b -> b - a }
        // Ignore pauses or missed steps (gaps much longer than usual) when averaging.
        val typical = Signal.median(intervals)!!
        val regular = intervals.filter { it < typical * 1.5 }
        val cadence = 60.0 / regular.average()
        val variability = Signal.std(regular)!! / regular.average() * 100.0

        // Vertical oscillation: highest point between two mid-stances vs the lower of the two.
        val oscillations = steps.zipWithNext { a, b ->
            val top = (a..b).minOf { hipY[it] }
            (minOf(hipY[a], hipY[b]) - top) / legLength * 100.0
        }
        // Undo the moving average's flattening of a cycle this long (exact for a sine wave).
        val period = fps * regular.average() // hips rise and fall once per step
        val attenuation = (-half..half).sumOf { kotlin.math.cos(2 * Math.PI * it / period) } / (2 * half + 1)
        val verticalOscillation = Signal.median(oscillations)!! / attenuation.coerceAtLeast(0.5)

        // Which foot is on the ground at each mid-stance: the lower ankle.
        val stanceSide = steps.map { i ->
            if (ankleOf(Side.LEFT).y[i] >= ankleOf(Side.RIGHT).y[i]) Side.LEFT else Side.RIGHT
        }

        // Step time asymmetry: steps landing on the left vs on the right, only where sides alternate.
        val stepTimes = mutableMapOf(Side.LEFT to mutableListOf<Double>(), Side.RIGHT to mutableListOf())
        for (k in 1 until steps.size) {
            if (stanceSide[k] != stanceSide[k - 1] && intervals[k - 1] < typical * 1.5) stepTimes.getValue(stanceSide[k]) += intervals[k - 1]
        }
        val stepAsym = if (stepTimes.values.all { it.size >= 3 }) {
            Geometry.symmetryIndex(stepTimes.getValue(Side.LEFT).average(), stepTimes.getValue(Side.RIGHT).average())
        } else null

        // Per-leg contact metrics.
        fun legMetrics(side: Side): LegMetrics {
            val kneeAtContact = mutableListOf<Double>()
            val overstride = mutableListOf<Double>()
            val strikes = mutableListOf<FootStrike>()
            val peakSwing = mutableListOf<Double>()
            val own = steps.indices.filter { stanceSide[it] == side }
            for (k in own) {
                val mid = steps[k]
                val prev = if (k > 0) steps[k - 1] else maxOf(0, mid - minGap * 2)
                val contact = findContact(ankleOf(side), prev, mid, legLength)
                kneeAtContact += Geometry.kneeFlexion(hipOf(side).at(contact), kneeOf(side).at(contact), ankleOf(side).at(contact))
                overstride += (ankleOf(side).x[contact] - hipMid[contact].x) * direction / legLength * 100.0
                val h = heel[side]
                val tt = toe[side]
                if (h != null && tt != null) {
                    val footLen = Geometry.distance(h.at(contact), tt.at(contact)).coerceAtLeast(1e-6)
                    val drop = (h.y[contact] - tt.y[contact]) / footLen // positive: heel lower than toe
                    strikes += when {
                        drop > config.footStrikeThreshold -> FootStrike.HEEL
                        drop < -config.footStrikeThreshold -> FootStrike.FOREFOOT
                        else -> FootStrike.MIDFOOT
                    }
                }
            }
            // Peak knee bend during each swing: between this leg's consecutive mid-stances.
            for ((a, b) in own.zipWithNext()) {
                peakSwing += (steps[a]..steps[b]).maxOf {
                    Geometry.kneeFlexion(hipOf(side).at(it), kneeOf(side).at(it), ankleOf(side).at(it))
                }
            }
            return LegMetrics(
                contacts = own.size,
                kneeFlexionAtContactDeg = Signal.median(kneeAtContact),
                peakSwingKneeFlexionDeg = Signal.median(peakSwing),
                overstridePct = Signal.median(overstride),
                dominantFootStrike = strikes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key,
            )
        }

        val left = legMetrics(Side.LEFT)
        val right = legMetrics(Side.RIGHT)
        val kneeAsym = if (left.kneeFlexionAtContactDeg != null && right.kneeFlexionAtContactDeg != null &&
            left.contacts >= 3 && right.contacts >= 3
        ) Geometry.symmetryIndex(left.kneeFlexionAtContactDeg, right.kneeFlexionAtContactDeg) else null

        val lean = if (shoulderL != null && shoulderR != null) {
            Signal.median((0 until n).map {
                Geometry.trunkLean(Geometry.midpoint(shoulderL.at(it), shoulderR.at(it)), hipMid[it], direction)
            })!!
        } else 0.0

        return AnalysisResult.Success(
            GaitMetrics(
                durationSec = durationSec,
                validFrameFraction = validFraction,
                stepCount = steps.size,
                cadenceSpm = cadence,
                stepTimeVariabilityPct = variability,
                verticalOscillationPct = verticalOscillation,
                trunkLeanDeg = lean,
                stepTimeAsymmetryPct = stepAsym,
                kneeFlexionAsymmetryPct = kneeAsym,
                left = left,
                right = right,
                direction = direction,
                legLengthPx = legLength,
            ),
        )
    }

    private enum class FrameIssue { NONE, NO_PERSON, LEGS_HIDDEN, NOT_SIDE_ON }

    private fun usableFrame(f: PoseFrame, w: Int, h: Int): FrameIssue {
        if (f.landmarks.size < PoseIndex.COUNT) return FrameIssue.NO_PERSON
        val lm = f.landmarks
        val inPicture = CORE_JOINTS.all { lm[it].visibility >= config.minVisibility && lm[it].y in -0.02f..1.02f && lm[it].x in -0.02f..1.02f }
        if (!inPicture) return FrameIssue.LEGS_HIDDEN
        // From the side, the shoulders overlap; from the front or back they are far apart.
        val shoulderWidth = abs(lm[PoseIndex.LEFT_SHOULDER].x - lm[PoseIndex.RIGHT_SHOULDER].x) * w
        val torso = abs(
            (lm[PoseIndex.LEFT_SHOULDER].y + lm[PoseIndex.RIGHT_SHOULDER].y) / 2 - (lm[PoseIndex.LEFT_HIP].y + lm[PoseIndex.RIGHT_HIP].y) / 2,
        ) * h
        if (torso > 0 && shoulderWidth / torso > config.maxShoulderWidthToTorso) return FrameIssue.NOT_SIDE_ON
        return FrameIssue.NONE
    }

    /** Longest stretch of usable frames, bridging gaps shorter than [Config.maxGapSec]. */
    private fun longestRun(frames: List<PoseFrame>, usable: List<FrameIssue>): IntRange? {
        var best: IntRange? = null
        var start = -1
        var lastGood = -1
        fun close() {
            if (start >= 0 && (best == null || frames[lastGood].timestampMs - frames[start].timestampMs >
                    frames[best!!.last].timestampMs - frames[best!!.first].timestampMs)
            ) best = start..lastGood
        }
        for (i in frames.indices) {
            if (usable[i] != FrameIssue.NONE) continue
            if (start < 0) start = i
            else if ((frames[i].timestampMs - frames[lastGood].timestampMs) / 1000.0 > config.maxGapSec) { close(); start = i }
            lastGood = i
        }
        close()
        return best
    }

    /**
     * Foot contact for the stance whose middle is at [mid]: the first frame after [from]
     * where the ankle has come down to (nearly) its stance height.
     */
    private fun findContact(ankle: Series, from: Int, mid: Int, legLength: Double): Int {
        val groundY = ankle.y[mid]
        val tolerance = 0.03 * legLength
        for (i in from..mid) {
            if (ankle.y[i] >= groundY - tolerance) return i
        }
        return mid
    }

    companion object {
        private val CORE_JOINTS = listOf(
            PoseIndex.LEFT_HIP, PoseIndex.RIGHT_HIP, PoseIndex.LEFT_KNEE,
            PoseIndex.RIGHT_KNEE, PoseIndex.LEFT_ANKLE, PoseIndex.RIGHT_ANKLE,
        )

        /** Rough check used by the UI: is this clip long enough to bother analysing? */
        fun isLongEnough(frames: List<PoseFrame>) =
            frames.size >= 2 && abs(frames.last().timestampMs - frames.first().timestampMs) >= 4000
    }
}
