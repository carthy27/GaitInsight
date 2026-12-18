package com.gaitinsight.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FormScoreTest {
    private val calc = FormScoreCalculator()

    private val perfect = mapOf(
        FormMetric.STEP_TIME_ASYMMETRY to 1.0,
        FormMetric.KNEE_ASYMMETRY to 2.0,
        FormMetric.OVERSTRIDE to 10.0,
        FormMetric.VERTICAL_OSCILLATION to 8.0,
        FormMetric.CADENCE to 175.0,
        FormMetric.STEP_VARIABILITY to 2.0,
        FormMetric.TRUNK_LEAN to 6.0,
    )

    @Test
    fun `perfect form scores 100`() {
        val s = calc.score(perfect)
        assertEquals(100, s.score)
        assertTrue(s.penalties.isEmpty())
        assertEquals(FormScore.Band.EXCELLENT, s.band)
    }

    @Test
    fun `worst form scores 0`() {
        val worst = mapOf(
            FormMetric.STEP_TIME_ASYMMETRY to 50.0,
            FormMetric.KNEE_ASYMMETRY to 80.0,
            FormMetric.OVERSTRIDE to 90.0,
            FormMetric.VERTICAL_OSCILLATION to 30.0,
            FormMetric.CADENCE to 120.0,
            FormMetric.STEP_VARIABILITY to 20.0,
            FormMetric.TRUNK_LEAN to 35.0,
        )
        assertEquals(0, calc.score(worst).score)
    }

    @Test
    fun `penalty stops at its cap`() {
        val bad = calc.score(perfect + (FormMetric.STEP_TIME_ASYMMETRY to 12.0))
        val terrible = calc.score(perfect + (FormMetric.STEP_TIME_ASYMMETRY to 60.0))
        assertEquals(bad.score, terrible.score)
        // Step asymmetry has weight 2.5 of 12.0 in total, so at most about 21 points.
        assertEquals(79, bad.score)
    }

    @Test
    fun `biggest loss is listed first`() {
        val s = calc.score(perfect + (FormMetric.OVERSTRIDE to 40.0) + (FormMetric.CADENCE to 160.0))
        assertEquals(FormMetric.OVERSTRIDE, s.penalties.first().metric)
    }

    @Test
    fun `leaning back costs points too`() {
        assertTrue(calc.score(perfect + (FormMetric.TRUNK_LEAN to -6.0)).score < 100)
        assertTrue(calc.score(perfect + (FormMetric.TRUNK_LEAN to 20.0)).score < 100)
    }

    @Test
    fun `missing metrics are left out, not counted as zero`() {
        assertEquals(100, calc.score(mapOf(FormMetric.CADENCE to 175.0)).score)
    }

    @Test
    fun `scores a synthetic runner end to end`() {
        val r = SyntheticRunner(cadenceSpm = 175.0, overstridePct = 12.0, verticalOscillationPct = 8.0)
        val m = (GaitAnalyzer().analyze(r.frames(), r.imageWidth, r.imageHeight) as AnalysisResult.Success).metrics
        val s = calc.score(m)
        assertTrue(s.score >= 90, "score ${s.score} penalties ${s.penalties}")
        val sloppy = SyntheticRunner(cadenceSpm = 150.0, overstridePct = 35.0, verticalOscillationPct = 14.0, stepAsymmetryPct = 10.0)
        val m2 = (GaitAnalyzer().analyze(sloppy.frames(), sloppy.imageWidth, sloppy.imageHeight) as AnalysisResult.Success).metrics
        assertTrue(calc.score(m2).score < 70, "sloppy score ${calc.score(m2)}")
    }
}
