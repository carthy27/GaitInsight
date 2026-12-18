package com.gaitinsight.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SuggestionEngineTest {
    private val goodForm = FormScore(90, emptyList())
    private val fine = CheckIn(4, 2, 4)

    private fun readiness(level: ReadinessLevel, drivers: List<Driver> = emptyList()) =
        Readiness(level, 0.5, drivers, baselineReady = true, baselineProgress = 5)

    @Test
    fun `fatigued gets a rest suggestion first`() {
        val s = SuggestionEngine.suggest(readiness(ReadinessLevel.FATIGUED), goodForm, fine)
        assertEquals(Suggestion.Kind.RECOVERY, s.first().kind)
    }

    @Test
    fun `fresh gets a training suggestion`() {
        val s = SuggestionEngine.suggest(readiness(ReadinessLevel.FRESH), goodForm, fine)
        assertEquals("Good day to train", s.first().title)
    }

    @Test
    fun `cadence driver is explained with the change`() {
        val d = Driver(FatigueSignal.CADENCE, today = 162.0, usual = 172.0, worseness = 3.0)
        val s = SuggestionEngine.suggest(readiness(ReadinessLevel.FATIGUED, listOf(d)), goodForm, fine)
        assertTrue(s.any { it.title == "Cadence down 10 steps/min" })
    }

    @Test
    fun `asymmetry points to a physio`() {
        val d = Driver(FatigueSignal.STEP_ASYMMETRY, 9.0, 2.0, 3.0)
        val s = SuggestionEngine.suggest(readiness(ReadinessLevel.SOME_FATIGUE, listOf(d)), goodForm, fine)
        assertTrue(s.any { it.kind == Suggestion.Kind.SAFETY && "physio" in it.detail })
    }

    @Test
    fun `form weakness gets a drill`() {
        val form = FormScore(70, listOf(Penalty(FormMetric.OVERSTRIDE, 35.0, 13.0)))
        val s = SuggestionEngine.suggest(readiness(ReadinessLevel.FRESH), form, fine)
        assertTrue(s.any { it.title == "Land closer to your hips" })
    }

    @Test
    fun `long tired streak is flagged`() {
        val s = SuggestionEngine.suggest(
            readiness(ReadinessLevel.SOME_FATIGUE), goodForm, fine,
            recentLevels = List(3) { ReadinessLevel.FATIGUED },
        )
        assertTrue(s.any { it.title.startsWith("Tired for 4 checks") })
    }

    @Test
    fun `never more than four suggestions`() {
        val drivers = listOf(Driver(FatigueSignal.CADENCE, 160.0, 172.0, 3.0))
        val form = FormScore(40, listOf(Penalty(FormMetric.OVERSTRIDE, 40.0, 16.0)))
        val s = SuggestionEngine.suggest(
            readiness(ReadinessLevel.FATIGUED, drivers), form, CheckIn(1, 5, 1),
            recentLevels = List(5) { ReadinessLevel.FATIGUED },
        )
        assertEquals(SuggestionEngine.MAX_SUGGESTIONS, s.size)
    }
}
