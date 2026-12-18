package com.gaitinsight.core

import kotlin.math.abs
import kotlin.math.roundToInt

data class Suggestion(val title: String, val detail: String, val kind: Kind) {
    enum class Kind { TRAINING, RECOVERY, FORM, SAFETY }
}

/**
 * Plain-language advice from today's readiness and form score.
 * This is training guidance, not medical advice; anything that looks like a one-sided
 * problem that persists points the runner to a physio.
 */
object SuggestionEngine {
    const val MAX_SUGGESTIONS = 4

    fun suggest(readiness: Readiness, form: FormScore, checkIn: CheckIn, recentLevels: List<ReadinessLevel> = emptyList()): List<Suggestion> {
        val out = mutableListOf<Suggestion>()

        out += when (readiness.level) {
            ReadinessLevel.FRESH -> Suggestion(
                "Good day to train",
                "You look rested. If your plan has a harder session, today suits it.",
                Suggestion.Kind.TRAINING,
            )
            ReadinessLevel.SOME_FATIGUE -> Suggestion(
                "Keep it easy today",
                "Some signs of tiredness. Run at a pace you could chat at and skip intervals or races.",
                Suggestion.Kind.TRAINING,
            )
            ReadinessLevel.FATIGUED -> Suggestion(
                "Rest or recovery jog",
                "Your running looks tired. Take a rest day, or at most 20 to 30 minutes of very easy jogging.",
                Suggestion.Kind.RECOVERY,
            )
        }

        // Several tired days in a row is worth flagging on its own.
        val tiredStreak = (recentLevels + readiness.level).takeLastWhile { it != ReadinessLevel.FRESH }.size
        if (tiredStreak >= 4) {
            out += Suggestion(
                "Tired for $tiredStreak checks in a row",
                "Plan a lighter week. Lasting fatigue can mean you're overreaching or run down.",
                Suggestion.Kind.RECOVERY,
            )
        }

        readiness.drivers.firstOrNull()?.let { out += driverSuggestion(it) }

        if (checkIn.sleep <= 2) {
            out += Suggestion("Prioritise sleep", "Poor sleep slows recovery more than most things. Aim for an early night.", Suggestion.Kind.RECOVERY)
        }
        if (checkIn.soreness >= 4) {
            out += Suggestion(
                "Look after sore legs",
                "Gentle mobility or foam rolling helps. If one spot is sharp or getting worse, rest it and see a physio.",
                Suggestion.Kind.SAFETY,
            )
        }

        form.penalties.firstOrNull { it.points >= 3.0 }?.let { out += formSuggestion(it) }

        return out.distinctBy { it.title }.take(MAX_SUGGESTIONS)
    }

    private fun driverSuggestion(d: Driver): Suggestion {
        val change = abs(d.today - d.usual)
        return when (d.signal) {
            FatigueSignal.CADENCE -> Suggestion(
                "Cadence down ${change.roundToInt()} steps/min",
                "Tired legs take slower, longer steps. Keep today's run short and relaxed.",
                Suggestion.Kind.RECOVERY,
            )
            FatigueSignal.RHYTHM -> Suggestion(
                "Your rhythm is less steady",
                "Step timing varies more than usual, a common sign of tired muscles. Go easy and keep it short.",
                Suggestion.Kind.RECOVERY,
            )
            FatigueSignal.FORM_SCORE -> Suggestion(
                "Form below your normal",
                "Your score is ${change.roundToInt()} points under your usual. Easy running today, and check again tomorrow.",
                Suggestion.Kind.RECOVERY,
            )
            FatigueSignal.TRUNK_LEAN -> Suggestion(
                "Leaning further forward",
                "Usually tired hips or core. Think \"run tall\", and add planks and dead bugs on a strength day.",
                Suggestion.Kind.FORM,
            )
            FatigueSignal.STEP_ASYMMETRY, FatigueSignal.KNEE_ASYMMETRY -> Suggestion(
                "One side is working differently",
                "Your left and right legs are less even than usual. If one side hurts, rest it. If it lasts 3 or more days, see a physio.",
                Suggestion.Kind.SAFETY,
            )
            FatigueSignal.BOUNCE -> Suggestion(
                "More bounce than usual",
                "Extra up-and-down movement wastes energy when tired. Keep the run easy and think \"run forward, not up\".",
                Suggestion.Kind.FORM,
            )
        }
    }

    private fun formSuggestion(p: Penalty): Suggestion = when (p.metric) {
        FormMetric.OVERSTRIDE -> Suggestion(
            "Land closer to your hips",
            "Your foot lands well in front of you. Try a slightly quicker step (about 5% higher cadence) so it lands under you.",
            Suggestion.Kind.FORM,
        )
        FormMetric.VERTICAL_OSCILLATION -> Suggestion(
            "Reduce the bounce",
            "Focus on moving forward, not up. Short strides drills and a slightly higher cadence help.",
            Suggestion.Kind.FORM,
        )
        FormMetric.CADENCE -> Suggestion(
            "Try a quicker step",
            "Your cadence is ${p.value.roundToInt()} steps/min. Run 5 minutes to a metronome about 5% faster, a few times a week.",
            Suggestion.Kind.FORM,
        )
        FormMetric.STEP_TIME_ASYMMETRY, FormMetric.KNEE_ASYMMETRY -> Suggestion(
            "Even out left and right",
            "Single-leg strength helps: step-ups, single-leg squats and glute bridges, a little more on the weaker side.",
            Suggestion.Kind.FORM,
        )
        FormMetric.STEP_VARIABILITY -> Suggestion(
            "Smooth out your rhythm",
            "Steady easy runs and strides on flat ground build a consistent step.",
            Suggestion.Kind.FORM,
        )
        FormMetric.TRUNK_LEAN -> if (p.value > FormScoreCalculator.LEAN_GOOD_MAX) Suggestion(
            "Stand taller",
            "You're folding forward. Lean slightly from the ankles, not the waist, and build core strength.",
            Suggestion.Kind.FORM,
        ) else Suggestion(
            "Lean slightly forward",
            "You're upright or leaning back, which acts as a brake. Let your body tip forward a little from the ankles.",
            Suggestion.Kind.FORM,
        )
    }
}
