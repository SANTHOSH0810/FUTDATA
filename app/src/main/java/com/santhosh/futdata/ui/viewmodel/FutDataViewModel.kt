package com.santhosh.futdata.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.santhosh.futdata.data.local.Match
import com.santhosh.futdata.data.local.Player
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.data.repository.FutDataRepository
import com.santhosh.futdata.data.repository.ImportResult
import com.santhosh.futdata.data.repository.LineupImportResult
import com.santhosh.futdata.ui.model.MatchUiModel
import com.santhosh.futdata.ui.model.PlayerUiModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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
