package com.santhosh.futdata.ml

import com.santhosh.futdata.data.importer.StatsBombParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

private data class Case(
    val description: String,
    val x: Double,
    val y: Double,
    val bodyPart: String,
    val shotType: String,
    /** Computed independently in Python with the same feature formulas -
     *  see ml/scripts/verify_kotlin_match.py. */
    val expectedPythonXg: Double
)

class XgModelTest {

    private val model = XgModel.fromJson(
        File("src/main/assets/coefficients.json").readText()
    )

    // Real StatsBomb open-data shots: the first two and the free kick come
    // from match 15946; that match has no penalty, so the penalty case comes
    // from match 3788742 (World Cup 2022) instead.
    private val cases = listOf(
        Case("15946 open-play foot shot (becd7956)", 111.5, 52.9, "Right Foot", "Open Play", 0.086415),
        Case("15946 header (86596ddb)", 109.2, 39.1, "Head", "Open Play", 0.079285),
        Case("15946 free kick (3cd35952)", 96.5, 52.6, "Left Foot", "Free Kick", 0.037421),
        Case("3788742 penalty (922a8677)", 108.1, 40.1, "Right Foot", "Penalty", 0.76),
    )

    @Test
    fun `kotlin xG matches python xG for sampled shots`() {
        println(
            "%-40s %-12s %-12s %-8s".format("Shot", "Python xG", "Kotlin xG", "Match?")
        )
        for (case in cases) {
            val kotlinXg = model.predict(case.x, case.y, case.bodyPart, case.shotType)
            val matches = abs(kotlinXg - case.expectedPythonXg) < 1e-6
            println(
                "%-40s %-12.6f %-12.6f %-8s".format(
                    case.description, case.expectedPythonXg, kotlinXg, matches
                )
            )
            assertEquals(case.description, case.expectedPythonXg, kotlinXg, 1e-6)
        }
    }

    @Test
    fun `unseen shot type falls back to the reference category instead of crashing`() {
        // "Kick Off" has no shot_type_* column in coefficients.json - it must
        // score identically to "Open Play" (the dropped reference category),
        // not throw.
        val kickOff = model.predict(x = 111.5, y = 52.9, bodyPart = "Right Foot", shotType = "Kick Off")
        val openPlay = model.predict(x = 111.5, y = 52.9, bodyPart = "Right Foot", shotType = "Open Play")
        assertEquals(openPlay, kickOff, 1e-12)
    }

    @Test
    fun `parser preserves the exact StatsBomb strings the model branches on`() {
        val json = """
            [{
              "id": "test-header",
              "type": {"id": 16, "name": "Shot"},
              "team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Test Player"},
              "minute": 10,
              "location": [109.2, 39.1],
              "shot": {
                "body_part": {"id": 1, "name": "Head"},
                "type": {"id": 1, "name": "Open Play"},
                "outcome": {"id": 1, "name": "Off T"},
                "statsbomb_xg": 0.05
              }
            }]
        """.trimIndent()

        val parsed = StatsBombParser.parse(json, "test.json")
        val shot = parsed.shots.single()

        // Exactly "Head", not "head" or "HEAD" - XgModel does a literal
        // string comparison against this same value.
        assertEquals("Head", shot.bodyPart)
        assertEquals("Open Play", shot.shotType)

        val headerXg = model.predict(shot.x.toDouble(), shot.y.toDouble(), shot.bodyPart, shot.shotType)
        assertTrue("header shot should score above zero", headerXg > 0.0)
    }

    @Test
    fun `parser preserves the exact Penalty string the model branches on`() {
        val json = """
            [{
              "id": "test-penalty",
              "type": {"id": 16, "name": "Shot"},
              "team": {"id": 1, "name": "Test Team"},
              "player": {"id": 1, "name": "Test Player"},
              "minute": 45,
              "location": [108.1, 40.1],
              "shot": {
                "body_part": {"id": 1, "name": "Right Foot"},
                "type": {"id": 1, "name": "Penalty"},
                "outcome": {"id": 1, "name": "Saved"},
                "statsbomb_xg": 0.76
              }
            }]
        """.trimIndent()

        val parsed = StatsBombParser.parse(json, "test.json")
        val shot = parsed.shots.single()

        assertEquals("Penalty", shot.shotType)

        val penaltyXg = model.predict(shot.x.toDouble(), shot.y.toDouble(), shot.bodyPart, shot.shotType)
        assertEquals(0.76, penaltyXg, 1e-12)
    }
}
