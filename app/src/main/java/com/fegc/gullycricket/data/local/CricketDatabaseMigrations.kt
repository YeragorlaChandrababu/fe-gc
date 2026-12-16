package com.fegc.gullycricket.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds a durable dirty-match queue without changing existing match data.
 * Existing matches are queued for their first post-upgrade sync.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `sync_outbox` (
                `matchId` TEXT NOT NULL,
                `revision` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`matchId`),
                FOREIGN KEY(`matchId`) REFERENCES `matches`(`id`)
                    ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        database.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sync_outbox_updatedAt` " +
                "ON `sync_outbox` (`updatedAt`)"
        )
        database.execSQL(
            """
            INSERT INTO `sync_outbox` (`matchId`, `revision`, `updatedAt`)
            SELECT `id`, 1, 0 FROM `matches`
            """.trimIndent()
        )
    }
}


/** Adds durable Firebase ownership while leaving legacy matches unassigned. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE `matches` ADD COLUMN `ownerUid` TEXT")
    }
}


/** Adds account-scoped organization links and a revision-safe offline outbox. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("CREATE TABLE IF NOT EXISTS `organization_sync_links` (`localId` TEXT NOT NULL, `organizationType` TEXT NOT NULL, `remoteId` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `lastSyncedRevision` INTEGER NOT NULL, `linkedAt` INTEGER NOT NULL, `lastSyncedAt` INTEGER, PRIMARY KEY(`localId`, `organizationType`))")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_organization_sync_links_ownerUid` ON `organization_sync_links` (`ownerUid`)")
        database.execSQL("CREATE TABLE IF NOT EXISTS `organization_sync_outbox` (`id` TEXT NOT NULL, `localId` TEXT NOT NULL, `organizationType` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `revision` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_organization_sync_outbox_updatedAt` ON `organization_sync_outbox` (`updatedAt`)")
        database.execSQL("CREATE INDEX IF NOT EXISTS `index_organization_sync_outbox_ownerUid_organizationType` ON `organization_sync_outbox` (`ownerUid`, `organizationType`)")
    }
}


/** Persists cloud versions, conflict state and stable outbox operation tokens. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE organization_sync_links ADD COLUMN remoteVersion INTEGER NOT NULL DEFAULT 0")
        database.execSQL("ALTER TABLE organization_sync_links ADD COLUMN syncConflict INTEGER NOT NULL DEFAULT 0")
        database.execSQL("ALTER TABLE organization_sync_links ADD COLUMN conflictRemoteVersion INTEGER")
        database.execSQL("ALTER TABLE organization_sync_outbox ADD COLUMN operationToken TEXT NOT NULL DEFAULT ''")
        database.execSQL("UPDATE organization_sync_outbox SET operationToken = id || ':' || revision || ':' || updatedAt || ':' || ownerUid WHERE operationToken = ''")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
 override fun migrate(database: SupportSQLiteDatabase) {
  database.execSQL("CREATE TABLE IF NOT EXISTS tournament_fixtures (id TEXT NOT NULL, tournamentId TEXT NOT NULL, round INTEGER NOT NULL, matchNumber INTEGER NOT NULL, homeTeamId TEXT NOT NULL, homeTeamName TEXT NOT NULL, awayTeamId TEXT NOT NULL, awayTeamName TEXT NOT NULL, status TEXT NOT NULL, scheduledAtMillis INTEGER, venue TEXT NOT NULL, overs INTEGER NOT NULL, matchId TEXT, PRIMARY KEY(id), FOREIGN KEY(tournamentId) REFERENCES tournaments(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
  database.execSQL("CREATE INDEX IF NOT EXISTS index_tournament_fixtures_tournamentId ON tournament_fixtures (tournamentId)")
  database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tournament_fixtures_matchId ON tournament_fixtures (matchId)")
 }
}
