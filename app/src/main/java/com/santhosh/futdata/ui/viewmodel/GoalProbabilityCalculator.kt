package com.santhosh.futdata.ui.viewmodel

/**
 * Exact "luck vs skill" check: treats each shot as an independent Bernoulli(xG) trial and
 * computes the exact probability distribution of the number of goals with dynamic programming
 * (no simulation), then compares the actual goal count against it.
 */
object GoalProbabilityCalculator {

    private const val SURPRISE_THRESHOLD = 0.10
    private const val SMALL_SAMPLE_SHOTS = 5

    data class Assessment(
        /** P(goals >= actual): how likely it was to score this many or more. */
        val probAtLeastActual: Double,
        /** P(goals <= actual): how likely it was to score this few or fewer. */
        val probAtMostActual: Double,
        val sentence: String
    )

    /** Index k of the result is P(exactly k goals) from the given per-shot xG values. */
    fun goalDistribution(xgs: List<Double>): DoubleArray {
        var dist = doubleArrayOf(1.0)
        for (p in xgs) {
            val next = DoubleArray(dist.size + 1)
            for (k in dist.indices) {
                next[k] += dist[k] * (1 - p)
                next[k + 1] += dist[k] * p
            }
            dist = next
        }
        return dist
    }

    fun assess(xgs: List<Double>, actualGoals: Int): Assessment {
        val dist = goalDistribution(xgs)
        val atLeast = dist.indices.filter { it >= actualGoals }.sumOf { dist[it] }.coerceIn(0.0, 1.0)
        val atMost = dist.indices.filter { it <= actualGoals }.sumOf { dist[it] }.coerceIn(0.0, 1.0)

        val main = when {
            atLeast < SURPRISE_THRESHOLD ->
                "Scored more than expected. Only ${pct(atLeast)}% chance of scoring this many from these chances."
            atMost < SURPRISE_THRESHOLD ->
                "Scored fewer than expected. Only ${pct(atMost)}% chance of scoring this few from these chances."
            else -> "In line with expectations from these chances."
        }
        val sentence = if (xgs.size < SMALL_SAMPLE_SHOTS) "$main Small sample: treat with caution." else main

        return Assessment(atLeast, atMost, sentence)
    }

    /** One decimal below 10% so a value like 9.6% never displays as "10%"; whole numbers otherwise. */
    private fun pct(probability: Double): String {
        val percent = probability * 100
        return if (percent < 10) "%.1f".format(percent) else "%.0f".format(percent)
    }
}
