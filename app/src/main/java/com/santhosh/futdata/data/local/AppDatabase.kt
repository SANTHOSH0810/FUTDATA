package com.santhosh.futdata.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Shot::class, Match::class, ImportLog::class, Player::class, Event::class],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun shotDao(): ShotDao
    abstract fun matchDao(): MatchDao
    abstract fun importLogDao(): ImportLogDao
    abstract fun playerDao(): PlayerDao
    abstract fun eventDao(): EventDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        // internal rather than private so SchemaUpgradeTest (androidTest) can drive them directly
        // against a hand-built pre-migration database.
        internal val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE matches ADD COLUMN source TEXT NOT NULL DEFAULT 'statsbomb'")
            }
        }

        // CREATE TABLE/INDEX SQL copied verbatim from the Room-generated schema
        // (app/schemas/.../4.json) so it matches what Room expects exactly.
        internal val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `matchId` INTEGER NOT NULL, `statsbombEventId` TEXT NOT NULL, `type` TEXT NOT NULL, `team` TEXT NOT NULL, `playerName` TEXT NOT NULL, `minute` INTEGER NOT NULL, `second` INTEGER NOT NULL, `x` REAL NOT NULL, `y` REAL NOT NULL, `endX` REAL, `endY` REAL, `outcome` TEXT, `recipientName` TEXT, `possessionTeam` TEXT NOT NULL, `isShotAssist` INTEGER NOT NULL, `isGoalAssist` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_events_matchId` ON `events` (`matchId`)"
                )
                db.execSQL("ALTER TABLE shots ADD COLUMN keyPassId TEXT")
            }
        }

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "futdata.db"
                ).addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build().also { instance = it }
            }
    }
}
