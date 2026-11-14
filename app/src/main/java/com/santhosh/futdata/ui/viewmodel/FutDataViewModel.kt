package com.santhosh.futdata.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.santhosh.futdata.data.local.Event
import com.santhosh.futdata.data.local.Match
import com.santhosh.futdata.data.local.Player
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.data.repository.FutDataRepository
import com.santhosh.futdata.data.repository.ImportResult
import com.santhosh.futdata.data.repository.LineupImportResult
import com.santhosh.futdata.ui.model.MatchUiModel
import com.santhosh.futdata.ui.model.PlayerUiModel
import com.santhosh.futdata.ui.model.TeamStatRow
import com.santhosh.futdata.ui.model.TeamStatsUiModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ImportUiState {
    data object Idle : ImportUiState
    data object Loading : ImportUiState
    data class Success(val message: String) : ImportUiState
    data class Error(val message: String) : ImportUiState
}

data class LineupPrompt(val matchId: Long)

class FutDataViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FutDataRepository(application)
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    val matches: StateFlow<List<MatchUiModel>> =
        combine(repository.matches(), repository.allShots()) { matches, shots ->
            matches.map { it.toUiModel(shots) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val players: StateFlow<List<PlayerUiModel>> =
        combine(repository.allPlayers(), repository.allShots()) { players, shots ->
            players.toPlayerUiModels(shots)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shots: StateFlow<List<Shot>> =
        repository.allShots().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Team stats for one match, computed off the main thread. Null only until the first emission arrives. */
    fun teamStats(matchId: Long): Flow<TeamStatsUiModel?> =
        combine(matches, repository.eventsForMatch(matchId)) { allMatches, events ->
            val match = allMatches.find { it.id == matchId } ?: return@combine null
            withContext(Dispatchers.Default) { computeTeamStats(match, events) }
        }

    private val _importState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val importState: StateFlow<ImportUiState> = _importState

    private val _lineupPrompt = MutableStateFlow<LineupPrompt?>(null)
    val lineupPrompt: StateFlow<LineupPrompt?> = _lineupPrompt

    private val _lineupImportState = MutableStateFlow<ImportUiState>(ImportUiState.Idle)
    val lineupImportState: StateFlow<ImportUiState> = _lineupImportState

    private val _manualMatchCreated = MutableStateFlow<Long?>(null)
    val manualMatchCreated: StateFlow<Long?> = _manualMatchCreated

    fun createManualMatch(homeTeam: String, awayTeam: String, dateMillis: Long) {
        viewModelScope.launch {
            val matchId = repository.createManualMatch(homeTeam, awayTeam, dateMillis)
            _manualMatchCreated.value = matchId
        }
    }

    fun consumeManualMatchCreated() {
        _manualMatchCreated.value = null
    }

    fun addManualShot(
        matchId: Long,
        playerName: String,
        team: String,
        minute: Int,
        x: Float,
        y: Float,
        bodyPart: String,
        shotType: String,
        isGoal: Boolean
    ) {
        viewModelScope.launch {
            repository.addManualShot(matchId, playerName, team, minute, x, y, bodyPart, shotType, isGoal)
        }
    }

    fun deleteShot(shotId: Long) {
        viewModelScope.launch {
            repository.deleteShot(shotId)
        }
    }

    fun deleteMatch(matchId: Long) {
        viewModelScope.launch {
            repository.deleteMatch(matchId)
        }
    }

    fun importFile(uri: Uri) {
        viewModelScope.launch {
            _importState.value = ImportUiState.Loading
            when (val result = repository.importStatsBombFile(getApplication(), uri)) {
                is ImportResult.Success -> {
                    _importState.value = ImportUiState.Success(
                        "Imported ${result.shotsImported} shots from ${result.fileName}"
                    )
                    _lineupPrompt.value = LineupPrompt(result.matchId)
                }
                is ImportResult.Error -> {
                    _importState.value = ImportUiState.Error(
                        "Failed to import ${result.fileName}: ${result.message}"
                    )
                }
            }
        }
    }

    fun consumeImportState() {
        _importState.value = ImportUiState.Idle
    }

    fun dismissLineupPrompt() {
        _lineupPrompt.value = null
    }

    fun importLineupsFile(matchId: Long, uri: Uri) {
        viewModelScope.launch {
            _lineupImportState.value = ImportUiState.Loading
            when (val result = repository.importLineupsFile(getApplication(), matchId, uri)) {
                is LineupImportResult.Success -> {
                    _lineupImportState.value = ImportUiState.Success(
                        "Added ${result.addedCount} players from lineups"
                    )
                }
                is LineupImportResult.Error -> {
                    _lineupImportState.value = ImportUiState.Error(
                        "Failed to import lineups: ${result.message}"
                    )
                }
            }
            _lineupPrompt.value = null
        }
    }

    fun consumeLineupImportState() {
        _lineupImportState.value = ImportUiState.Idle
    }

    private fun Match.toUiModel(allShots: List<Shot>): MatchUiModel {
        val matchShots = allShots.filter { it.matchId == id }
        val homeScore = matchShots.count { it.isGoal && it.team == homeTeam }
        val awayScore = matchShots.count { it.isGoal && it.team == awayTeam }
        return MatchUiModel(
            id = id,
            homeTeam = homeTeam,
            awayTeam = awayTeam,
            homeScore = homeScore,
            awayScore = awayScore,
            dateLabel = dateFormat.format(Date(importedAt)),
            source = source
        )
    }

    private fun computeTeamStats(match: MatchUiModel, events: List<Event>): TeamStatsUiModel {
        if (match.source == "manual") return TeamStatsUiModel.ManualMatch
        if (events.isEmpty()) return TeamStatsUiModel.NoEventData

        fun countFor(team: String, type: String) = events.count { it.team == team && it.type == type }

        fun fraction(home: Number, away: Number): Float {
            val h = home.toDouble()
            val a = away.toDouble()
            return if (h + a <= 0.0) 0.5f else (h / (h + a)).toFloat()
        }

        val homePassesAttempted = countFor(match.homeTeam, "Pass")
        val awayPassesAttempted = countFor(match.awayTeam, "Pass")
        val homePassesCompleted = events.count { it.team == match.homeTeam && it.type == "Pass" && it.outcome == "Complete" }
        val awayPassesCompleted = events.count { it.team == match.awayTeam && it.type == "Pass" && it.outcome == "Complete" }

        val homePressures = countFor(match.homeTeam, "Pressure")
        val awayPressures = countFor(match.awayTeam, "Pressure")
        val homeInterceptions = countFor(match.homeTeam, "Interception")
        val awayInterceptions = countFor(match.awayTeam, "Interception")
        val homeRecoveries = countFor(match.homeTeam, "Ball Recovery")
        val awayRecoveries = countFor(match.awayTeam, "Ball Recovery")
        val homeClearances = countFor(match.homeTeam, "Clearance")
        val awayClearances = countFor(match.awayTeam, "Clearance")
        val homeFouls = countFor(match.homeTeam, "Foul Committed")
        val awayFouls = countFor(match.awayTeam, "Foul Committed")

        val totalPasses = homePassesAttempted + awayPassesAttempted
        val homePossessionPct = if (totalPasses <= 0) 50.0 else homePassesAttempted * 100.0 / totalPasses
        val awayPossessionPct = 100.0 - homePossessionPct

        val homeAccuracy = if (homePassesAttempted <= 0) 0.0 else homePassesCompleted * 100.0 / homePassesAttempted
        val awayAccuracy = if (awayPassesAttempted <= 0) 0.0 else awayPassesCompleted * 100.0 / awayPassesAttempted

        val rows = listOf(
            TeamStatRow(
                label = "Possession (pass share)",
                homeValue = if (totalPasses <= 0) "—" else "%.0f%%".format(homePossessionPct),
                awayValue = if (totalPasses <= 0) "—" else "%.0f%%".format(awayPossessionPct),
                homeFraction = fraction(homePassesAttempted, awayPassesAttempted)
            ),
            TeamStatRow(
                label = "Passes",
                homeValue = "$homePassesCompleted/$homePassesAttempted",
                awayValue = "$awayPassesCompleted/$awayPassesAttempted",
                homeFraction = fraction(homePassesAttempted, awayPassesAttempted)
            ),
            TeamStatRow(
                label = "Pass accuracy %",
                homeValue = if (homePassesAttempted <= 0) "—" else "%.0f%%".format(homeAccuracy),
                awayValue = if (awayPassesAttempted <= 0) "—" else "%.0f%%".format(awayAccuracy),
                homeFraction = fraction(homeAccuracy, awayAccuracy)
            ),
            TeamStatRow("Pressures", homePressures.toString(), awayPressures.toString(), fraction(homePressures, awayPressures)),
            TeamStatRow("Interceptions", homeInterceptions.toString(), awayInterceptions.toString(), fraction(homeInterceptions, awayInterceptions)),
            TeamStatRow("Ball recoveries", homeRecoveries.toString(), awayRecoveries.toString(), fraction(homeRecoveries, awayRecoveries)),
            TeamStatRow("Clearances", homeClearances.toString(), awayClearances.toString(), fraction(homeClearances, awayClearances)),
            TeamStatRow("Fouls committed", homeFouls.toString(), awayFouls.toString(), fraction(homeFouls, awayFouls))
        )

        return TeamStatsUiModel.Available(rows)
    }

    private fun List<Player>.toPlayerUiModels(allShots: List<Shot>): List<PlayerUiModel> =
        groupBy { it.playerName }
            .map { (name, squadRows) ->
                val playerShots = allShots.filter { it.playerName == name }
                PlayerUiModel(
                    id = name.hashCode().toLong(),
                    name = name,
                    team = squadRows.first().team,
                    shots = playerShots.size,
                    goals = playerShots.count { it.isGoal },
                    totalXg = playerShots.sumOf { (it.myXg ?: 0f).toDouble() }
                )
            }
            .sortedByDescending { it.shots }
}
