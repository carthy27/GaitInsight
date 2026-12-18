package com.gaitinsight.app

import com.gaitinsight.app.data.CheckResult
import com.gaitinsight.app.data.DailyCheck
import com.gaitinsight.app.data.SessionRecord
import com.gaitinsight.core.CheckIn
import com.gaitinsight.core.Landmark
import com.gaitinsight.core.PoseFrame
import com.gaitinsight.core.ReadinessLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class DailyCheckTest {

    /** Simple side-on runner: hips bob once per step, feet swing in front and behind. */
    private fun runner(cadence: Double, seconds: Double = 20.0, fps: Double = 30.0): List<PoseFrame> {
        val stepSec = 60.0 / cadence
        return (0..(seconds * fps).toInt()).map { i ->
            val t = i / fps
            val phase = 2 * PI * t / stepSec
            val hipY = 0.35 + 0.015 * cos(phase)
            val swing = sin(phase / 2)
            val pts = MutableList(33) { Landmark(0.5f, 0.2f) }
            fun put(idx: Int, x: Double, y: Double) { pts[idx] = Landmark(x.toFloat(), y.toFloat()) }
            put(11, 0.52, hipY - 0.2); put(12, 0.52, hipY - 0.2)
            put(23, 0.5, hipY); put(24, 0.5, hipY)
            // Left and right legs are half a stride apart; the lower foot is the one on the ground.
            for ((k, sign) in listOf(25 to 1.0, 26 to -1.0)) {
                val ax = 0.5 + 0.06 * swing * sign
                val ay = 0.7 - 0.02 * (1 + sign * cos(phase)) / 2 * (if (sign > 0) 1 else 1)
                put(k, (0.5 + ax) / 2 + 0.02, (hipY + ay) / 2)
                put(k + 2, ax, ay)
                put(k + 4, ax - 0.01, ay + 0.01)
                put(k + 6, ax + 0.04, ay + 0.01)
            }
            PoseFrame((t * 1000).toLong(), pts)
        }
    }

    @Test
    fun `empty video asks to retry`() {
        val frames = (0..300).map { PoseFrame(it * 33L, emptyList()) }
        val r = DailyCheck().run(frames, 640, 360, CheckIn(4, 2, 4), emptyList(), 0L)
        assertTrue(r is CheckResult.Retry)
    }

    @Test
    fun `a run produces a saved record`() {
        val r = DailyCheck().run(runner(170.0), 640, 360, CheckIn(4, 2, 4), emptyList(), 1234L)
        assertTrue("got $r", r is CheckResult.Done)
        val outcome = (r as CheckResult.Done).outcome
        assertEquals(170.0, outcome.record.summary.cadenceSpm, 3.0)
        assertFalse(outcome.readiness.baselineReady)
        assertTrue(outcome.suggestions.isNotEmpty())
    }

    @Test
    fun `record survives a save and load`() {
        val outcome = (DailyCheck().run(runner(165.0), 640, 360, CheckIn(2, 4, 2), emptyList(), 99L) as CheckResult.Done).outcome
        val back = SessionRecord.fromJson(org.json.JSONObject(outcome.record.toJson().toString()))
        assertEquals(outcome.record, back)
        assertTrue(back.readiness in ReadinessLevel.entries)
    }
}
