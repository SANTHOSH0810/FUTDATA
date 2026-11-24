package com.santhosh.futdata.ui.viewmodel

import com.santhosh.futdata.data.local.Event
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.ui.model.DeservedResultUiModel
import com.santhosh.futdata.ui.model.MatchSummaryUiModel
import com.santhosh.futdata.ui.model.MatchUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val MATCH = MatchUiModel(
    id = 1,
    homeTeam = "Home",
    awayTeam = "Away",
    homeScore = 0,
    awayScore = 0,
    dateLabel = "1 Jan 2024",
    source = "statsbomb"
)

private fun fakeShot(
    team: String,
    player: String = "Player",
    minute: Int = 10,
    x: Float = 110f,
    y: Float = 40f,
    shotType: String = "Open Play",
    isGoal: Boolean = false,
    myXg: Float? = 0.1f,
    keyPassId: String? = null
) = Shot(
    matchId = 1,
    playerName = player,
    team = team,
    minute = minute,
    x = x,
    y = y,
    bodyPart = "Right Foot",
    shotType = shotType,
    isGoal = isGoal,
    statsbombXg = myXg,
    myXg = myXg,
    keyPassId = keyPassId
)

private fun fakeEvent(
    team: String,
    player: String,
    type: String = "Pass",
    outcome: String? = "Complete",
    isShotAssist: Boolean = false,
    isGoalAssist: Boolean = false,
    statsbombEventId: String = "e1"
) = Event(
    matchId = 1,
    statsbombEventId = statsbombEventId,
    type = type,
    team = team,
    playerName = player,
    minute = 10,
    second = 0,
    x = 60f,
    y = 40f,
    endX = null,
    endY = null,
    outcome = outcome,
    recipientName = null,
    possessionTeam = team,
    isShotAssist = isShotAssist,
    isGoalAssist = isGoalAssist
)

class MatchSummarySelectorTest {

    @Test
    fun `no shots returns NoShots`() {
        val result = MatchSummarySelector.select(MATCH, emptyList(), emptyList())
        assertEquals(MatchSummaryUiModel.NoShots, result)
    }

    @Test
    fun `deserved result sentence is first and matches the shared calculator`() {
        val shots = listOf(fakeShot(team = "Home", myXg = 0.5f, isGoal = false))
        val result = MatchSummarySelector.select(MATCH, shots, emptyList()) as MatchSummaryUiModel.Available
        val expected = (computeDeservedResult("Home", "Away", shots) as DeservedResultUiModel.Available).sentence
        assertEquals(expected, result.sentences.first())
    }

    @Test
    fun `chance quality ratio sentence appears when one team created notably more`() {
        val shots = listOf(
            fakeShot(team = "Home", myXg = 1.5f),
            fakeShot(team = "Home", myXg = 1.5f),
            fakeShot(team = "Away", myXg = 1.0f)
        )
        val result = MatchSummarySelector.select(MATCH, shots, emptyList()) as MatchSummaryUiModel.Available
        assertTrue(result.sentences.any { it == "Home created 3.0 times more chance quality." })
    }

    @Test
    fun `chance quality sentence is skipped when the ratio is not notable`() {
        val shots = listOf(
            fakeShot(team = "Home", myXg = 1.0f),
            fakeShot(team = "Away", myXg = 0.8f)
        )
        val result = MatchSummarySelector.select(MATCH, shots, emptyList()) as MatchSummaryUiModel.Available
        assertTrue(result.sentences.none { it.contains("times more chance quality") })
    }

    @Test
    fun `a team with no xG at all gets the no-chances sentence instead of a ratio`() {
        val shots = listOf(
            fakeShot(team = "Home", myXg = 0.6f),
            fakeShot(team = "Away", myXg = 0f)
        )
        val result = MatchSummarySelector.select(MATCH, shots, emptyList()) as MatchSummaryUiModel.Available
        assertTrue(result.sentences.any { it == "Away created no chances of note." })
        assertTrue(result.sentences.none { it.contains("times more chance quality") })
    }

    @Test
    fun `best chance sentence names the highest-xG shot, its player, minute and outcome`() {
        val shots = listOf(
            fakeShot(team = "Home", player = "Big Chance", minute = 73, myXg = 0.8f, isGoal = true),
            fakeShot(team = "Away", player = "Minor", minute = 20, myXg = 0.1f, isGoal = false)
        )
        val result = MatchSummarySelector.select(MATCH, shots, emptyList()) as MatchSummaryUiModel.Available
        assertTrue(
            result.sentences.any {
                it == "Big Chance's 73' effort for Home was the best chance of the match at 80% xG, and it was scored."
            }
        )
    }

    @Test
    fun `luck sentence is included right after best chance when a team over- or under-performed`() {
        // Six 0.05 xG shots with 3 goals: well above expectations (see GoalProbabilityCalculatorTest).
        val homeShots = List(6) { fakeShot(team = "Home", myXg = 0.05f, isGoal = it < 3) }
        // Six 0.5 xG shots with 0 goals: well below expectations.
        val awayShots = List(6) { fakeShot(team = "Away", myXg = 0.5f, isGoal = false) }
        val result = MatchSummarySelector.select(MATCH, homeShots + awayShots, emptyList()) as MatchSummaryUiModel.Available

        val bestChanceIndex = result.sentences.indexOfFirst { it.contains("best chance of the match") }
        val homeLuckIndex = result.sentences.indexOfFirst { it.startsWith("Home:") }
        val awayLuckIndex = result.sentences.indexOfFirst { it.startsWith("Away:") }

        assertTrue(bestChanceIndex >= 0 && homeLuckIndex > bestChanceIndex)
        assertTrue(awayLuckIndex > homeLuckIndex)
        assertTrue(result.sentences[homeLuckIndex].contains("Scored more than expected"))
        assertTrue(result.sentences[awayLuckIndex].contains("Scored fewer than expected"))
    }

    @Test
    fun `luck sentence is omitted when the result was in line with expectations`() {
        val shots = List(5) { fakeShot(team = "Home", myXg = 0.2f, isGoal = it == 0) }
        val result = MatchSummarySelector.select(MATCH, shots, emptyList()) as MatchSummaryUiModel.Available
        assertTrue(result.sentences.none { it.startsWith("Home:") || it.startsWith("Away:") })
    }

    @Test
    fun `outside-the-box share sentence appears when a team's chance quality came mostly from distance`() {
        val shots = listOf(fakeShot(team = "Home", x = 50f, y = 40f, myXg = 1.0f))
        val result = MatchSummarySelector.select(MATCH, shots, emptyList()) as MatchSummaryUiModel.Available
        assertTrue(result.sentences.any { it == "Home created 100% of their chance quality from outside the box." })
    }

    @Test
    fun `direct free kick and corner share sentence uses that exact wording, not set pieces`() {
        val shots = listOf(fakeShot(team = "Home", x = 110f, y = 40f, shotType = "Free Kick", myXg = 1.0f))
        val result = MatchSummarySelector.select(MATCH, shots, emptyList()) as MatchSummaryUiModel.Available
        assertTrue(
            result.sentences.any { it == "Home created 100% of their chance quality from direct free kicks and corners." }
        )
        assertTrue(result.sentences.none { it.contains("set piece") })
    }

    @Test
    fun `possession and accuracy sentence appears only when one team clearly dominated`() {
        val shots = listOf(fakeShot(team = "Home", myXg = 0.3f))
        val dominantEvents = List(70) { fakeEvent(team = "Home", player = "P", outcome = "Complete") } +
            List(10) { fakeEvent(team = "Home", player = "P", outcome = "Incomplete") } +
            List(15) { fakeEvent(team = "Away", player = "Q", outcome = "Complete") } +
            List(5) { fakeEvent(team = "Away", player = "Q", outcome = "Incomplete") }

        val result = MatchSummarySelector.select(MATCH, shots, dominantEvents) as MatchSummaryUiModel.Available
        assertTrue(
            result.sentences.any { it == "Home dominated possession with 80% and completed 88% of their passes (vs 75% for Away)." }
        )

        val evenEvents = List(50) { fakeEvent(team = "Home", player = "P") } +
            List(50) { fakeEvent(team = "Away", player = "Q") }
        val evenResult = MatchSummarySelector.select(MATCH, shots, evenEvents) as MatchSummaryUiModel.Available
        assertTrue(evenResult.sentences.none { it.contains("dominated possession") })
    }

    @Test
    fun `top chance creator by xA is named when their key pass led to a shot`() {
        val shots = listOf(fakeShot(team = "Home", player = "Scorer", myXg = 0.4f, keyPassId = "e1"))
        val events = listOf(fakeEvent(team = "Home", player = "Creator", isShotAssist = true, statsbombEventId = "e1"))
        val result = MatchSummarySelector.select(MATCH, shots, events) as MatchSummaryUiModel.Available
        assertTrue(
            result.sentences.any { it == "Creator created the most chance quality from passes, with 0.40 xA." }
        )
    }

    @Test
    fun `manual matches have no events so passing sentences are skipped`() {
        val manualMatch = MATCH.copy(source = "manual")
        val shots = listOf(fakeShot(team = "Home", myXg = 0.3f))
        val result = MatchSummarySelector.select(manualMatch, shots, emptyList()) as MatchSummaryUiModel.Available
        assertTrue(result.sentences.none { it.contains("dominated possession") || it.contains("chance quality from passes") })
    }

    @Test
    fun `at most 5 sentences are returned, most important first`() {
        val homeShots = List(6) { fakeShot(team = "Home", x = 50f, myXg = 0.05f, isGoal = it < 3) }
        val awayShots = List(6) { fakeShot(team = "Away", x = 110f, myXg = 0.5f, isGoal = false) }
        val result = MatchSummarySelector.select(MATCH, homeShots + awayShots, emptyList()) as MatchSummaryUiModel.Available

        assertEquals(5, result.sentences.size)
        assertTrue(result.sentences.none { it.contains("outside the box") })
        assertTrue(result.sentences[3].startsWith("Home:"))
        assertTrue(result.sentences[4].startsWith("Away:"))
    }
}
