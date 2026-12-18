package com.gaitinsight.core

import kotlin.test.Test
import kotlin.test.assertEquals

class GeometryTest {
    @Test
    fun `straight leg is 180 degrees and zero flexion`() {
        val hip = Point(0.0, 0.0); val knee = Point(0.0, 100.0); val ankle = Point(0.0, 200.0)
        assertEquals(180.0, Geometry.angleAt(hip, knee, ankle), 1e-4)
        assertEquals(0.0, Geometry.kneeFlexion(hip, knee, ankle), 1e-4)
    }

    @Test
    fun `right angle is 90 degrees`() {
        assertEquals(90.0, Geometry.angleAt(Point(0.0, 0.0), Point(0.0, 100.0), Point(100.0, 100.0)), 1e-6)
    }

    /** Expected values come from angle_between() in gaitinsight_phase1.py run on the same points. */
    @Test
    fun `matches the Python angle_between`() {
        val cases = listOf(
            Triple(Point(960.0, 300.0), Point(980.0, 500.0), Point(940.0, 700.0)) to 162.9794743884345,
            Triple(Point(512.0, 210.0), Point(600.0, 420.0), Point(480.0, 600.0)) to 123.57392759143104,
            Triple(Point(100.0, 100.0), Point(150.0, 260.0), Point(300.0, 330.0)) to 132.3709181143425,
            Triple(Point(700.0, 400.0), Point(705.0, 610.0), Point(710.0, 820.0)) to 179.99996144760544,
        )
        for ((p, expected) in cases) {
            assertEquals(expected, Geometry.angleAt(p.first, p.second, p.third), 1e-3)
        }
    }

    @Test
    fun `trunk lean is positive when leaning the way you run`() {
        val hip = Point(500.0, 500.0)
        val forwardRight = Point(500.0 + 50.0, 200.0)
        assertEquals(9.46, Geometry.trunkLean(forwardRight, hip, direction = 1), 0.01)
        assertEquals(-9.46, Geometry.trunkLean(forwardRight, hip, direction = -1), 0.01)
    }

    @Test
    fun `symmetry index`() {
        assertEquals(0.0, Geometry.symmetryIndex(0.35, 0.35), 1e-9)
        assertEquals(10.0, Geometry.symmetryIndex(0.3675, 0.3325), 1e-6)
        assertEquals(0.0, Geometry.symmetryIndex(0.0, 0.0), 1e-9)
    }
}
