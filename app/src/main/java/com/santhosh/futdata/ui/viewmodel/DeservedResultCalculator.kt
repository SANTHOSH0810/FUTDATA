package com.santhosh.futdata.ui.viewmodel

import android.util.Log
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.ui.model.DeservedResultUiModel
import java.util.Random

private const val TAG = "DeservedResultCalculator"
private const val SIMULATION_TRIALS = 10_000
private const val SIMULATION_SEED = 42L
private const val SURPRISE_THRESHOLD_PCT = 25.0

/**
 * Monte Carlo "deserved result": treats each shot as an independent Bernoulli(myXg) trial,
 * runs SIMULATION_TRIALS simulated matches with a fixed seed, and tallies how often each
 * side would have won or drawn based on chance quality alone.
 */
fun computeDeservedResult(homeTeam: String, awayTeam: String, shots: List<Shot>): DeservedResultUiModel {
    val scorable = shots.mapNotNull { shot ->
        val p = shot.myXg
        if (p == null) {
            Log.w(TAG, "Shot ${shot.id} has no myXg; excluding it from the deserved-result simulation.")
            null
        } else {
            shot.team to p.toDouble()
        }
    }

    if (scorable.isEmpty()) return DeservedResultUiModel.NoShots

    val random = Random(SIMULATION_SEED)
    var homeWins = 0
    var draws = 0
    var awayWins = 0
    repeat(SIMULATION_TRIALS) {
        var homeGoals = 0
        var awayGoals = 0
        for ((team, p) in scorable) {
            if (random.nextDouble() < p) {
                if (team == homeTeam) homeGoals++ else awayGoals++
            }
        }
        when {
            homeGoals > awayGoals -> homeWins++
            homeGoals < awayGoals -> awayWins++
            else -> draws++
        }
    }

    val homeWinPct = homeWins * 100.0 / SIMULATION_TRIALS
    val drawPct = draws * 100.0 / SIMULATION_TRIALS
    val awayWinPct = awayWins * 100.0 / SIMULATION_TRIALS
    val homeExpectedPoints = 3 * (homeWinPct / 100.0) + (drawPct / 100.0)
    val awayExpectedPoints = 3 * (awayWinPct / 100.0) + (drawPct / 100.0)

    val actualHomeGoals = shots.count { it.isGoal && it.team == homeTeam }
    val actualAwayGoals = shots.count { it.isGoal && it.team == awayTeam }

    return DeservedResultUiModel.Available(
        homeTeam = homeTeam,
        awayTeam = awayTeam,
        homeWinPct = homeWinPct,
        drawPct = drawPct,
        awayWinPct = awayWinPct,
        homeExpectedPoints = homeExpectedPoints,
        awayExpectedPoints = awayExpectedPoints,
        sentence = deservedResultSentence(
            homeTeam, awayTeam,
            actualHomeGoals, actualAwayGoals,
            homeWinPct, drawPct, awayWinPct
        )
    )
}

private fun deservedResultSentence(
    homeTeam: String,
    awayTeam: String,
    actualHomeGoals: Int,
    actualAwayGoals: Int,
    homeWinPct: Double,
    drawPct: Double,
    awayWinPct: Double
): String {
    fun pct(value: Double) = "%.0f".format(value)

    return when {
        actualHomeGoals > actualAwayGoals -> if (homeWinPct < SURPRISE_THRESHOLD_PCT) {
            "$homeTeam won, but would have won only ${pct(homeWinPct)}% of the time based on chance quality: a lucky result."
        } else {
            "Based on chance quality, $homeTeam would win this match ${pct(homeWinPct)}% of the time."
        }
        actualHomeGoals < actualAwayGoals -> if (awayWinPct < SURPRISE_THRESHOLD_PCT) {
            "$awayTeam won, but would have won only ${pct(awayWinPct)}% of the time based on chance quality: a lucky result."
        } else {
            "Based on chance quality, $awayTeam would win this match ${pct(awayWinPct)}% of the time."
        }
        else -> if (drawPct < SURPRISE_THRESHOLD_PCT) {
            val luckyTeam = if (homeWinPct <= awayWinPct) homeTeam else awayTeam
            "The match ended in a draw, which would have happened only ${pct(drawPct)}% of the time based on chance quality: a lucky draw for $luckyTeam."
        } else {
            "Based on chance quality, this match would end in a draw ${pct(drawPct)}% of the time."
        }
    }
}
