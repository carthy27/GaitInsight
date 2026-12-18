package com.gaitinsight.core

import kotlin.math.max

/** Three-tap check-in before recording. Each answer is 1 to 5. */
data class CheckIn(
    /** 1 = slept badly, 5 = slept great. */
    val sleep: Int,
    /** 1 = no soreness, 5 = very sore. */
    val soreness: Int,
    /** 1 = exhausted, 5 = full of energy. */
    val energy: Int,
) {
    init {
        require(sleep in 1..5 && soreness in 1..5 && energy in 1..5) { "Check-in answers must be 1 to 5" }
    }

    /** 0 = feels completely fresh, 1 = feels completely drained. */
    val subjectiveFatigue: Double
        get() = ((5 - sleep) / 4.0 + (soreness - 1) / 4.0 + (5 - energy) / 4.0) / 3.0
}

/** What gets stored for each daily check and compared over time. */
data class SessionSummary(
    val cadenceSpm: Double,
    val stepTimeVariabilityPct: Double,
    val verticalOscillationPct: Double,
    val trunkLeanDeg: Double,
    val stepTimeAsymmetryPct: Double?,
    val kneeFlexionAsymmetryPct: Double?,
    val formScore: Int,
    val checkIn: CheckIn,
) {
    companion object {
        fun of(m: GaitMetrics, score: FormScore, checkIn: CheckIn) = SessionSummary(
            cadenceSpm = m.cadenceSpm,
            stepTimeVariabilityPct = m.stepTimeVariabilityPct,
            verticalOscillationPct = m.verticalOscillationPct,
            trunkLeanDeg = m.trunkLeanDeg,
            stepTimeAsymmetryPct = m.stepTimeAsymmetryPct,
            kneeFlexionAsymmetryPct = m.kneeFlexionAsymmetryPct,
            formScore = score.score,
            checkIn = checkIn,
        )
    }
}

/**
 * Signals that research links to running fatigue and that a side-on video can measure.
 * [worseWhenHigher] says which direction means more tired; [minChange] is the smallest
 * change worth reacting to, so a very consistent baseline doesn't make tiny wobbles look alarming.
 */
enum class FatigueSignal(
    val label: String,
    val worseWhenHigher: Boolean,
    val minChange: Double,
    val weight: Double,
    val read: (SessionSummary) -> Double?,
) {
    CADENCE("Cadence", false, 3.0, 1.5, { it.cadenceSpm }),
    RHYTHM("Rhythm consistency", true, 1.0, 1.5, { it.stepTimeVariabilityPct }),
    FORM_SCORE("Form score", false, 4.0, 1.0, { it.formScore.toDouble() }),
    TRUNK_LEAN("Forward lean", true, 2.0, 1.0, { it.trunkLeanDeg }),
    STEP_ASYMMETRY("Left/right step timing", true, 2.0, 1.0, { it.stepTimeAsymmetryPct }),
    KNEE_ASYMMETRY("Left/right knee bend", true, 4.0, 0.75, { it.kneeFlexionAsymmetryPct }),
    BOUNCE("Bounce", true, 1.0, 0.5, { it.verticalOscillationPct }),
}

/** Your personal normal, built from checks on days you felt fresh. */
class Baseline private constructor(
    private val stats: Map<FatigueSignal, Pair<Double, Double>>,
    val sessionCount: Int,
) {
    fun mean(signal: FatigueSignal) = stats[signal]?.first
    fun spread(signal: FatigueSignal) = stats[signal]?.second

    /** How many "normal days" worse than baseline today is, for one signal (0 if better). */
    fun worseness(signal: FatigueSignal, value: Double): Double? {
        val (mean, sd) = stats[signal] ?: return null
        val diff = if (signal.worseWhenHigher) value - mean else mean - value
        return diff / max(sd, signal.minChange)
    }

    companion object {
        const val REQUIRED_SESSIONS = 5
        const val MAX_SESSIONS = 10
        const val FRESH_THRESHOLD = 0.5

        /**
         * Builds a baseline from history (oldest first) using the most recent sessions
         * where the check-in said the runner felt fresh. Returns null until there are enough.
         */
        fun build(history: List<SessionSummary>): Baseline? {
            val fresh = history.filter { it.checkIn.subjectiveFatigue < FRESH_THRESHOLD }.takeLast(MAX_SESSIONS)
            if (fresh.size < REQUIRED_SESSIONS) return null
            val stats = FatigueSignal.entries.mapNotNull { signal ->
                val values = fresh.mapNotNull(signal.read)
                if (values.size < REQUIRED_SESSIONS) return@mapNotNull null
                signal to (values.average() to (Signal.std(values) ?: 0.0))
            }.toMap()
            return Baseline(stats, fresh.size)
        }

        fun freshSessionsSoFar(history: List<SessionSummary>) =
            history.count { it.checkIn.subjectiveFatigue < FRESH_THRESHOLD }
    }
}

enum class ReadinessLevel(val label: String) {
    FRESH("Fresh"),
    SOME_FATIGUE("Some fatigue"),
    FATIGUED("Fatigued"),
}

data class Driver(val signal: FatigueSignal, val today: Double, val usual: Double, val worseness: Double)

data class Readiness(
    val level: ReadinessLevel,
    /** 0 = fully rested, 1 = very fatigued. */
    val fatigueIndex: Double,
    /** Signals that moved most in the tired direction, biggest first. Empty while the baseline is building. */
    val drivers: List<Driver>,
    /** False until enough fresh checks exist; the verdict then rests on the check-in alone. */
    val baselineReady: Boolean,
    val baselineProgress: Int,
)

/**
 * Decides how rested the runner is today by comparing today's run with their own baseline
 * and blending in the check-in. There are no fatigue labels in the training data, so this
 * compares people with themselves rather than with a population model.
 */
object ReadinessEstimator {
    const val VIDEO_WEIGHT = 0.6
    const val FRESH_BELOW = 0.3
    const val FATIGUED_FROM = 0.55
    /** Worseness at which a signal counts as fully fatigued. */
    const val MAX_WORSENESS = 3.0
    const val DRIVER_THRESHOLD = 1.0

    fun estimate(today: SessionSummary, history: List<SessionSummary>): Readiness {
        val subjective = today.checkIn.subjectiveFatigue
        val baseline = Baseline.build(history)
        if (baseline == null) {
            return Readiness(
                level = levelFor(subjective),
                fatigueIndex = subjective,
                drivers = emptyList(),
                baselineReady = false,
                baselineProgress = minOf(Baseline.freshSessionsSoFar(history), Baseline.REQUIRED_SESSIONS),
            )
        }

        val scored = FatigueSignal.entries.mapNotNull { signal ->
            val value = signal.read(today) ?: return@mapNotNull null
            val w = baseline.worseness(signal, value) ?: return@mapNotNull null
            Driver(signal, value, baseline.mean(signal)!!, w)
        }
        val totalWeight = scored.sumOf { it.signal.weight }
        val video = if (totalWeight == 0.0) 0.0 else
            scored.sumOf { it.signal.weight * (it.worseness.coerceIn(0.0, MAX_WORSENESS) / MAX_WORSENESS) } / totalWeight
        val index = VIDEO_WEIGHT * video + (1 - VIDEO_WEIGHT) * subjective

        return Readiness(
            level = levelFor(index),
            fatigueIndex = index,
            drivers = scored.filter { it.worseness >= DRIVER_THRESHOLD }.sortedByDescending { it.worseness },
            baselineReady = true,
            baselineProgress = Baseline.REQUIRED_SESSIONS,
        )
    }

    private fun levelFor(index: Double) = when {
        index < FRESH_BELOW -> ReadinessLevel.FRESH
        index < FATIGUED_FROM -> ReadinessLevel.SOME_FATIGUE
        else -> ReadinessLevel.FATIGUED
    }
}
