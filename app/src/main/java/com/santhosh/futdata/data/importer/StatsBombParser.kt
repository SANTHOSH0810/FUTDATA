package com.santhosh.futdata.data.importer

import org.json.JSONArray
import org.json.JSONObject

data class ParsedShot(
    val playerName: String,
    val team: String,
    val minute: Int,
    val x: Float,
    val y: Float,
    val bodyPart: String,
    val shotType: String,
    val isGoal: Boolean,
    val statsbombXg: Float?,
    val keyPassId: String?
)

data class ParsedPlayer(
    val playerName: String,
    val team: String,
    val position: String?
)

data class ParsedEvent(
    val statsbombEventId: String,
    val type: String,
    val team: String,
    val playerName: String,
    val minute: Int,
    val second: Int,
    val x: Float,
    val y: Float,
    val endX: Float?,
    val endY: Float?,
    val outcome: String?,
    val recipientName: String?,
    val possessionTeam: String,
    val isShotAssist: Boolean,
    val isGoalAssist: Boolean
)

data class ParsedMatch(
    val homeTeam: String,
    val awayTeam: String,
    val shots: List<ParsedShot>,
    val lineupPlayers: List<ParsedPlayer>,
    val events: List<ParsedEvent>
)

/**
 * Parses a StatsBomb match event array. StatsBomb event files carry no explicit
 * home/away designation, so team order is inferred from first appearance in the
 * event stream, falling back to the file name when fewer than two teams show up.
 */
object StatsBombParser {

    /** StatsBomb event types we persist to the `events` table, beyond shots (which get their own table). */
    private val TRACKED_EVENT_TYPES = setOf(
        "Pass", "Carry", "Dribble", "Pressure", "Duel", "Interception",
        "Ball Recovery", "Clearance", "Block", "Foul Committed"
    )

    fun parse(json: String, fallbackFileName: String): ParsedMatch {
        val events = JSONArray(json)
        val teamNamesInOrder = LinkedHashSet<String>()
        val shots = mutableListOf<ParsedShot>()
        val trackedEvents = mutableListOf<ParsedEvent>()
        // Keyed by player name: the events file only ever gives us the players who
        // actually appeared (Starting XI + subs), never the unused bench.
        val lineupPlayers = LinkedHashMap<String, ParsedPlayer>()

        for (i in 0 until events.length()) {
            val event = events.getJSONObject(i)
            event.optJSONObject("team")?.optString("name")?.takeIf { it.isNotBlank() }
                ?.let { teamNamesInOrder.add(it) }

            val typeName = event.optJSONObject("type")?.optString("name")
            when {
                typeName == "Shot" -> {
                    val location = event.getJSONArray("location")
                    val shotObj = event.getJSONObject("shot")

                    shots.add(
                        ParsedShot(
                            playerName = event.getJSONObject("player").getString("name"),
                            team = event.getJSONObject("team").getString("name"),
                            minute = event.getInt("minute"),
                            x = location.getDouble(0).toFloat(),
                            y = location.getDouble(1).toFloat(),
                            bodyPart = shotObj.getJSONObject("body_part").getString("name"),
                            shotType = shotObj.getJSONObject("type").getString("name"),
                            isGoal = shotObj.getJSONObject("outcome").getString("name") == "Goal",
                            statsbombXg = if (shotObj.has("statsbomb_xg") && !shotObj.isNull("statsbomb_xg")) {
                                shotObj.getDouble("statsbomb_xg").toFloat()
                            } else {
                                null
                            },
                            keyPassId = if (shotObj.has("key_pass_id") && !shotObj.isNull("key_pass_id")) {
                                shotObj.getString("key_pass_id")
                            } else {
                                null
                            }
                        )
                    )
                }
                typeName == "Starting XI" -> {
                    val team = event.getJSONObject("team").getString("name")
                    val lineup = event.getJSONObject("tactics").getJSONArray("lineup")
                    for (j in 0 until lineup.length()) {
                        val entry = lineup.getJSONObject(j)
                        val playerName = entry.getJSONObject("player").getString("name")
                        val position = entry.optJSONObject("position")?.optString("name")
                            ?.takeIf { it.isNotBlank() }
                        lineupPlayers[playerName] = ParsedPlayer(playerName, team, position)
                    }
                }
                typeName == "Substitution" -> {
                    val team = event.getJSONObject("team").getString("name")
                    val incomingName = event.optJSONObject("substitution")
                        ?.optJSONObject("replacement")?.optString("name")
                        ?.takeIf { it.isNotBlank() }
                    if (incomingName != null && incomingName !in lineupPlayers) {
                        lineupPlayers[incomingName] = ParsedPlayer(incomingName, team, null)
                    }
                }
                typeName in TRACKED_EVENT_TYPES -> {
                    // A single malformed event (missing player/location/etc.) is skipped rather
                    // than aborting the whole import.
                    parseTrackedEvent(event, typeName!!)?.let { trackedEvents.add(it) }
                }
            }
        }

        val (homeTeam, awayTeam) = resolveTeams(teamNamesInOrder.toList(), fallbackFileName)
        return ParsedMatch(homeTeam, awayTeam, shots, lineupPlayers.values.toList(), trackedEvents)
    }

    private fun parseTrackedEvent(event: JSONObject, typeName: String): ParsedEvent? {
        return try {
            val location = event.getJSONArray("location")
            // StatsBomb nests type-specific fields under a key named after the type,
            // e.g. "pass", "ball_recovery", "foul_committed".
            val subObj = event.optJSONObject(typeName.lowercase().replace(" ", "_"))
            val endLocation = subObj?.optJSONArray("end_location")
            val outcomeName = subObj?.optJSONObject("outcome")?.optString("name")?.takeIf { it.isNotBlank() }
            // StatsBomb omits "outcome" entirely for a completed pass.
            val outcome = if (typeName == "Pass" && outcomeName == null) "Complete" else outcomeName

            ParsedEvent(
                statsbombEventId = event.getString("id"),
                type = typeName,
                team = event.getJSONObject("team").getString("name"),
                playerName = event.getJSONObject("player").getString("name"),
                minute = event.getInt("minute"),
                second = event.getInt("second"),
                x = location.getDouble(0).toFloat(),
                y = location.getDouble(1).toFloat(),
                endX = endLocation?.getDouble(0)?.toFloat(),
                endY = endLocation?.getDouble(1)?.toFloat(),
                outcome = outcome,
                recipientName = subObj?.optJSONObject("recipient")?.optString("name")
                    ?.takeIf { it.isNotBlank() },
                possessionTeam = event.getJSONObject("possession_team").getString("name"),
                isShotAssist = subObj?.optBoolean("shot_assist", false) ?: false,
                isGoalAssist = subObj?.optBoolean("goal_assist", false) ?: false
            )
        } catch (e: Exception) {
            null
        }
    }

    /** Parses a standalone StatsBomb lineups/{match_id}.json file: the full squad per team. */
    fun parseLineups(json: String): List<ParsedPlayer> {
        val teams = JSONArray(json)
        val players = mutableListOf<ParsedPlayer>()

        for (i in 0 until teams.length()) {
            val teamObj = teams.getJSONObject(i)
            val teamName = teamObj.getString("team_name")
            val lineup = teamObj.getJSONArray("lineup")

            for (j in 0 until lineup.length()) {
                val playerObj = lineup.getJSONObject(j)
                val playerName = playerObj.getString("player_name")
                val positions = playerObj.optJSONArray("positions")
                val position = if (positions != null && positions.length() > 0) {
                    positions.getJSONObject(0).optString("position").takeIf { it.isNotBlank() }
                } else {
                    null
                }
                players.add(ParsedPlayer(playerName, teamName, position))
            }
        }

        return players
    }

    private fun resolveTeams(teamNames: List<String>, fallbackFileName: String): Pair<String, String> {
        if (teamNames.size >= 2) return teamNames[0] to teamNames[1]
        return deriveTeamsFromFileName(fallbackFileName)
    }

    private fun deriveTeamsFromFileName(fileName: String): Pair<String, String> {
        val base = fileName.substringBeforeLast(".")
        val delimiters = listOf(" vs ", "_vs_", "-vs-", " v ", "_v_")
        for (delimiter in delimiters) {
            if (base.contains(delimiter, ignoreCase = true)) {
                val parts = base.split(delimiter, ignoreCase = true, limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    return parts[0].trim() to parts[1].trim()
                }
            }
        }
        return base to "Unknown"
    }
}
