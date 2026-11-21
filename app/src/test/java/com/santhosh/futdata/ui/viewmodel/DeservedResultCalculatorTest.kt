package com.santhosh.futdata.ui.viewmodel

import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.ui.model.DeservedResultUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeservedResultCalculatorTest {

    @Test
    fun `single 0point5 xG shot gives about 50 percent home win and 50 percent draw`() {
        val shot = Shot(
            matchId = 1,
            playerName = "Test Player",
            team = "Home",
            minute = 10,
            x = 110f,
            y = 40f,
            bodyPart = "Right Foot",
            shotType = "Open Play",
            isGoal = false,
            statsbombXg = 0.5f,
            myXg = 0.5f
        )

        val result = computeDeservedResult("Home", "Away", listOf(shot))

        assertTrue(result is DeservedResultUiModel.Available)
        result as DeservedResultUiModel.Available

        assertEquals(50.0, result.homeWinPct, 3.0)
        assertEquals(50.0, result.drawPct, 3.0)
        assertEquals(0.0, result.awayWinPct, 0.5)
    }

    @Test
    fun `no shots returns NoShots`() {
        val result = computeDeservedResult("Home", "Away", emptyList())
        assertTrue(result is DeservedResultUiModel.NoShots)
    }
}
