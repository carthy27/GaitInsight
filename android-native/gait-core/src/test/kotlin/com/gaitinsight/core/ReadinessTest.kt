package com.gaitinsight.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReadinessTest {
    private val rested = CheckIn(sleep = 4, soreness = 2, energy = 4)
    private val drained = CheckIn(sleep = 1, soreness = 5, energy = 1)

    private fun session(
        cadence: Double = 172.0,
        variability: Double = 2.0,
        lean: Double = 6.0,
        score: Int = 85,
        asym: Double = 2.0,
        checkIn: CheckIn = rested,
    ) = SessionSummary(cadence, variability, 8.0, lean, asym, 4.0, score, checkIn)

    /** Five fresh days with small natural day-to-day wobble. */
    private val history = listOf(
        session(cadence = 171.0, variability = 1.8, score = 86),
        session(cadence = 173.0, variability = 2.1, score = 84),
        session(cadence = 172.0, variability = 2.0, score = 85),
        session(cadence = 170.0, variability = 2.3, score = 83),
        session(cadence = 174.0, variability = 1.9, score = 87),
    )

    @Test
    fun `subjective fatigue runs from 0 to 1`() {
        assertEquals(0.0, CheckIn(5, 1, 5).subjectiveFatigue, 1e-9)
        assertEquals(1.0, CheckIn(1, 5, 1).subjectiveFatigue, 1e-9)
    }

    @Test
    fun `no baseline yet uses the check-in and shows progress`() {
        val r = ReadinessEstimator.estimate(session(), history.take(2))
        assertFalse(r.baselineReady)
        assertEquals(2, r.baselineProgress)
        assertEquals(ReadinessLevel.FRESH, r.level)
        assertTrue(r.drivers.isEmpty())
    }

    @Test
    fun `tired check-ins do not count towards the baseline`() {
        val tiredDays = List(6) { session(checkIn = drained) }
        assertEquals(null, Baseline.build(tiredDays))
    }

    @Test
    fun `normal run and good sleep reads fresh`() {
        val r = ReadinessEstimator.estimate(session(), history)
        assertTrue(r.baselineReady)
        assertEquals(ReadinessLevel.FRESH, r.level)
    }

    @Test
    fun `slower cadence, wobblier rhythm and poor sleep reads fatigued`() {
        val today = session(cadence = 162.0, variability = 5.0, lean = 11.0, score = 70, asym = 7.0, checkIn = CheckIn(2, 4, 2))
        val r = ReadinessEstimator.estimate(today, history)
        assertEquals(ReadinessLevel.FATIGUED, r.level)
        assertTrue(r.drivers.any { it.signal == FatigueSignal.CADENCE })
        assertTrue(r.drivers.any { it.signal == FatigueSignal.RHYTHM })
    }

    @Test
    fun `small wobble is not called fatigue`() {
        val r = ReadinessEstimator.estimate(session(cadence = 170.5, variability = 2.3, score = 84), history)
        assertEquals(ReadinessLevel.FRESH, r.level)
        assertTrue(r.drivers.isEmpty(), "drivers ${r.drivers}")
    }

    @Test
    fun `better than usual is not fatigue`() {
        val r = ReadinessEstimator.estimate(session(cadence = 180.0, variability = 1.0, score = 95), history)
        assertEquals(ReadinessLevel.FRESH, r.level)
    }
}
