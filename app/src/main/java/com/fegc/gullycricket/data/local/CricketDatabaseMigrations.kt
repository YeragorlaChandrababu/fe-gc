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
