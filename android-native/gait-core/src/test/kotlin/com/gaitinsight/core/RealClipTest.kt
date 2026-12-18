package com.gaitinsight.core

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import kotlin.test.Test

/**
 * Runs the analyser on poses extracted from a real video (see tools/extract_poses.py).
 * Skipped unless GAIT_CLIP points to the CSV, so the normal test run stays self-contained:
 *   GAIT_CLIP=poses.csv ./gradlew :gait-core:test --tests '*RealClipTest*' -i
 */
class RealClipTest {
    @Test
    fun `analyse real clip`() {
        val path = System.getenv("GAIT_CLIP")
        assumeTrue(path != null && File(path).exists(), "GAIT_CLIP not set")
        val (frames, w, h) = PoseCsv.read(File(path!!))
        val result = GaitAnalyzer().analyze(frames, w, h)
        println("RESULT: $result")
        if (result is AnalysisResult.Success) println("FORM: ${FormScoreCalculator().score(result.metrics)}")
    }
}

/** First line "width,height"; then one line per frame: timestampMs followed by 33 x (x,y,z,visibility), or nothing if no person. */
object PoseCsv {
    fun read(file: File): Triple<List<PoseFrame>, Int, Int> {
        val lines = file.readLines().filter { it.isNotBlank() }
        val (w, h) = lines.first().split(",").map { it.trim().toInt() }
        val frames = lines.drop(1).map { line ->
            val v = line.split(",")
            val lms = v.drop(1).map { it.toFloat() }.chunked(4).map { Landmark(it[0], it[1], it[2], it[3]) }
            PoseFrame(v[0].toLong(), lms)
        }
        return Triple(frames, w, h)
    }
}
