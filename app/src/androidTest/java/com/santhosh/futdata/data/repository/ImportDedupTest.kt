package com.santhosh.futdata.data.repository

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.santhosh.futdata.data.local.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Verifies that re-importing the same StatsBomb match under a different file name (e.g. a
 * browser-renamed "15946 (1).json") replaces the existing match instead of duplicating it,
 * by matching on overlapping StatsBomb event ids rather than the file name.
 */
@RunWith(AndroidJUnit4::class)
class ImportDedupTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository = FutDataRepository(context)

    // Minimal match: 2 lineup events (for team names), 1 pass, 1 shot - all sharing fixed
    // StatsBomb event ids so a second import with the same ids is recognized as the same match.
    private val matchJson = """
        [
          {"id":"evt-1","type":{"id":35,"name":"Starting XI"},"team":{"id":1,"name":"Home Team"},
           "tactics":{"lineup":[{"player":{"id":10,"name":"Player One"},"position":{"name":"Striker"}}]}},
          {"id":"evt-2","type":{"id":35,"name":"Starting XI"},"team":{"id":2,"name":"Away Team"},
           "tactics":{"lineup":[{"player":{"id":20,"name":"Player Two"},"position":{"name":"Defender"}}]}},
          {"id":"evt-3","type":{"id":30,"name":"Pass"},"team":{"id":1,"name":"Home Team"},
           "possession_team":{"id":1,"name":"Home Team"},"player":{"id":10,"name":"Player One"},
           "minute":5,"second":10,"location":[50.0,40.0],"pass":{"end_location":[60.0,42.0]}},
          {"id":"evt-4","type":{"id":16,"name":"Shot"},"team":{"id":1,"name":"Home Team"},
           "player":{"id":10,"name":"Player One"},"minute":10,"location":[111.5,52.9],
           "shot":{"body_part":{"name":"Right Foot"},"type":{"name":"Open Play"},"outcome":{"name":"Goal"},"statsbomb_xg":0.3}}
        ]
    """.trimIndent()

    @Before
    fun clearExistingData() {
        val db = AppDatabase.getInstance(context)
        val supportDb = db.openHelper.writableDatabase
        supportDb.execSQL("DELETE FROM events")
        supportDb.execSQL("DELETE FROM shots")
        supportDb.execSQL("DELETE FROM players")
        supportDb.execSQL("DELETE FROM matches")
    }

    @Test
    fun reimportingSameMatchUnderDifferentFileNameReplacesInsteadOfDuplicating() = runBlocking<Unit> {
        val fileA = File(context.cacheDir, "15946.json").apply { writeText(matchJson) }
        val fileB = File(context.cacheDir, "15946 (1).json").apply { writeText(matchJson) }

        val firstResult = repository.importStatsBombFile(context, Uri.fromFile(fileA))
        assertTrue("first import should succeed", firstResult is ImportResult.Success)

        val db = AppDatabase.getInstance(context)
        val supportDb = db.openHelper.writableDatabase
        assertEquals(1, countRows(supportDb, "matches"))
        assertEquals(1, countRows(supportDb, "shots"))
        assertEquals(1, countRows(supportDb, "events"))

        val secondResult = repository.importStatsBombFile(context, Uri.fromFile(fileB))
        assertTrue("second import (different file name, same match) should succeed", secondResult is ImportResult.Success)

        // Still exactly one match/shot/event - replaced, not duplicated.
        assertEquals(1, countRows(supportDb, "matches"))
        assertEquals(1, countRows(supportDb, "shots"))
        assertEquals(1, countRows(supportDb, "events"))

        fileA.delete()
        fileB.delete()
    }

    private fun countRows(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Int {
        db.query("SELECT COUNT(*) FROM $table").use { cursor ->
            cursor.moveToFirst()
            return cursor.getInt(0)
        }
    }
}
