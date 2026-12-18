package com.gaitinsight.core

import kotlin.math.roundToInt

/** A form measure that can cost points. */
enum class FormMetric(val label: String, val unit: String) {
    STEP_TIME_ASYMMETRY("Left/right step timing", "%"),
    KNEE_ASYMMETRY("Left/right knee bend at landing", "%"),
    OVERSTRIDE("Foot landing ahead of hips", "% leg"),
    VERTICAL_OSCILLATION("Bounce", "% leg"),
    CADENCE("Cadence", "steps/min"),
    STEP_VARIABILITY("Rhythm consistency", "%"),
    TRUNK_LEAN("Trunk lean", "°"),
}

data class Penalty(
    val metric: FormMetric,
    val value: Double,
    /** Points taken off the 100, after weighting. */
    val points: Double,
)

data class FormScore(
    /** 0 to 100, higher is better. */
    val score: Int,
    /** Biggest point losses first. */
    val penalties: List<Penalty>,
) {
    val band: Band get() = when {
        score >= 85 -> Band.EXCELLENT
        score >= 70 -> Band.GOOD
        score >= 50 -> Band.FAIR
        else -> Band.NEEDS_WORK
    }

    enum class Band(val label: String) { EXCELLENT("Excellent"), GOOD("Good"), FAIR("Fair"), NEEDS_WORK("Needs work") }
}

/**
 * Daily 0 to 100 form score.
 *
 * Same idea as FormScoreCalculator in form_score_classifier.py: start at 100 and take off
 * weighted points per metric, each capped so no single metric can dominate. The lab-only
 * metrics (pronation, 3D joint rotation) are replaced with ones a phone camera can measure.
 * Weights favour step asymmetry, which correlated most strongly with poor form in the lab data.
 *
 * Each rule has a "good" value (no penalty) and a "bad" value (full penalty), linear in between.
 */
class FormScoreCalculator(private val rules: Map<FormMetric, Rule> = DEFAULT_RULES) {

    data class Rule(val weight: Double, val good: Double, val bad: Double) {
        /** 0 at good, 1 at bad and beyond. Works whether bad is above or below good. */
        fun penaltyFraction(value: Double): Double {
            val f = (value - good) / (bad - good)
            return f.coerceIn(0.0, 1.0)
        }
    }

    fun score(m: GaitMetrics): FormScore {
        val values = buildMap {
            m.stepTimeAsymmetryPct?.let { put(FormMetric.STEP_TIME_ASYMMETRY, it) }
            m.kneeFlexionAsymmetryPct?.let { put(FormMetric.KNEE_ASYMMETRY, it) }
            listOfNotNull(m.left.overstridePct, m.right.overstridePct).takeIf { it.isNotEmpty() }
                ?.let { put(FormMetric.OVERSTRIDE, it.average()) }
            put(FormMetric.VERTICAL_OSCILLATION, m.verticalOscillationPct)
            put(FormMetric.CADENCE, m.cadenceSpm)
            put(FormMetric.STEP_VARIABILITY, m.stepTimeVariabilityPct)
            put(FormMetric.TRUNK_LEAN, m.trunkLeanDeg)
        }
        return score(values)
    }

    fun score(values: Map<FormMetric, Double>): FormScore {
        val used = values.filterKeys { it in rules }
        val totalWeight = used.keys.sumOf { rules.getValue(it).weight }
        if (totalWeight == 0.0) return FormScore(100, emptyList())
        val penalties = used.map { (metric, value) ->
            val rule = rules.getValue(metric)
            val fraction = if (metric == FormMetric.TRUNK_LEAN) leanFraction(value) else rule.penaltyFraction(value)
            Penalty(metric, value, rule.weight * fraction / totalWeight * 100.0)
        }.sortedByDescending { it.points }
        val score = (100.0 - penalties.sumOf { it.points }).coerceIn(0.0, 100.0)
        return FormScore(score.roundToInt(), penalties.filter { it.points > 0.0 })
    }

    /** Trunk lean is good inside a band (slight forward lean); leaning back or folding forward both cost points. */
    private fun leanFraction(deg: Double): Double = when {
        deg < LEAN_GOOD_MIN -> ((LEAN_GOOD_MIN - deg) / LEAN_TOLERANCE).coerceIn(0.0, 1.0)
        deg > LEAN_GOOD_MAX -> ((deg - LEAN_GOOD_MAX) / LEAN_TOLERANCE).coerceIn(0.0, 1.0)
        else -> 0.0
    }

    companion object {
        const val LEAN_GOOD_MIN = 2.0
        const val LEAN_GOOD_MAX = 12.0
        const val LEAN_TOLERANCE = 8.0

        val DEFAULT_RULES = mapOf(
            FormMetric.STEP_TIME_ASYMMETRY to Rule(weight = 2.5, good = 2.0, bad = 12.0),
            FormMetric.OVERSTRIDE to Rule(weight = 2.0, good = 15.0, bad = 40.0),
            FormMetric.VERTICAL_OSCILLATION to Rule(weight = 2.0, good = 10.0, bad = 16.0),
            FormMetric.KNEE_ASYMMETRY to Rule(weight = 1.5, good = 5.0, bad = 25.0),
            FormMetric.CADENCE to Rule(weight = 1.5, good = 165.0, bad = 140.0),
            FormMetric.STEP_VARIABILITY to Rule(weight = 1.5, good = 3.0, bad = 8.0),
            // good/bad unused for lean (see leanFraction); weight still applies.
            FormMetric.TRUNK_LEAN to Rule(weight = 1.0, good = 0.0, bad = 1.0),
        )
    }
}
