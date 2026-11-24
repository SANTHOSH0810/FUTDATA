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
import com.santhosh.futdata.ui.model.ActivityHeatmapUiModel
import com.santhosh.futdata.ui.model.DeservedResultUiModel
import com.santhosh.futdata.ui.model.KeyPassArrow
import com.santhosh.futdata.ui.model.MatchSummaryUiModel
import com.santhosh.futdata.ui.model.MatchUiModel
import com.santhosh.futdata.ui.model.PassNetworkEdge
import com.santhosh.futdata.ui.model.PassNetworkNode
import com.santhosh.futdata.ui.model.PassNetworkTeam
import com.santhosh.futdata.ui.model.PassNetworkUiModel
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

private const val HEATMAP_COLS = 12
private const val HEATMAP_ROWS = 8
private const val HEATMAP_PITCH_LENGTH = 120f
private const val HEATMAP_PITCH_WIDTH = 80f
private val HEATMAP_TRACKED_TYPES = setOf(
    "Pass", "Carry", "Dribble", "Pressure", "Duel", "Interception",
    "Ball Recovery", "Clearance", "Block"
)

class FutDataViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = FutDataRepository(application)
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())

    val matches: StateFlow<List<MatchUiModel>> =
        combine(repository.matches(), repository.allShots()) { matches, shots ->
            matches.map { it.toUiModel(shots) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val players: StateFlow<List<PlayerUiModel>> =
        combine(repository.allPlayers(), repository.allShots(), repository.allEvents(), matches) { players, shots, events, matchList ->
            withContext(Dispatchers.Default) { players.toPlayerUiModels(shots, events, matchList) }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shots: StateFlow<List<Shot>> =
        repository.allShots().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Team stats for one match, computed off the main thread. Null only until the first emission arrives. */
    fun teamStats(matchId: Long): Flow<TeamStatsUiModel?> =
        combine(matches, repository.eventsForMatch(matchId)) { allMatches, events ->
            val match = allMatches.find { it.id == matchId } ?: return@combine null
            withContext(Dispatchers.Default) { computeTeamStats(match, events) }
        }

    /** A player's key-pass arrows (for the pitch map on Player detail), computed off the main thread. */
    fun keyPassArrows(playerName: String): Flow<List<KeyPassArrow>> =
        combine(repository.allShots(), repository.allEvents()) { allShots, allEvents ->
            withContext(Dispatchers.Default) { computeKeyPassArrows(playerName, allShots, allEvents) }
        }

    /** Pass network for one match, computed off the main thread. Null only until the first emission arrives. */
    fun passNetwork(matchId: Long): Flow<PassNetworkUiModel?> =
        combine(matches, repository.eventsForMatch(matchId)) { allMatches, events ->
            val match = allMatches.find { it.id == matchId } ?: return@combine null
            withContext(Dispatchers.Default) { computePassNetwork(match, events) }
        }

    /** Match summary sentences for one match, computed off the main thread. Null only until the first emission arrives. */
    fun matchSummary(matchId: Long): Flow<MatchSummaryUiModel?> =
        combine(matches, repository.shotsForMatch(matchId), repository.eventsForMatch(matchId)) { allMatches, shots, events ->
            val match = allMatches.find { it.id == matchId } ?: return@combine null
            withContext(Dispatchers.Default) { MatchSummarySelector.select(match, shots, events) }
        }

    /** Deserved-result simulation for one match, computed off the main thread. Null only until the first emission arrives. */
    fun deservedResult(matchId: Long): Flow<DeservedResultUiModel?> =
        combine(matches, repository.shotsForMatch(matchId)) { allMatches, shots ->
            val match = allMatches.find { it.id == matchId } ?: return@combine null
            withContext(Dispatchers.Default) { computeDeservedResult(match.homeTeam, match.awayTeam, shots) }
        }

    /** Exact luck-vs-skill sentence for a player's shots, computed off the main thread. Null until the first emission. */
    fun playerLuck(playerName: String): Flow<String?> =
        repository.allShots().map { allShots ->
            withContext(Dispatchers.Default) { luckSentence(allShots.filter { it.playerName == playerName }) }
        }

    /** Exact luck-vs-skill sentence per team (home first, then away), computed off the main thread. */
    fun matchLuck(matchId: Long): Flow<List<Pair<String, String>>?> =
        combine(matches, repository.shotsForMatch(matchId)) { allMatches, shots ->
            val match = allMatches.find { it.id == matchId } ?: return@combine null
            withContext(Dispatchers.Default) {
                listOf(match.homeTeam, match.awayTeam).map { team -> team to luckSentence(shots.filter { it.team == team }) }
            }
        }

    /** Shots without myXg are excluded (as in the deserved-result card), along with their goals. */
    private fun luckSentence(shots: List<Shot>): String {
        val scored = shots.filter { it.myXg != null }
        return GoalProbabilityCalculator.assess(
            xgs = scored.map { it.myXg!!.toDouble() },
            actualGoals = scored.count { it.isGoal }
        ).sentence
    }

    /** A player's activity heatmap across all their matches, computed off the main thread. */
    fun activityHeatmap(playerName: String): Flow<ActivityHeatmapUiModel?> =
        combine(repository.allShots(), repository.allEvents(), players) { allShots, allEvents, allPlayers ->
            val player = allPlayers.find { it.name == playerName } ?: return@combine null
            withContext(Dispatchers.Default) { computeActivityHeatmap(player, allShots, allEvents) }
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
            TeamStatRow.SplitBar(
                label = "Possession (pass share)",
                homeValue = if (totalPasses <= 0) "—" else "%.0f%%".format(homePossessionPct),
                awayValue = if (totalPasses <= 0) "—" else "%.0f%%".format(awayPossessionPct),
                homeFraction = fraction(homePassesAttempted, awayPassesAttempted)
            ),
            TeamStatRow.SplitBar(
                label = "Passes",
                homeValue = "$homePassesCompleted/$homePassesAttempted",
                awayValue = "$awayPassesCompleted/$awayPassesAttempted",
                homeFraction = fraction(homePassesAttempted, awayPassesAttempted)
            ),
            TeamStatRow.DualBar(
                label = "Pass accuracy %",
                homeValue = if (homePassesAttempted <= 0) "—" else "%.0f%%".format(homeAccuracy),
                awayValue = if (awayPassesAttempted <= 0) "—" else "%.0f%%".format(awayAccuracy),
                homeFraction = (homeAccuracy / 100.0).toFloat(),
                awayFraction = (awayAccuracy / 100.0).toFloat()
            ),
            TeamStatRow.SplitBar("Pressures", homePressures.toString(), awayPressures.toString(), fraction(homePressures, awayPressures)),
            TeamStatRow.SplitBar("Interceptions", homeInterceptions.toString(), awayInterceptions.toString(), fraction(homeInterceptions, awayInterceptions)),
            TeamStatRow.SplitBar("Ball recoveries", homeRecoveries.toString(), awayRecoveries.toString(), fraction(homeRecoveries, awayRecoveries)),
            TeamStatRow.SplitBar("Clearances", homeClearances.toString(), awayClearances.toString(), fraction(homeClearances, awayClearances)),
            TeamStatRow.SplitBar("Fouls committed", homeFouls.toString(), awayFouls.toString(), fraction(homeFouls, awayFouls))
        )

        return TeamStatsUiModel.Available(rows)
    }

    private fun computePassNetwork(match: MatchUiModel, events: List<Event>): PassNetworkUiModel {
        if (match.source == "manual") return PassNetworkUiModel.ManualMatch
        if (events.isEmpty()) return PassNetworkUiModel.NoEventData
        return PassNetworkUiModel.Available(
            home = computeTeamPassNetwork(match.homeTeam, events),
            away = computeTeamPassNetwork(match.awayTeam, events)
        )
    }

    private fun computeTeamPassNetwork(team: String, events: List<Event>): PassNetworkTeam {
        val completed = events.filter {
            it.team == team && it.type == "Pass" && it.outcome == "Complete" && it.recipientName != null
        }

        val involvement = mutableMapOf<String, Int>()
        val sumX = mutableMapOf<String, Float>()
        val sumY = mutableMapOf<String, Float>()

        for (pass in completed) {
            val endX = pass.endX ?: continue
            val endY = pass.endY ?: continue
            val recipient = pass.recipientName ?: continue

            involvement[pass.playerName] = (involvement[pass.playerName] ?: 0) + 1
            sumX[pass.playerName] = (sumX[pass.playerName] ?: 0f) + pass.x
            sumY[pass.playerName] = (sumY[pass.playerName] ?: 0f) + pass.y

            involvement[recipient] = (involvement[recipient] ?: 0) + 1
            sumX[recipient] = (sumX[recipient] ?: 0f) + endX
            sumY[recipient] = (sumY[recipient] ?: 0f) + endY
        }

        val topNames = involvement.entries.sortedByDescending { it.value }.take(11).map { it.key }
        val topSet = topNames.toSet()
        val rankByName = topNames.withIndex().associate { (index, name) -> name to (index + 1) }

        val nodes = topNames.map { name ->
            val count = involvement.getValue(name)
            PassNetworkNode(
                rank = rankByName.getValue(name),
                playerName = name,
                x = sumX.getValue(name) / count,
                y = sumY.getValue(name) / count,
                involvement = count
            )
        }

        val pairCounts = mutableMapOf<Pair<String, String>, Int>()
        for (pass in completed) {
            val recipient = pass.recipientName ?: continue
            val passer = pass.playerName
            if (passer == recipient || passer !in topSet || recipient !in topSet) continue
            val key = if (passer < recipient) passer to recipient else recipient to passer
            pairCounts[key] = (pairCounts[key] ?: 0) + 1
        }

        val edges = pairCounts.filter { it.value >= 3 }.map { (pair, count) ->
            PassNetworkEdge(
                fromRank = rankByName.getValue(pair.first),
                toRank = rankByName.getValue(pair.second),
                count = count
            )
        }

        return PassNetworkTeam(nodes, edges)
    }

    private fun computeActivityHeatmap(player: PlayerUiModel, allShots: List<Shot>, allEvents: List<Event>): ActivityHeatmapUiModel {
        if (player.isManualOnly) return ActivityHeatmapUiModel.ManualMatch
        val playerEvents = allEvents.filter { it.playerName == player.name }
        if (playerEvents.isEmpty()) return ActivityHeatmapUiModel.NoEventData

        val points = mutableListOf<Pair<Float, Float>>()
        playerEvents.filter { it.type in HEATMAP_TRACKED_TYPES }.forEach { points += it.x to it.y }
        allShots.filter { it.playerName == player.name }.forEach { points += it.x to it.y }

        val cellLength = HEATMAP_PITCH_LENGTH / HEATMAP_COLS
        val cellWidth = HEATMAP_PITCH_WIDTH / HEATMAP_ROWS
        val counts = Array(HEATMAP_COLS) { IntArray(HEATMAP_ROWS) }
        for ((x, y) in points) {
            val col = (x / cellLength).toInt().coerceIn(0, HEATMAP_COLS - 1)
            val row = (y / cellWidth).toInt().coerceIn(0, HEATMAP_ROWS - 1)
            counts[col][row]++
        }

        val summary = if (points.isEmpty()) {
            "0 actions recorded"
        } else {
            var busiestCol = 0
            var busiestRow = 0
            var busiestCount = -1
            for (col in 0 until HEATMAP_COLS) {
                for (row in 0 until HEATMAP_ROWS) {
                    if (counts[col][row] > busiestCount) {
                        busiestCount = counts[col][row]
                        busiestCol = col
                        busiestRow = row
                    }
                }
            }

            val thirdCenterX = busiestCol * cellLength + cellLength / 2
            val thirdLabel = when {
                thirdCenterX < 40f -> "defensive third"
                thirdCenterX < 80f -> "middle third"
                else -> "final third"
            }
            val laneCenterY = busiestRow * cellWidth + cellWidth / 2
            val laneLabel = when {
                laneCenterY < 16f -> "left wing"
                laneCenterY < 32f -> "left half-space"
                laneCenterY < 48f -> "central"
                laneCenterY < 64f -> "right half-space"
                else -> "right wing"
            }
            "${points.size} actions, most in the $laneLabel, $thirdLabel"
        }

        return ActivityHeatmapUiModel.Available(
            counts = counts.map { it.toList() },
            totalActions = points.size,
            summary = summary
        )
    }

    private fun List<Player>.toPlayerUiModels(
        allShots: List<Shot>,
        allEvents: List<Event>,
        allMatches: List<MatchUiModel>
    ): List<PlayerUiModel> {
        val sourceByMatchId = allMatches.associate { it.id to it.source }
        // Shots that resulted from a key pass, keyed by (matchId, the pass's StatsBomb event id).
        val shotsByKeyPass = allShots.filter { it.keyPassId != null }
            .groupBy { it.matchId to it.keyPassId }

        return groupBy { it.playerName }
            .map { (name, squadRows) ->
                val playerShots = allShots.filter { it.playerName == name }
                val keyPassEvents = allEvents.filter {
                    it.playerName == name && it.type == "Pass" && (it.isShotAssist || it.isGoalAssist)
                }
                val xa = keyPassEvents.sumOf { event ->
                    shotsByKeyPass[event.matchId to event.statsbombEventId]
                        ?.sumOf { (it.myXg ?: 0f).toDouble() } ?: 0.0
                }
                PlayerUiModel(
                    id = name.hashCode().toLong(),
                    name = name,
                    team = squadRows.first().team,
                    shots = playerShots.size,
                    goals = playerShots.count { it.isGoal },
                    totalXg = playerShots.sumOf { (it.myXg ?: 0f).toDouble() },
                    keyPasses = keyPassEvents.size,
                    assists = keyPassEvents.count { it.isGoalAssist },
                    totalXa = xa,
                    isManualOnly = squadRows.all { sourceByMatchId[it.matchId] == "manual" }
                )
            }
            .sortedByDescending { it.shots }
    }

    private fun computeKeyPassArrows(playerName: String, allShots: List<Shot>, allEvents: List<Event>): List<KeyPassArrow> {
        val shotsByKeyPass = allShots.filter { it.keyPassId != null }
            .groupBy { it.matchId to it.keyPassId }

        return allEvents
            .asSequence()
            .filter { it.playerName == playerName && it.type == "Pass" && (it.isShotAssist || it.isGoalAssist) }
            .mapNotNull { event ->
                val endX = event.endX ?: return@mapNotNull null
                val endY = event.endY ?: return@mapNotNull null
                val ledToGoal = shotsByKeyPass[event.matchId to event.statsbombEventId]?.any { it.isGoal } ?: false
                KeyPassArrow(startX = event.x, startY = event.y, endX = endX, endY = endY, ledToGoal = ledToGoal)
            }
            .toList()
    }
}
