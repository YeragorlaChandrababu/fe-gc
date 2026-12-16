package com.fegc.gullycricket.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CricketDatabaseMigrationTest {
    @Test
    fun migration_1_to_3_preservesLegacyMatchAndValidatesCompleteRoomSchema() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "migration-v1-v3-room-test.db"
        context.deleteDatabase(databaseName)

        val legacySchema = listOf(
            "CREATE TABLE IF NOT EXISTS `matches` (`id` TEXT NOT NULL, `homeTeam` TEXT NOT NULL, `awayTeam` TEXT NOT NULL, `homeTeamId` TEXT, `awayTeamId` TEXT, `tournamentId` TEXT, `oversLimit` INTEGER NOT NULL, `wicketLimit` INTEGER NOT NULL, `venue` TEXT NOT NULL, `ballType` TEXT NOT NULL, `tossWinner` TEXT NOT NULL, `tossDecision` TEXT NOT NULL, `currentInningsNumber` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`homeTeamId`) REFERENCES `teams`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`awayTeamId`) REFERENCES `teams`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`tournamentId`) REFERENCES `tournaments`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_matches_homeTeamId` ON `matches` (`homeTeamId`)",
            "CREATE INDEX IF NOT EXISTS `index_matches_awayTeamId` ON `matches` (`awayTeamId`)",
            "CREATE INDEX IF NOT EXISTS `index_matches_tournamentId` ON `matches` (`tournamentId`)",
            "CREATE TABLE IF NOT EXISTS `innings` (`matchId` TEXT NOT NULL, `number` INTEGER NOT NULL, `battingTeam` TEXT NOT NULL, `striker` TEXT NOT NULL, `nonStriker` TEXT NOT NULL, `openingBowler` TEXT NOT NULL, `target` INTEGER, PRIMARY KEY(`matchId`, `number`))",
            "CREATE INDEX IF NOT EXISTS `index_innings_matchId` ON `innings` (`matchId`)",
            "CREATE TABLE IF NOT EXISTS `match_actions` (`matchId` TEXT NOT NULL, `inningsNumber` INTEGER NOT NULL, `sequence` INTEGER NOT NULL, `actionType` TEXT NOT NULL, `runsOffBat` INTEGER NOT NULL, `extraType` TEXT, `extraRuns` INTEGER NOT NULL, `dismissal` TEXT, `dismissedBatter` TEXT, `batterName` TEXT, `batterEnd` TEXT, `bowlerName` TEXT, PRIMARY KEY(`matchId`, `inningsNumber`, `sequence`))",
            "CREATE INDEX IF NOT EXISTS `index_match_actions_matchId` ON `match_actions` (`matchId`)",
            "CREATE TABLE IF NOT EXISTS `teams` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `location` TEXT NOT NULL, `colorHex` TEXT NOT NULL, `captainId` TEXT, `viceCaptainId` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_teams_name` ON `teams` (`name`)",
            "CREATE TABLE IF NOT EXISTS `players` (`id` TEXT NOT NULL, `teamId` TEXT NOT NULL, `name` TEXT NOT NULL, `nickname` TEXT NOT NULL, `jerseyNumber` INTEGER, `battingStyle` TEXT NOT NULL, `bowlingStyle` TEXT NOT NULL, `role` TEXT NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`teamId`) REFERENCES `teams`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_players_teamId` ON `players` (`teamId`)",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_players_teamId_jerseyNumber` ON `players` (`teamId`, `jerseyNumber`)",
            "CREATE TABLE IF NOT EXISTS `tournaments` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_tournaments_name` ON `tournaments` (`name`)",
            "CREATE TABLE IF NOT EXISTS `tournament_teams` (`tournamentId` TEXT NOT NULL, `teamId` TEXT NOT NULL, PRIMARY KEY(`tournamentId`, `teamId`), FOREIGN KEY(`tournamentId`) REFERENCES `tournaments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`teamId`) REFERENCES `teams`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_tournament_teams_teamId` ON `tournament_teams` (`teamId`)"
        )
        val legacyHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(databaseName)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        legacySchema.forEach { statement -> db.execSQL(statement) }
                        db.execSQL(
                            """
                            INSERT INTO matches (
                                id, homeTeam, awayTeam, homeTeamId, awayTeamId,
                                tournamentId, oversLimit, wicketLimit, venue, ballType,
                                tossWinner, tossDecision, currentInningsNumber, createdAt
                            ) VALUES (
                                'legacy-match', 'Warriors', 'Titans', NULL, NULL,
                                NULL, 5, 10, 'Local Ground', 'TENNIS',
                                'Warriors', 'BAT', 1, 123
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS room_master_table " +
                                "(id INTEGER PRIMARY KEY, identity_hash TEXT)"
                        )
                        db.execSQL(
                            "INSERT OR REPLACE INTO room_master_table (id, identity_hash) " +
                                "VALUES (42, '5a61e88408de49fb99b3835a726a58e9')"
                        )
                    }

                    override fun onUpgrade(
                        db: androidx.sqlite.db.SupportSQLiteDatabase,
                        oldVersion: Int,
                        newVersion: Int
                    ) = Unit
                })
                .build()
        )

        try {
            legacyHelper.writableDatabase
        } finally {
            legacyHelper.close()
        }

        val migratedDatabase = Room.databaseBuilder(
            context,
            CricketDatabase::class.java,
            databaseName
        )
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()

        try {
            val match = migratedDatabase.matchDao().getMatch("legacy-match")
            assertEquals("legacy-match", match?.id)
            assertEquals("Warriors", match?.homeTeam)
            assertNull(match?.ownerUid)

            val pending = migratedDatabase.syncOutboxDao()
                .getPendingSyncChanges("legacy-owner")
            assertEquals(0, pending.size)

            migratedDatabase.openHelper.writableDatabase.query(
                "SELECT matchId, revision, updatedAt FROM sync_outbox"
            ).use { cursor ->
                assertEquals(true, cursor.moveToFirst())
                assertEquals("legacy-match", cursor.getString(0))
                assertEquals(1L, cursor.getLong(1))
                assertEquals(0L, cursor.getLong(2))
                assertEquals(false, cursor.moveToNext())
            }

            migratedDatabase.openHelper.writableDatabase.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name IN ('organization_sync_links', 'organization_sync_outbox')").use { cursor ->
                val tables = mutableSetOf<String>()
                while (cursor.moveToNext()) tables += cursor.getString(0)
                assertEquals(setOf("organization_sync_links", "organization_sync_outbox"), tables)
            }

            migratedDatabase.openHelper.writableDatabase.query("PRAGMA table_info(organization_sync_links)").use { cursor ->
                val columns = mutableSetOf<String>()
                while (cursor.moveToNext()) columns += cursor.getString(1)
                assertTrue(columns.containsAll(setOf("remoteVersion", "syncConflict", "conflictRemoteVersion")))
            }
            migratedDatabase.openHelper.writableDatabase.query("PRAGMA table_info(organization_sync_outbox)").use { cursor ->
                val columns = mutableSetOf<String>()
                while (cursor.moveToNext()) columns += cursor.getString(1)
                assertTrue(columns.contains("operationToken"))
            }

            migratedDatabase.openHelper.writableDatabase.query("PRAGMA table_info(organization_sync_links)").use { cursor ->
                val columns = mutableSetOf<String>()
                while (cursor.moveToNext()) columns += cursor.getString(1)
                assertTrue(columns.containsAll(setOf("remoteVersion", "syncConflict", "conflictRemoteVersion")))
            }
            migratedDatabase.openHelper.writableDatabase.query("PRAGMA table_info(organization_sync_outbox)").use { cursor ->
                val columns = mutableSetOf<String>()
                while (cursor.moveToNext()) columns += cursor.getString(1)
                assertTrue(columns.contains("operationToken"))
            }

            migratedDatabase.openHelper.writableDatabase.query("PRAGMA user_version").use {
                assertEquals(true, it.moveToFirst())
                assertEquals(5, it.getInt(0))
            }
        } finally {
            migratedDatabase.close()
            context.deleteDatabase(databaseName)
        }
    }
}
