package com.santhosh.futdata.ui.viewmodel

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class GoalProbabilityCalculatorTest {

    @Test
    fun `two 0point5 xG shots give exactly 0point25, 0point5, 0point25`() {
        val dist = GoalProbabilityCalculator.goalDistribution(listOf(0.5, 0.5))
        assertArrayEquals(doubleArrayOf(0.25, 0.5, 0.25), dist, 0.0)
    }

    @Test
    fun `distribution sums to 1`() {
        val dist = GoalProbabilityCalculator.goalDistribution(listOf(0.05, 0.12, 0.3, 0.76, 0.08, 0.41))
        assertEquals(1.0, dist.sum(), 1e-12)
    }

    @Test
    fun `scoring well above xG says more than expected`() {
        // Six 0.05 shots, 3 goals: P(>=3) is about 0.2%.
        val result = GoalProbabilityCalculator.assess(List(6) { 0.05 }, actualGoals = 3)
        assertEquals(
            "Scored more than expected. Only 0.2% chance of scoring this many from these chances.",
            result.sentence
        )
    }

    @Test
    fun `scoring well below xG says fewer than expected`() {
        // Six 0.5 shots, 0 goals: P(<=0) = 1/64 = 1.5625%.
        val result = GoalProbabilityCalculator.assess(List(6) { 0.5 }, actualGoals = 0)
        assertEquals(1.0 / 64, result.probAtMostActual, 1e-12)
        assertEquals(
            "Scored fewer than expected. Only 1.6% chance of scoring this few from these chances.",
            result.sentence
        )
    }

    @Test
    fun `typical result is in line, with small-sample note under 5 shots`() {
        val result = GoalProbabilityCalculator.assess(listOf(0.5, 0.5), actualGoals = 1)
        assertEquals(0.75, result.probAtLeastActual, 0.0)
        assertEquals(0.75, result.probAtMostActual, 0.0)
        assertEquals("In line with expectations from these chances. Small sample: treat with caution.", result.sentence)
    }

    @Test
    fun `no small-sample note at 5 shots`() {
        val result = GoalProbabilityCalculator.assess(List(5) { 0.2 }, actualGoals = 1)
        assertEquals("In line with expectations from these chances.", result.sentence)
    }
}
