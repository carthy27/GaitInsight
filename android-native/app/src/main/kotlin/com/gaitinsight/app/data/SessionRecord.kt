package com.gaitinsight.app.data

import com.gaitinsight.core.CheckIn
import com.gaitinsight.core.ReadinessLevel
import com.gaitinsight.core.SessionSummary
import org.json.JSONArray
import org.json.JSONObject

/** One saved daily check. Only numbers are kept; the video is deleted after analysis. */
data class SessionRecord(
    val id: Long,
    val timestampMs: Long,
    val summary: SessionSummary,
    val readiness: ReadinessLevel,
    val fatigueIndex: Double,
    val baselineReady: Boolean,
    val overstridePct: Double?,
    /** Form metrics that cost the most points, biggest first. */
    val topPenalties: List<String>,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestampMs", timestampMs)
        put("cadenceSpm", summary.cadenceSpm)
        put("stepTimeVariabilityPct", summary.stepTimeVariabilityPct)
        put("verticalOscillationPct", summary.verticalOscillationPct)
        put("trunkLeanDeg", summary.trunkLeanDeg)
        putOpt("stepTimeAsymmetryPct", summary.stepTimeAsymmetryPct)
        putOpt("kneeFlexionAsymmetryPct", summary.kneeFlexionAsymmetryPct)
        put("formScore", summary.formScore)
        put("sleep", summary.checkIn.sleep)
        put("soreness", summary.checkIn.soreness)
        put("energy", summary.checkIn.energy)
        put("readiness", readiness.name)
        put("fatigueIndex", fatigueIndex)
        put("baselineReady", baselineReady)
        putOpt("overstridePct", overstridePct)
        put("topPenalties", JSONArray(topPenalties))
    }

    companion object {
        fun fromJson(o: JSONObject) = SessionRecord(
            id = o.getLong("id"),
            timestampMs = o.getLong("timestampMs"),
            summary = SessionSummary(
                cadenceSpm = o.getDouble("cadenceSpm"),
                stepTimeVariabilityPct = o.getDouble("stepTimeVariabilityPct"),
                verticalOscillationPct = o.getDouble("verticalOscillationPct"),
                trunkLeanDeg = o.getDouble("trunkLeanDeg"),
                stepTimeAsymmetryPct = o.optDoubleOrNull("stepTimeAsymmetryPct"),
                kneeFlexionAsymmetryPct = o.optDoubleOrNull("kneeFlexionAsymmetryPct"),
                formScore = o.getInt("formScore"),
                checkIn = CheckIn(o.getInt("sleep"), o.getInt("soreness"), o.getInt("energy")),
            ),
            readiness = ReadinessLevel.valueOf(o.getString("readiness")),
            fatigueIndex = o.getDouble("fatigueIndex"),
            baselineReady = o.optBoolean("baselineReady", false),
            overstridePct = o.optDoubleOrNull("overstridePct"),
            topPenalties = o.optJSONArray("topPenalties")?.let { a -> List(a.length()) { a.getString(it) } } ?: emptyList(),
        )

        private fun JSONObject.optDoubleOrNull(key: String): Double? =
            if (has(key) && !isNull(key)) getDouble(key) else null
    }
}
