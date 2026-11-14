package com.santhosh.futdata.ui.model

data class MatchUiModel(
    val id: Long,
    val homeTeam: String,
    val awayTeam: String,
    val homeScore: Int,
    val awayScore: Int,
    val dateLabel: String,
    val source: String
)

data class PlayerUiModel(
    val id: Long,
    val name: String,
    val team: String,
    val shots: Int,
    val goals: Int,
    val totalXg: Double
)

/** One row of the Team stats card: a label plus each team's display value and share of the bar. */
data class TeamStatRow(
    val label: String,
    val homeValue: String,
    val awayValue: String,
    /** Home team's share of this row's underlying metric, in [0, 1]; the rest is the away team's share. */
    val homeFraction: Float
)

sealed interface TeamStatsUiModel {
    /** The match was logged manually, so there's no StatsBomb event data to compute stats from. */
    data object ManualMatch : TeamStatsUiModel

    /** A StatsBomb match imported before the events table existed, so it has no event data (yet). */
    data object NoEventData : TeamStatsUiModel

    data class Available(val rows: List<TeamStatRow>) : TeamStatsUiModel
}
