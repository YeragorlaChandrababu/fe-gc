package com.fegc.gullycricket.data.local

import android.content.Context
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CricketDatabaseMigrationTest {
    @Test
    fun migration_1_to_2_preservesExistingMatchesAndQueuesThem() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "migration-test.db"
        context.deleteDatabase(databaseName)
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(databaseName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE matches (id TEXT NOT NULL PRIMARY KEY)")
                    db.execSQL("INSERT INTO matches (id) VALUES ('match-a'), ('match-b')")
                }
                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        try {
            val database = helper.writableDatabase
            MIGRATION_1_2.migrate(database)
            database.query("SELECT id FROM matches ORDER BY id").use {
                assertTrue(it.moveToFirst())
                assertEquals("match-a", it.getString(0))
                assertTrue(it.moveToNext())
                assertEquals("match-b", it.getString(0))
                assertFalse(it.moveToNext())
            }
            database.query("SELECT matchId, revision FROM sync_outbox ORDER BY matchId").use {
                assertTrue(it.moveToFirst())
                assertEquals("match-a", it.getString(0))
                assertEquals(1L, it.getLong(1))
                assertTrue(it.moveToNext())
                assertEquals("match-b", it.getString(0))
                assertEquals(1L, it.getLong(1))
                assertFalse(it.moveToNext())
            }
        } finally {
            helper.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun migration_2_to_3_preservesMatchesAndLeavesLegacyOwnershipUnassigned() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "migration-v2-v3-test.db"
        context.deleteDatabase(databaseName)
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(databaseName)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE matches (id TEXT NOT NULL PRIMARY KEY)")
                    db.execSQL("INSERT INTO matches (id) VALUES ('legacy-match')")
                }
                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int
                ) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(configuration)
        try {
            val database = helper.writableDatabase
            MIGRATION_2_3.migrate(database)
            database.query("SELECT id, ownerUid FROM matches").use {
                assertTrue(it.moveToFirst())
                assertEquals("legacy-match", it.getString(0))
                assertTrue(it.isNull(1))
                assertFalse(it.moveToNext())
            }
        } finally {
            helper.close()
            context.deleteDatabase(databaseName)
        }
    }

}
