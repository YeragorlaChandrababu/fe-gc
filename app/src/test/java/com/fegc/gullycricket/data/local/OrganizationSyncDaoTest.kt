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
                )
            )

            val firstRevision = dao.getPending("account-a").single()
            assertEquals(1L, firstRevision.revision)
            assertTrue(dao.observeLinkedIds("account-a", "TEAM").first().contains("local-team-1"))
            assertTrue(dao.observeLinkedIds("account-b", "TEAM").first().isEmpty())

            assertFalse(
                dao.markPendingIfLinked("local-team-1", "TEAM", "account-b", 200L)
            )
            assertTrue(
                dao.markPendingIfLinked("local-team-1", "TEAM", "account-a", 300L)
            )
            val secondRevision = dao.getPending("account-a").single()
            assertEquals(2L, secondRevision.revision)

            dao.acknowledge(firstRevision, 400L)
            assertEquals(2L, dao.getPending("account-a").single().revision)

            dao.acknowledge(secondRevision, 500L)
            assertTrue(dao.getPending("account-a").isEmpty())
        } finally {
            database.close()
        }
    }
}
