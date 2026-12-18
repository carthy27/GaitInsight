package com.gaitinsight.app.data

import com.gaitinsight.core.AnalysisResult
import com.gaitinsight.core.CheckIn
import com.gaitinsight.core.FormScore
import com.gaitinsight.core.FormScoreCalculator
import com.gaitinsight.core.GaitAnalyzer
import com.gaitinsight.core.GaitMetrics
import com.gaitinsight.core.PoseFrame
import com.gaitinsight.core.Readiness
import com.gaitinsight.core.ReadinessEstimator
import com.gaitinsight.core.SessionSummary
import com.gaitinsight.core.Suggestion
import com.gaitinsight.core.SuggestionEngine

/** Everything the result screen shows for one daily check. */
data class CheckOutcome(
    val metrics: GaitMetrics,
    val form: FormScore,
    val readiness: Readiness,
    val suggestions: List<Suggestion>,
    val record: SessionRecord,
)

sealed interface CheckResult {
    data class Done(val outcome: CheckOutcome) : CheckResult
    data class Retry(val message: String) : CheckResult
}

/** Turns poses plus a check-in into a scored, explained daily check. No Android code, so it is unit tested on the JVM. */
class DailyCheck(
    private val analyzer: GaitAnalyzer = GaitAnalyzer(),
    private val scorer: FormScoreCalculator = FormScoreCalculator(),
) {
    fun run(
        frames: List<PoseFrame>,
        width: Int,
        height: Int,
        checkIn: CheckIn,
        history: List<SessionRecord>,
        nowMs: Long,
    ): CheckResult {
        val metrics = when (val r = analyzer.analyze(frames, width, height)) {
            is AnalysisResult.NotEnoughData -> return CheckResult.Retry(r.reason.message)
            is AnalysisResult.Success -> r.metrics
        }
        val form = scorer.score(metrics)
        val summary = SessionSummary.of(metrics, form, checkIn)
        val readiness = ReadinessEstimator.estimate(summary, history.map { it.summary })
        val suggestions = SuggestionEngine.suggest(readiness, form, checkIn, history.takeLast(7).map { it.readiness })
        val overstride = listOfNotNull(metrics.left.overstridePct, metrics.right.overstridePct)
            .takeIf { it.isNotEmpty() }?.average()
        val record = SessionRecord(
            id = nowMs,
            timestampMs = nowMs,
            summary = summary,
            readiness = readiness.level,
            fatigueIndex = readiness.fatigueIndex,
            baselineReady = readiness.baselineReady,
            overstridePct = overstride,
            topPenalties = form.penalties.take(3).map { it.metric.name },
        )
        return CheckResult.Done(CheckOutcome(metrics, form, readiness, suggestions, record))
    }
}
