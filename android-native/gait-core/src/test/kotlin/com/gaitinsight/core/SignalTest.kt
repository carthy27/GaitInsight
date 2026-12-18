package com.gaitinsight.core

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SignalTest {
    @Test
    fun `interpolates gaps and edges`() {
        val out = Signal.interpolateGaps(doubleArrayOf(Double.NaN, 1.0, Double.NaN, Double.NaN, 4.0, Double.NaN))!!
        assertContentEquals(doubleArrayOf(1.0, 1.0, 2.0, 3.0, 4.0, 4.0), out)
    }

    @Test
    fun `all missing gives null`() {
        assertNull(Signal.interpolateGaps(doubleArrayOf(Double.NaN, Double.NaN)))
    }

    @Test
    fun `finds one peak per cycle of a sine`() {
        val x = DoubleArray(300) { sin(2 * PI * it / 30.0) }
        assertEquals(10, Signal.findPeaks(x, minDistance = 10, minProminence = 0.5).size)
    }

    @Test
    fun `ignores small wiggles`() {
        val x = DoubleArray(300) { sin(2 * PI * it / 30.0) + 0.05 * sin(2 * PI * it / 3.0) }
        assertEquals(10, Signal.findPeaks(x, minDistance = 10, minProminence = 0.5).size)
    }

    @Test
    fun `median and std`() {
        assertEquals(2.5, Signal.median(listOf(4.0, 1.0, 3.0, 2.0)))
        assertEquals(1.0, Signal.std(listOf(1.0, 3.0))!!, 1e-9)
    }
}
