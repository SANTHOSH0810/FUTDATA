package com.santhosh.futdata.ui.viewmodel

import com.santhosh.futdata.data.local.Event
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.ui.model.DeservedResultUiModel
import com.santhosh.futdata.ui.model.MatchSummaryUiModel
import com.santhosh.futdata.ui.model.MatchUiModel

private const val MAX_SENTENCES = 5
private const val CHANCE_QUALITY_RATIO_THRESHOLD = 1.5
private const val BOX_X_MIN = 102f
private const val BOX_Y_MIN = 18f
private const val BOX_Y_MAX = 62f
private const val OUTSIDE_BOX_SHARE_NOTABLE_MIN = 0.35
private const val DIRECT_SET_PIECE_SHARE_NOTABLE_MIN = 0.25
private const val POSSESSION_DOMINANCE_MIN_PCT = 60.0
private val DIRECT_SET_PIECE_SHOT_TYPES = setOf("Free Kick", "Corner")

/**
 * Picks the most notable sentences for the Match summary card, most important first, from
 * results the app already computes elsewhere (deserved result, luck, xA). Kept separate from
 * the ViewModel so it can be unit tested with plain fake matches/shots/events.
 */
object MatchSummarySelector {

    fun select(match: MatchUiModel, shots: List<Shot>, events: List<Event>): MatchSummaryUiModel {
        if (shots.isEmpty()) return MatchSummaryUiModel.NoShots

        val candidates = mutableListOf<String?>()
        candidates += deservedResultSentence(match, shots)
        candidates += chanceQualitySentence(match, shots)
        candidates += bestChanceSentence(shots)
        candidates += luckSentences(match, shots)
        candidates += chanceOriginSentences(match, shots)
        if (events.isNotEmpty()) {
            candidates += possessionDominanceSentence(match, events)
            candidates += topChanceCreatorSentence(shots, events)
        }

        return MatchSummaryUiModel.Available(candidates.filterNotNull().take(MAX_SENTENCES))
    }

    private fun deservedResultSentence(match: MatchUiModel, shots: List<Shot>): String? {
        val result = computeDeservedResult(match.homeTeam, match.awayTeam, shots)
        return (result as? DeservedResultUiModel.Available)?.sentence
    }

    private fun teamXg(shots: List<Shot>, team: String): Double =
        shots.filter { it.team == team }.sumOf { (it.myXg ?: 0f).toDouble() }

    private fun chanceQualitySentence(match: MatchUiModel, shots: List<Shot>): String? {
        val homeXg = teamXg(shots, match.homeTeam)
        val awayXg = teamXg(shots, match.awayTeam)

        return when {
            homeXg <= 0.0 && awayXg <= 0.0 -> null
            homeXg <= 0.0 -> "${match.homeTeam} created no chances of note."
            awayXg <= 0.0 -> "${match.awayTeam} created no chances of note."
            else -> {
                val (biggerTeam, ratio) = if (homeXg >= awayXg) {
                    match.homeTeam to homeXg / awayXg
                } else {
                    match.awayTeam to awayXg / homeXg
                }
                if (ratio >= CHANCE_QUALITY_RATIO_THRESHOLD) {
                    "$biggerTeam created %.1f times more chance quality.".format(ratio)
                } else {
                    null
                }
            }
        }
    }

    private fun bestChanceSentence(shots: List<Shot>): String? {
        val best = shots.filter { it.myXg != null }.maxByOrNull { it.myXg!! } ?: return null
        val pct = "%.0f".format(best.myXg!! * 100)
        val outcome = if (best.isGoal) "scored" else "missed"
        return "${best.playerName}'s ${best.minute}' effort for ${best.team} was the best chance of the match at $pct% xG, and it was $outcome."
    }

    private fun luckSentences(match: MatchUiModel, shots: List<Shot>): List<String> =
        listOf(match.homeTeam, match.awayTeam).mapNotNull { team ->
            val scored = shots.filter { it.team == team && it.myXg != null }
            val sentence = GoalProbabilityCalculator.assess(
                xgs = scored.map { it.myXg!!.toDouble() },
                actualGoals = scored.count { it.isGoal }
            ).sentence
            if (sentence.startsWith("In line with expectations")) null else "$team: $sentence"
        }

    private fun chanceOriginSentences(match: MatchUiModel, shots: List<Shot>): List<String> =
        listOf(match.homeTeam, match.awayTeam).flatMap { team -> chanceOriginSentencesForTeam(team, shots) }

    private fun chanceOriginSentencesForTeam(team: String, shots: List<Shot>): List<String> {
        val teamShots = shots.filter { it.team == team }
        val totalXg = teamShots.sumOf { (it.myXg ?: 0f).toDouble() }
        if (totalXg <= 0.0) return emptyList()

        val boxXg = teamShots.filter { isInsideBox(it) }.sumOf { (it.myXg ?: 0f).toDouble() }
        val outsideBoxShare = 1.0 - (boxXg / totalXg)

        val setPieceXg = teamShots.filter { it.shotType in DIRECT_SET_PIECE_SHOT_TYPES }
            .sumOf { (it.myXg ?: 0f).toDouble() }
        val setPieceShare = setPieceXg / totalXg

        val sentences = mutableListOf<String>()
        if (outsideBoxShare >= OUTSIDE_BOX_SHARE_NOTABLE_MIN) {
            sentences += "$team created %.0f%% of their chance quality from outside the box.".format(outsideBoxShare * 100)
        }
        if (setPieceShare >= DIRECT_SET_PIECE_SHARE_NOTABLE_MIN) {
            sentences += "$team created %.0f%% of their chance quality from direct free kicks and corners.".format(setPieceShare * 100)
        }
        return sentences
    }

    private fun isInsideBox(shot: Shot): Boolean =
        shot.x >= BOX_X_MIN && shot.y in BOX_Y_MIN..BOX_Y_MAX

    private fun possessionDominanceSentence(match: MatchUiModel, events: List<Event>): String? {
        val homePasses = events.count { it.team == match.homeTeam && it.type == "Pass" }
        val awayPasses = events.count { it.team == match.awayTeam && it.type == "Pass" }
        val totalPasses = homePasses + awayPasses
        if (totalPasses <= 0) return null

        val homePossessionPct = homePasses * 100.0 / totalPasses
        val (dominant, other, dominantPct) = when {
            homePossessionPct >= POSSESSION_DOMINANCE_MIN_PCT -> Triple(match.homeTeam, match.awayTeam, homePossessionPct)
            100.0 - homePossessionPct >= POSSESSION_DOMINANCE_MIN_PCT -> Triple(match.awayTeam, match.homeTeam, 100.0 - homePossessionPct)
            else -> return null
        }

        fun accuracyFor(team: String): Double {
            val attempted = events.count { it.team == team && it.type == "Pass" }
            val completed = events.count { it.team == team && it.type == "Pass" && it.outcome == "Complete" }
            return if (attempted <= 0) 0.0 else completed * 100.0 / attempted
        }

        val dominantAccuracy = accuracyFor(dominant)
        val otherAccuracy = accuracyFor(other)
        return "$dominant dominated possession with %.0f%% and completed %.0f%% of their passes (vs %.0f%% for $other)."
            .format(dominantPct, dominantAccuracy, otherAccuracy)
    }

    private fun topChanceCreatorSentence(shots: List<Shot>, events: List<Event>): String? {
        val shotsByKeyPass = shots.filter { it.keyPassId != null }.groupBy { it.keyPassId }

        val xaByPlayer = events
            .filter { it.type == "Pass" && (it.isShotAssist || it.isGoalAssist) }
            .groupBy { it.playerName }
            .mapValues { (_, keyPassEvents) ->
                keyPassEvents.sumOf { event ->
                    shotsByKeyPass[event.statsbombEventId]?.sumOf { (it.myXg ?: 0f).toDouble() } ?: 0.0
                }
            }

        val top = xaByPlayer.entries.filter { it.value > 0.0 }.maxByOrNull { it.value } ?: return null
        return "${top.key} created the most chance quality from passes, with %.2f xA.".format(top.value)
    }
}
