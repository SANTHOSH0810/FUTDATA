package com.santhosh.futdata.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Regression guard for MIGRATION_3_4: builds a database with the pre-migration (version 3)
 * schema by hand, seeds it with data as if it were an existing install, then opens it through
 * the real [AppDatabase] (migrations only, no destructive fallback) and checks that the old
 * data survived and the new `events` table / `shots.keyPassId` column are usable.
 */
@RunWith(AndroidJUnit4::class)
class SchemaUpgradeTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "schema_upgrade_test.db"

    @Before
    fun setUp() {
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun migration3To4PreservesDataAndAddsEventsSupport() {
        seedVersion3Database()

        val db = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
            .build()

        try {
            // Forces the lazily-opened connection, running the migration synchronously.
            val supportDb = db.openHelper.writableDatabase

            // Old data survived the migration.
            supportDb.query("SELECT fileName, homeTeam, awayTeam, source FROM matches").use { cursor ->
                assertTrue("expected the pre-existing match to survive", cursor.moveToFirst())
                assertEquals("legacy_barcelona.json", cursor.getString(0))
                assertEquals("Barcelona", cursor.getString(1))
                assertEquals("Rival", cursor.getString(2))
                assertEquals("statsbomb", cursor.getString(3))
            }
            supportDb.query("SELECT playerName, isGoal FROM shots").use { cursor ->
                assertTrue("expected the pre-existing shot to survive", cursor.moveToFirst())
                assertEquals("Legacy Shooter", cursor.getString(0))
                assertEquals(1, cursor.getInt(1))
            }

            // New column on shots.
            supportDb.query("SELECT keyPassId FROM shots").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue("pre-existing shot's keyPassId should be NULL, not missing", cursor.isNull(0))
            }

            // New events table + index exist and are usable through the real DAO.
            runBlocking {
                db.eventDao().insertEvents(
                    listOf(
                        Event(
                            matchId = 1,
                            statsbombEventId = "evt-1",
                            type = "Pass",
                            team = "Barcelona",
                            playerName = "Legacy Passer",
                            minute = 10,
                            second = 0,
                            x = 60f,
                            y = 40f,
                            endX = 70f,
                            endY = 42f,
                            outcome = "Complete",
                            recipientName = "Legacy Receiver",
                            possessionTeam = "Barcelona",
                            isShotAssist = false,
                            isGoalAssist = false
                        )
                    )
                )
            }
            supportDb.query("SELECT COUNT(*) FROM events WHERE matchId = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            supportDb.query(
                "SELECT name FROM sqlite_master WHERE type = 'index' AND name = 'index_events_matchId'"
            ).use { cursor ->
                assertTrue("expected the events.matchId index to exist", cursor.moveToFirst())
            }
        } finally {
            db.close()
        }
    }

    /** Hand-built version-3 schema: matches/shots/players/import_logs as they existed before this change. */
    private fun seedVersion3Database() {
        val raw = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(dbName), null)
        raw.use {
            it.execSQL(
                "CREATE TABLE matches (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fileName` TEXT NOT NULL, `homeTeam` TEXT NOT NULL, `awayTeam` TEXT NOT NULL, `importedAt` INTEGER NOT NULL, `source` TEXT NOT NULL DEFAULT 'statsbomb')"
            )
            it.execSQL(
                "CREATE TABLE shots (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `matchId` INTEGER NOT NULL, `playerName` TEXT NOT NULL, `team` TEXT NOT NULL, `minute` INTEGER NOT NULL, `x` REAL NOT NULL, `y` REAL NOT NULL, `bodyPart` TEXT NOT NULL, `shotType` TEXT NOT NULL, `isGoal` INTEGER NOT NULL, `statsbombXg` REAL, `myXg` REAL)"
            )
            it.execSQL(
                "CREATE TABLE players (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `matchId` INTEGER NOT NULL, `playerName` TEXT NOT NULL, `team` TEXT NOT NULL, `position` TEXT)"
            )
            it.execSQL(
                "CREATE TABLE import_logs (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `fileName` TEXT NOT NULL, `importedAt` INTEGER NOT NULL, `shotsImported` INTEGER NOT NULL, `status` TEXT NOT NULL, `errorMessage` TEXT)"
            )
            it.execSQL(
                "INSERT INTO matches (fileName, homeTeam, awayTeam, importedAt, source) VALUES ('legacy_barcelona.json', 'Barcelona', 'Rival', 1000, 'statsbomb')"
            )
            it.execSQL(
                "INSERT INTO shots (matchId, playerName, team, minute, x, y, bodyPart, shotType, isGoal, statsbombXg, myXg) " +
                    "VALUES (1, 'Legacy Shooter', 'Barcelona', 55, 111.5, 52.9, 'Right Foot', 'Open Play', 1, 0.5, 0.45)"
            )
            it.version = 3
        }
    }
}
