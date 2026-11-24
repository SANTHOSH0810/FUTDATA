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
    val totalXg: Double,
    val keyPasses: Int = 0,
    val assists: Int = 0,
    val totalXa: Double = 0.0,
    /** True iff every match this player appears in is manually logged (no StatsBomb event data). */
    val isManualOnly: Boolean = false
)

/** One pass that created a shot: start/end pitch coordinates, and whether that shot was a goal. */
data class KeyPassArrow(
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val ledToGoal: Boolean
)

/** One row of a stat-comparison card: a label plus each team's display value and bar fill(s). */
sealed interface TeamStatRow {
    val label: String
    val homeValue: String
    val awayValue: String

    /** A single bar split between the two teams: home's share, in [0, 1]; the rest is away's share. */
    data class SplitBar(
        override val label: String,
        override val homeValue: String,
        override val awayValue: String,
        val homeFraction: Float
    ) : TeamStatRow

    /** Two independent bars, each filled to its own team's share of 100%, e.g. a percentage stat. */
    data class DualBar(
        override val label: String,
        override val homeValue: String,
        override val awayValue: String,
        val homeFraction: Float,
        val awayFraction: Float
    ) : TeamStatRow
}

sealed interface TeamStatsUiModel {
    /** The match was logged manually, so there's no StatsBomb event data to compute stats from. */
    data object ManualMatch : TeamStatsUiModel

    /** A StatsBomb match imported before the events table existed, so it has no event data (yet). */
    data object NoEventData : TeamStatsUiModel

    data class Available(val rows: List<TeamStatRow>) : TeamStatsUiModel
}

/** One player node in a pass network: their average involvement position and how involved they were. */
data class PassNetworkNode(
    val rank: Int,
    val playerName: String,
    val x: Float,
    val y: Float,
    val involvement: Int
)

/** A completed-pass link between two nodes (by rank) with at least 3 passes between them, either direction. */
data class PassNetworkEdge(
    val fromRank: Int,
    val toRank: Int,
    val count: Int
)

data class PassNetworkTeam(
    val nodes: List<PassNetworkNode>,
    val edges: List<PassNetworkEdge>
)

sealed interface PassNetworkUiModel {
    data object ManualMatch : PassNetworkUiModel
    data object NoEventData : PassNetworkUiModel
    data class Available(val home: PassNetworkTeam, val away: PassNetworkTeam) : PassNetworkUiModel
}

sealed interface ActivityHeatmapUiModel {
    data object ManualMatch : ActivityHeatmapUiModel
    data object NoEventData : ActivityHeatmapUiModel

    /** counts[col][row] is a 12x8 grid over the full pitch (each cell 10x10 StatsBomb units). */
    data class Available(
        val counts: List<List<Int>>,
        val totalActions: Int,
        val summary: String
    ) : ActivityHeatmapUiModel
}

sealed interface MatchSummaryUiModel {
    data object NoShots : MatchSummaryUiModel

    data class Available(val sentences: List<String>) : MatchSummaryUiModel
}

sealed interface DeservedResultUiModel {
    data object NoShots : DeservedResultUiModel

    data class Available(
        val homeTeam: String,
        val awayTeam: String,
        val homeWinPct: Double,
        val drawPct: Double,
        val awayWinPct: Double,
        val homeExpectedPoints: Double,
        val awayExpectedPoints: Double,
        val sentence: String
    ) : DeservedResultUiModel
}
