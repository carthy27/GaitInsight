package com.gaitinsight.core

import kotlin.math.sqrt

/** Small signal-processing helpers for landmark time series. */
object Signal {

    /**
     * Fills NaN gaps by linear interpolation between the nearest valid samples.
     * Leading and trailing gaps copy the nearest valid value. Returns null if every value is NaN.
     */
    fun interpolateGaps(values: DoubleArray): DoubleArray? {
        val firstValid = values.indexOfFirst { !it.isNaN() }
        if (firstValid < 0) return null
        val out = values.copyOf()
        var last = firstValid
        for (i in 0 until firstValid) out[i] = values[firstValid]
        for (i in firstValid + 1 until out.size) {
            if (!values[i].isNaN()) {
                val gap = i - last
                if (gap > 1) {
                    for (j in 1 until gap) {
                        val t = j.toDouble() / gap
                        out[last + j] = values[last] * (1 - t) + values[i] * t
                    }
                }
                last = i
            }
        }
        for (i in last + 1 until out.size) out[i] = values[last]
        return out
    }

    /** Centred moving average. Window is forced odd; edges use the samples available. */
    fun movingAverage(values: DoubleArray, window: Int): DoubleArray {
        val half = maxOf(window, 1) / 2
        return DoubleArray(values.size) { i ->
            val from = maxOf(0, i - half)
            val to = minOf(values.size - 1, i + half)
            var sum = 0.0
            for (j in from..to) sum += values[j]
            sum / (to - from + 1)
        }
    }

    /**
     * Finds peaks (local maxima) at least [minDistance] samples apart whose
     * prominence is at least [minProminence]. When two candidates are too close, the higher one wins.
     */
    fun findPeaks(values: DoubleArray, minDistance: Int, minProminence: Double): List<Int> {
        if (values.size < 3) return emptyList()
        val candidates = (1 until values.size - 1).filter {
            values[it] >= values[it - 1] && values[it] > values[it + 1]
        }
        // Highest first, then drop any candidate too close to an already kept one.
        val kept = mutableListOf<Int>()
        for (c in candidates.sortedByDescending { values[it] }) {
            if (kept.none { kotlin.math.abs(it - c) < minDistance }) kept += c
        }
        kept.sort()
        return kept.filter { prominence(values, it) >= minProminence }
    }

    /** Peak prominence: height above the higher of the two lowest points on either side before a taller sample. */
    fun prominence(values: DoubleArray, peak: Int): Double {
        val h = values[peak]
        var leftMin = h
        var i = peak - 1
        while (i >= 0 && values[i] <= h) { leftMin = minOf(leftMin, values[i]); i-- }
        var rightMin = h
        i = peak + 1
        while (i < values.size && values[i] <= h) { rightMin = minOf(rightMin, values[i]); i++ }
        return h - maxOf(leftMin, rightMin)
    }

    /**
     * Offset (in samples, -0.5..0.5) of the true top of a peak at [i], from a parabola
     * through it and its two neighbours.
     */
    fun subSampleOffset(values: DoubleArray, i: Int): Double {
        if (i <= 0 || i >= values.size - 1) return 0.0
        val a = values[i - 1]; val b = values[i]; val c = values[i + 1]
        val denom = a - 2 * b + c
        if (denom == 0.0) return 0.0
        return (0.5 * (a - c) / denom).coerceIn(-0.5, 0.5)
    }

    fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val s = values.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2
    }

    fun mean(values: List<Double>): Double? = if (values.isEmpty()) null else values.average()

    fun std(values: List<Double>): Double? {
        if (values.size < 2) return null
        val m = values.average()
        return sqrt(values.sumOf { (it - m) * (it - m) } / values.size)
    }
}
