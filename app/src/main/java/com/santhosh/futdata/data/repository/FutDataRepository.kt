package com.santhosh.futdata.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.santhosh.futdata.data.importer.ParsedPlayer
import com.santhosh.futdata.data.importer.StatsBombParser
import com.santhosh.futdata.data.local.AppDatabase
import com.santhosh.futdata.data.local.Event
import com.santhosh.futdata.data.local.ImportLog
import com.santhosh.futdata.data.local.Match
import com.santhosh.futdata.data.local.Player
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.ml.XgModel
import kotlinx.coroutines.flow.Flow

sealed interface ImportResult {
    data class Success(val fileName: String, val shotsImported: Int, val matchId: Long) : ImportResult
    data class Error(val fileName: String, val message: String) : ImportResult
}

sealed interface LineupImportResult {
    data class Success(val addedCount: Int) : LineupImportResult
    data class Error(val message: String) : LineupImportResult
}

class FutDataRepository(context: Context) {

    private val database = AppDatabase.getInstance(context)
    private val matchDao = database.matchDao()
    private val shotDao = database.shotDao()
    private val importLogDao = database.importLogDao()
    private val playerDao = database.playerDao()
    private val eventDao = database.eventDao()
    private val xgModel = XgModel.load(context.applicationContext)

    fun matches(): Flow<List<Match>> = matchDao.getAllMatches()

    fun allShots(): Flow<List<Shot>> = shotDao.getAllShots()

    fun shotsForMatch(matchId: Long): Flow<List<Shot>> = shotDao.getShotsForMatch(matchId)

    fun eventsForMatch(matchId: Long): Flow<List<Event>> = eventDao.getEventsForMatch(matchId)

    fun allEvents(): Flow<List<Event>> = eventDao.getAllEvents()

    fun allPlayers(): Flow<List<Player>> = playerDao.getAllPlayers()

    /** Creates an empty match for manual shot logging. fileName is a fixed placeholder; there is no source file. */
    suspend fun createManualMatch(homeTeam: String, awayTeam: String, dateMillis: Long): Long =
        matchDao.insertMatch(
            Match(
                fileName = "Manual entry",
                homeTeam = homeTeam,
                awayTeam = awayTeam,
                importedAt = dateMillis,
                source = "manual"
            )
        )

    /**
     * Saves a manually logged shot. myXg is computed with the same [XgModel] used for imports;
     * statsbombXg stays null since there is no StatsBomb data for this shot. If playerName is
     * blank, the shot is stored under "Unknown" and no Player row is created, so it doesn't show
     * up (merged with unrelated matches) in the Players tab.
     */
    suspend fun addManualShot(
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
        val resolvedName = playerName.trim().ifBlank { "Unknown" }
        val myXg = xgModel.predict(x.toDouble(), y.toDouble(), bodyPart, shotType).toFloat()

        shotDao.insertShot(
            Shot(
                matchId = matchId,
                playerName = resolvedName,
                team = team,
                minute = minute,
                x = x,
                y = y,
                bodyPart = bodyPart,
                shotType = shotType,
                isGoal = isGoal,
                statsbombXg = null,
                myXg = myXg
            )
        )

        if (resolvedName != "Unknown") {
            val existingNames = playerDao.getPlayerNamesForMatch(matchId).toSet()
            if (resolvedName !in existingNames) {
                playerDao.insertPlayer(Player(matchId = matchId, playerName = resolvedName, team = team, position = null))
            }
        }
    }

    suspend fun deleteShot(shotId: Long) {
        shotDao.deleteShotById(shotId)
    }

    /** Removes a match along with its shots, players and events. */
    suspend fun deleteMatch(matchId: Long) {
        shotDao.deleteShotsForMatch(matchId)
        playerDao.deletePlayersForMatch(matchId)
        eventDao.deleteEventsForMatch(matchId)
        matchDao.deleteMatchById(matchId)
    }

    suspend fun importStatsBombFile(context: Context, uri: Uri): ImportResult {
        val fileName = resolveFileName(context, uri)
        val importedAt = System.currentTimeMillis()

        return try {
            val jsonText = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                ?: throw IllegalStateException("Could not open the selected file")

            val parsed = StatsBombParser.parse(jsonText, fileName)

            // Re-importing the same StatsBomb match replaces it instead of duplicating it.
            // Matched by overlapping event ids (file names can differ, e.g. "15946 (1).json");
            // matches imported before the events table existed fall back to matching by file name.
            val eventIds = parsed.events.map { it.statsbombEventId }
            val existingMatchId = (if (eventIds.isNotEmpty()) eventDao.findMatchIdByAnyEventId(eventIds) else null)
                ?: matchDao.findIdByFileName(fileName)
            if (existingMatchId != null) {
                deleteMatch(existingMatchId)
            }

            val matchId = matchDao.insertMatch(
                Match(
                    fileName = fileName,
                    homeTeam = parsed.homeTeam,
                    awayTeam = parsed.awayTeam,
                    importedAt = importedAt
                )
            )

            val shots = parsed.shots.map { shot ->
                Shot(
                    matchId = matchId,
                    playerName = shot.playerName,
                    team = shot.team,
                    minute = shot.minute,
                    x = shot.x,
                    y = shot.y,
                    bodyPart = shot.bodyPart,
                    shotType = shot.shotType,
                    isGoal = shot.isGoal,
                    statsbombXg = shot.statsbombXg,
                    myXg = xgModel.predict(
                        x = shot.x.toDouble(),
                        y = shot.y.toDouble(),
                        bodyPart = shot.bodyPart,
                        shotType = shot.shotType
                    ).toFloat(),
                    keyPassId = shot.keyPassId
                )
            }
            shotDao.insertShots(shots)

            val lineupPlayers = parsed.lineupPlayers.map { player ->
                Player(
                    matchId = matchId,
                    playerName = player.playerName,
                    team = player.team,
                    position = player.position
                )
            }
            if (lineupPlayers.isNotEmpty()) playerDao.insertPlayers(lineupPlayers)

            val events = parsed.events.map { event ->
                Event(
                    matchId = matchId,
                    statsbombEventId = event.statsbombEventId,
                    type = event.type,
                    team = event.team,
                    playerName = event.playerName,
                    minute = event.minute,
                    second = event.second,
                    x = event.x,
                    y = event.y,
                    endX = event.endX,
                    endY = event.endY,
                    outcome = event.outcome,
                    recipientName = event.recipientName,
                    possessionTeam = event.possessionTeam,
                    isShotAssist = event.isShotAssist,
                    isGoalAssist = event.isGoalAssist
                )
            }
            if (events.isNotEmpty()) eventDao.insertEvents(events)

            importLogDao.insertLog(
                ImportLog(
                    fileName = fileName,
                    importedAt = importedAt,
                    shotsImported = shots.size,
                    status = "success",
                    errorMessage = null
                )
            )

            ImportResult.Success(fileName, shots.size, matchId)
        } catch (e: Exception) {
            val message = e.message ?: e.javaClass.simpleName
            importLogDao.insertLog(
                ImportLog(
                    fileName = fileName,
                    importedAt = importedAt,
                    shotsImported = 0,
                    status = "error",
                    errorMessage = message
                )
            )
            ImportResult.Error(fileName, message)
        }
    }

    /** Recomputes myXg for every shot already in the database with the current model. */
    suspend fun rescoreAllShots() {
        val rescored = shotDao.getAllShotsOnce().map { shot ->
            shot.copy(
                myXg = xgModel.predict(
                    x = shot.x.toDouble(),
                    y = shot.y.toDouble(),
                    bodyPart = shot.bodyPart,
                    shotType = shot.shotType
                ).toFloat()
            )
        }
        shotDao.updateShots(rescored)
    }

    suspend fun importLineupsFile(context: Context, matchId: Long, uri: Uri): LineupImportResult {
        return try {
            val jsonText = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()
                ?.use { it.readText() }
                ?: throw IllegalStateException("Could not open the selected file")

            val parsedPlayers: List<ParsedPlayer> = StatsBombParser.parseLineups(jsonText)
            val existingNames = playerDao.getPlayerNamesForMatch(matchId).toSet()

            val newPlayers = parsedPlayers
                .filter { it.playerName !in existingNames }
                .distinctBy { it.playerName }
                .map { player ->
                    Player(
                        matchId = matchId,
                        playerName = player.playerName,
                        team = player.team,
                        position = player.position
                    )
                }

            if (newPlayers.isNotEmpty()) playerDao.insertPlayers(newPlayers)
            LineupImportResult.Success(newPlayers.size)
        } catch (e: Exception) {
            LineupImportResult.Error(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        return try {
            var name: String? = null
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(nameIndex)
                }
            }
            name ?: uri.lastPathSegment ?: "unknown.json"
        } catch (e: Exception) {
            uri.lastPathSegment ?: "unknown.json"
        }
    }
}
