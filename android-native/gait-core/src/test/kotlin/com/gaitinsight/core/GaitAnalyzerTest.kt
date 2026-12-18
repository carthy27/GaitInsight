package com.gaitinsight.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class GaitAnalyzerTest {
    private val analyzer = GaitAnalyzer()

    private fun analyze(r: SyntheticRunner): GaitMetrics {
        val result = analyzer.analyze(r.frames(), r.imageWidth, r.imageHeight)
        return assertIs<AnalysisResult.Success>(result, "expected success, got $result").metrics
    }

    @Test
    fun `recovers cadence, bounce and lean`() {
        for (cadence in listOf(150.0, 170.0, 185.0)) {
            val m = analyze(SyntheticRunner(cadenceSpm = cadence))
            assertEquals(cadence, m.cadenceSpm, 2.0, "cadence")
            assertEquals(8.0, m.verticalOscillationPct, 1.0, "bounce")
            assertEquals(6.0, m.trunkLeanDeg, 1.0, "lean")
            assertEquals(cadence * 20 / 60, m.stepCount.toDouble(), 3.0, "steps")
            assertTrue(m.stepTimeVariabilityPct < 3.0, "variability ${m.stepTimeVariabilityPct}")
        }
    }

    @Test
    fun `symmetrical runner shows no asymmetry`() {
        val m = analyze(SyntheticRunner())
        assertTrue(assertNotNull(m.stepTimeAsymmetryPct) < 2.0, "step asymmetry ${m.stepTimeAsymmetryPct}")
        assertTrue(assertNotNull(m.kneeFlexionAsymmetryPct) < 5.0, "knee asymmetry ${m.kneeFlexionAsymmetryPct}")
    }

    @Test
    fun `detects step time asymmetry`() {
        val m = analyze(SyntheticRunner(stepAsymmetryPct = 8.0))
        assertEquals(8.0, assertNotNull(m.stepTimeAsymmetryPct), 2.0)
    }

    @Test
    fun `works running either direction`() {
        val m = analyze(SyntheticRunner(direction = -1))
        assertEquals(-1, m.direction)
        assertEquals(6.0, m.trunkLeanDeg, 1.0)
        assertEquals(170.0, m.cadenceSpm, 2.0)
    }

    @Test
    fun `results do not depend on camera distance`() {
        val near = analyze(SyntheticRunner(legLengthPx = 450.0))
        val far = analyze(SyntheticRunner(legLengthPx = 180.0))
        assertEquals(near.verticalOscillationPct, far.verticalOscillationPct, 0.8)
        assertEquals(near.cadenceSpm, far.cadenceSpm, 1.0)
    }

    @Test
    fun `measures overstride`() {
        val m = analyze(SyntheticRunner(overstridePct = 30.0))
        assertEquals(30.0, assertNotNull(m.left.overstridePct), 6.0)
        assertEquals(30.0, assertNotNull(m.right.overstridePct), 6.0)
    }

    @Test
    fun `classifies foot strike`() {
        assertEquals(FootStrike.HEEL, analyze(SyntheticRunner(heelStrike = true)).left.dominantFootStrike)
        assertEquals(FootStrike.MIDFOOT, analyze(SyntheticRunner(heelStrike = false)).left.dominantFootStrike)
    }

    @Test
    fun `copes with landmark jitter`() {
        val m = analyze(SyntheticRunner(noisePx = 3.0))
        assertEquals(170.0, m.cadenceSpm, 3.0)
        assertEquals(8.0, m.verticalOscillationPct, 1.5)
    }

    @Test
    fun `no person in the video`() {
        val frames = (0..300).map { PoseFrame(it * 33L, emptyList()) }
        assertEquals(AnalysisResult.NotEnoughData(AnalysisResult.Reason.NO_PERSON), analyzer.analyze(frames, 1920, 1080))
    }

    @Test
    fun `legs hidden`() {
        val r = SyntheticRunner()
        val frames = r.frames().map { f ->
            PoseFrame(f.timestampMs, f.landmarks.mapIndexed { i, lm -> if (i == PoseIndex.LEFT_ANKLE) lm.copy(visibility = 0.1f) else lm })
        }
        assertEquals(AnalysisResult.NotEnoughData(AnalysisResult.Reason.BODY_NOT_VISIBLE), analyzer.analyze(frames, 1920, 1080))
    }

    @Test
    fun `clip too short`() {
        val r = SyntheticRunner(durationSec = 2.0)
        assertEquals(AnalysisResult.NotEnoughData(AnalysisResult.Reason.TOO_SHORT), analyzer.analyze(r.frames(), 1920, 1080))
    }

    @Test
    fun `standing still has no steps`() {
        val still = SyntheticRunner().frames().first()
        val frames = (0..300).map { PoseFrame(it * 33L, still.landmarks) }
        assertEquals(AnalysisResult.NotEnoughData(AnalysisResult.Reason.TOO_FEW_STEPS), analyzer.analyze(frames, 1920, 1080))
    }
}

class ViewSelectionTest {
    private val analyzer = GaitAnalyzer()

    /** Spreads shoulders and hips apart, as when the runner faces towards or away from the camera. */
    private fun facingCamera(f: PoseFrame): PoseFrame = PoseFrame(
        f.timestampMs,
        f.landmarks.mapIndexed { i, lm ->
            when (i) {
                PoseIndex.LEFT_SHOULDER, PoseIndex.LEFT_HIP -> lm.copy(x = lm.x - 0.04f)
                PoseIndex.RIGHT_SHOULDER, PoseIndex.RIGHT_HIP -> lm.copy(x = lm.x + 0.04f)
                else -> lm
            }
        },
    )

    @Test
    fun `runner filmed from behind is asked to film side-on`() {
        val r = SyntheticRunner()
        val frames = r.frames().map(::facingCamera)
        assertEquals(AnalysisResult.NotEnoughData(AnalysisResult.Reason.NOT_SIDE_ON), analyzer.analyze(frames, r.imageWidth, r.imageHeight))
    }

    @Test
    fun `uses the side-on part of a clip that starts from behind`() {
        val r = SyntheticRunner(cadenceSpm = 176.0, durationSec = 20.0)
        val frames = r.frames().mapIndexed { i, f -> if (i < 150) facingCamera(f) else f }
        val m = (analyzer.analyze(frames, r.imageWidth, r.imageHeight) as AnalysisResult.Success).metrics
        assertEquals(176.0, m.cadenceSpm, 2.0)
        assertEquals(15.0, m.durationSec, 0.5)
    }

    @Test
    fun `feet leaving the picture splits the clip`() {
        val r = SyntheticRunner(durationSec = 20.0)
        val frames = r.frames().mapIndexed { i, f ->
            if (i in 300..330) PoseFrame(f.timestampMs, f.landmarks.mapIndexed { k, lm -> if (k == PoseIndex.LEFT_ANKLE) lm.copy(y = 1.1f) else lm })
            else f
        }
        val m = (analyzer.analyze(frames, r.imageWidth, r.imageHeight) as AnalysisResult.Success).metrics
        assertEquals(170.0, m.cadenceSpm, 2.0)
        assertTrue(m.durationSec < 10.5, "used ${m.durationSec}s")
    }
}
