package com.santhosh.futdata.data.importer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StatsBombParserTest {

    @Test
    fun `real match 15946 parses a non-empty, well-typed events list`() {
        val json = File("../ml/data/events/15946.json").readText()
        val parsed = StatsBombParser.parse(json, "15946.json")

        println("events saved for 15946.json: ${parsed.events.size}")
        parsed.events.groupingBy { it.type }.eachCount().toSortedMap().forEach { (type, count) ->
            println("  $type: $count")
        }

        assertTrue("expected at least one tracked event", parsed.events.isNotEmpty())

        val trackedTypes = setOf(
            "Pass", "Carry", "Dribble", "Pressure", "Duel", "Interception",
            "Ball Recovery", "Clearance", "Block", "Foul Committed"
        )
        assertTrue(
            "every parsed event type must be one of the tracked types",
            parsed.events.all { it.type in trackedTypes }
        )

        val ids = parsed.events.map { it.statsbombEventId }
        assertEquals("statsbomb event ids must be unique", ids.size, ids.toSet().size)
    }

    @Test
    fun `completed pass has no StatsBomb outcome field and is mapped to Complete`() {
        val json = """
            [{
              "id": "pass-complete",
              "type": {"id": 30, "name": "Pass"},
              "team": {"id": 1, "name": "Test Team"},
              "possession_team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Passer"},
              "minute": 10,
              "second": 5,
              "location": [60.0, 40.0],
              "pass": {
                "end_location": [70.0, 42.0],
                "recipient": {"id": 2, "name": "Receiver"}
              }
            }]
        """.trimIndent()

        val event = StatsBombParser.parse(json, "test.json").events.single()
        assertEquals("Complete", event.outcome)
        assertEquals("Receiver", event.recipientName)
        assertEquals(70.0f, event.endX)
        assertEquals(42.0f, event.endY)
        assertEquals(false, event.isShotAssist)
        assertEquals(false, event.isGoalAssist)
    }

    @Test
    fun `incomplete pass keeps the StatsBomb outcome name`() {
        val json = """
            [{
              "id": "pass-incomplete",
              "type": {"id": 30, "name": "Pass"},
              "team": {"id": 1, "name": "Test Team"},
              "possession_team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Passer"},
              "minute": 10,
              "second": 5,
              "location": [60.0, 40.0],
              "pass": {
                "end_location": [70.0, 42.0],
                "outcome": {"id": 9, "name": "Incomplete"}
              }
            }]
        """.trimIndent()

        val event = StatsBombParser.parse(json, "test.json").events.single()
        assertEquals("Incomplete", event.outcome)
        assertNull(event.recipientName)
    }

    @Test
    fun `shot assist and goal assist flags are read from the pass object`() {
        val json = """
            [{
              "id": "pass-assist",
              "type": {"id": 30, "name": "Pass"},
              "team": {"id": 1, "name": "Test Team"},
              "possession_team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Passer"},
              "minute": 10,
              "second": 5,
              "location": [60.0, 40.0],
              "pass": {
                "end_location": [100.0, 40.0],
                "shot_assist": true,
                "goal_assist": true
              }
            }]
        """.trimIndent()

        val event = StatsBombParser.parse(json, "test.json").events.single()
        assertEquals(true, event.isShotAssist)
        assertEquals(true, event.isGoalAssist)
    }

    @Test
    fun `carry event has end location but no recipient`() {
        val json = """
            [{
              "id": "carry-1",
              "type": {"id": 43, "name": "Carry"},
              "team": {"id": 1, "name": "Test Team"},
              "possession_team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Dribbler"},
              "minute": 20,
              "second": 1,
              "location": [50.0, 30.0],
              "carry": {
                "end_location": [55.0, 32.0]
              }
            }]
        """.trimIndent()

        val event = StatsBombParser.parse(json, "test.json").events.single()
        assertEquals(55.0f, event.endX)
        assertEquals(32.0f, event.endY)
        assertNull(event.recipientName)
        assertNull(event.outcome)
    }

    @Test
    fun `duel outcome is read generically from the duel object`() {
        val json = """
            [{
              "id": "duel-1",
              "type": {"id": 4, "name": "Duel"},
              "team": {"id": 1, "name": "Test Team"},
              "possession_team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Defender"},
              "minute": 30,
              "second": 0,
              "location": [40.0, 40.0],
              "duel": {
                "outcome": {"id": 4, "name": "Won"}
              }
            }]
        """.trimIndent()

        val event = StatsBombParser.parse(json, "test.json").events.single()
        assertEquals("Won", event.outcome)
        assertNull(event.endX)
    }

    @Test
    fun `untracked event types are not saved as events`() {
        val json = """
            [{
              "id": "half-start-1",
              "type": {"id": 18, "name": "Half Start"},
              "team": {"id": 1, "name": "Test Team"},
              "possession_team": {"id": 1, "name": "Test Team"},
              "minute": 0,
              "second": 0
            }]
        """.trimIndent()

        val parsed = StatsBombParser.parse(json, "test.json")
        assertTrue(parsed.events.isEmpty())
    }

    @Test
    fun `a malformed tracked event is skipped instead of crashing the whole import`() {
        val json = """
            [
              {
                "id": "pass-missing-location",
                "type": {"id": 30, "name": "Pass"},
                "team": {"id": 1, "name": "Test Team"},
                "possession_team": {"id": 1, "name": "Test Team"},
                "player": {"id": 1, "name": "Passer"},
                "minute": 10,
                "second": 5,
                "pass": {}
              },
              {
                "id": "pass-ok",
                "type": {"id": 30, "name": "Pass"},
                "team": {"id": 1, "name": "Test Team"},
                "possession_team": {"id": 1, "name": "Test Team"},
                "player": {"id": 1, "name": "Passer"},
                "minute": 11,
                "second": 0,
                "location": [60.0, 40.0],
                "pass": {}
              }
            ]
        """.trimIndent()

        val parsed = StatsBombParser.parse(json, "test.json")
        assertEquals(1, parsed.events.size)
        assertEquals("pass-ok", parsed.events.single().statsbombEventId)
    }

    @Test
    fun `shot key_pass_id is parsed when present and null otherwise`() {
        val jsonWithKeyPass = """
            [{
              "id": "shot-with-key-pass",
              "type": {"id": 16, "name": "Shot"},
              "team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Shooter"},
              "minute": 50,
              "location": [111.5, 52.9],
              "shot": {
                "body_part": {"id": 1, "name": "Right Foot"},
                "type": {"id": 1, "name": "Open Play"},
                "outcome": {"id": 1, "name": "Off T"},
                "key_pass_id": "pass-ok"
              }
            }]
        """.trimIndent()
        val shotWithKeyPass = StatsBombParser.parse(jsonWithKeyPass, "test.json").shots.single()
        assertEquals("pass-ok", shotWithKeyPass.keyPassId)

        val jsonWithoutKeyPass = """
            [{
              "id": "shot-no-key-pass",
              "type": {"id": 16, "name": "Shot"},
              "team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Shooter"},
              "minute": 50,
              "location": [111.5, 52.9],
              "shot": {
                "body_part": {"id": 1, "name": "Right Foot"},
                "type": {"id": 1, "name": "Open Play"},
                "outcome": {"id": 1, "name": "Off T"}
              }
            }]
        """.trimIndent()
        val shotWithoutKeyPass = StatsBombParser.parse(jsonWithoutKeyPass, "test.json").shots.single()
        assertNull(shotWithoutKeyPass.keyPassId)
    }
}
