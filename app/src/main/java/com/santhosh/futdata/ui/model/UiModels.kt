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
