package com.fegc.gullycricket.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class OrganizationSyncDaoTest {
    @Test
    fun outboxIsAccountScopedAndAcknowledgesOnlyTheUploadedRevision() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val database = Room.inMemoryDatabaseBuilder(context, CricketDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = database.organizationSyncDao()
            dao.linkAndMarkPending(
                OrganizationSyncLinkEntity(
                    localId = "local-team-1",
                    organizationType = "TEAM",
                    remoteId = "cloud-team-1",
                    ownerUid = "account-a",
                    lastSyncedRevision = 0,
                    linkedAt = 100L,
                    lastSyncedAt = null
                ),
                operationToken = "initial-token"
            )

            val firstRevision = dao.getPending("account-a").single()
            assertEquals(1L, firstRevision.revision)
            assertEquals("initial-token", firstRevision.operationToken)
            assertTrue(dao.observeLinkedIds("account-a", "TEAM").first().contains("local-team-1"))
            assertTrue(dao.observeLinkedIds("account-b", "TEAM").first().isEmpty())

            assertFalse(
                dao.markPendingIfLinked("local-team-1", "TEAM", "account-b", 200L, "wrong-account-token")
            )
            assertTrue(
                dao.markPendingIfLinked("local-team-1", "TEAM", "account-a", 300L, "revision-two-token")
            )
            val secondRevision = dao.getPending("account-a").single()
            assertEquals(2L, secondRevision.revision)
            assertEquals("revision-two-token", secondRevision.operationToken)

            dao.acknowledge(firstRevision, 400L)
            assertEquals(2L, dao.getPending("account-a").single().revision)

            assertEquals(1, dao.markConflict("local-team-1", "TEAM", "account-a", 7L))
            assertTrue(dao.getPending("account-a").isEmpty())
            assertEquals(1, dao.observeConflicts("account-a").first().size)
            assertEquals(1, dao.updateRemoteVersion("local-team-1", "TEAM", "account-a", 7L))
            assertTrue(dao.observeConflicts("account-a").first().isEmpty())
            assertEquals(2L, dao.getPending("account-a").single().revision)

            dao.acknowledge(secondRevision, 500L)
            assertTrue(dao.getPending("account-a").isEmpty())
        } finally {
            database.close()
        }
    }
}
