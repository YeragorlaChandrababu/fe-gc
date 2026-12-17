package com.fegc.gullycricket.data.sync

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fegc.gullycricket.data.local.CricketDatabase
import com.fegc.gullycricket.data.local.TeamEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GuestDataAdoptionTest {
    @Test fun adoptionIsIdempotentAndNeverReassignsAnExistingOwner() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), CricketDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            db.teamDao().insertTeam(TeamEntity("guest", "Guest team", "", "#2E7D32", null, null, 1L))
            db.teamDao().insertTeam(TeamEntity("owned", "Owned team", "", "#2E7D32", null, null, 1L))
            val dao = db.organizationSyncDao()
            dao.queueInitialBackup("owned", "TEAM", "other-account", 1L, "existing")
            adoptGuestData(db, "account-a") { true }
            val pending = dao.getPending("account-a").single()
            assertEquals("guest", pending.localId)
            adoptGuestData(db, "account-a") { true }
            assertEquals(pending.operationToken, dao.getPending("account-a").single().operationToken)
            adoptGuestData(db, "account-b") { true }
            assertTrue(dao.getPending("account-b").isEmpty())
            assertEquals("account-a", dao.getLink("guest", "TEAM")?.ownerUid)
            assertEquals("other-account", dao.getLink("owned", "TEAM")?.ownerUid)
            assertEquals("Guest team", db.teamDao().getTeam("guest")?.name)
        } finally { db.close() }
    }

    @Test fun staleAccountCannotAdoptGuestData() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(), CricketDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            db.teamDao().insertTeam(TeamEntity("guest", "Guest team", "", "#2E7D32", null, null, 1L))
            adoptGuestData(db, "account-a") { false }
            assertNull(db.organizationSyncDao().getLink("guest", "TEAM"))
            assertNotNull(db.teamDao().getTeam("guest"))
        } finally { db.close() }
    }
}
