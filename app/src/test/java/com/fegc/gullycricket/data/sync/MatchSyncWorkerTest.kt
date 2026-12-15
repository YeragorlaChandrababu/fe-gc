package com.fegc.gullycricket.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MatchSyncWorkerTest {

    @Test
    fun missingExpectedAccount_failsWithoutRunningSync() = runBlocking {
        var syncCalled = false

        val outcome = executeMatchSync(
            expectedAccountId = null,
            currentAccountId = "account-a"
        ) {
            syncCalled = true
        }

        assertEquals(MatchSyncOutcome.FAILURE, outcome)
        assertFalse(syncCalled)
    }

    @Test
    fun signedOutAccount_skipsSyncSuccessfully() = runBlocking {
        var syncCalled = false

        val outcome = executeMatchSync(
            expectedAccountId = "account-a",
            currentAccountId = null
        ) {
            syncCalled = true
        }

        assertEquals(MatchSyncOutcome.SUCCESS, outcome)
        assertFalse(syncCalled)
    }

    @Test
    fun differentSignedInAccount_skipsStaleWork() = runBlocking {
        var syncCalled = false

        val outcome = executeMatchSync(
            expectedAccountId = "account-a",
            currentAccountId = "account-b"
        ) {
            syncCalled = true
        }

        assertEquals(MatchSyncOutcome.SUCCESS, outcome)
        assertFalse(syncCalled)
    }

    @Test
    fun matchingAccount_runsSyncAndSucceeds() = runBlocking {
        var syncCalled = false

        val outcome = executeMatchSync(
            expectedAccountId = "account-a",
            currentAccountId = "account-a"
        ) {
            syncCalled = true
        }

        assertEquals(MatchSyncOutcome.SUCCESS, outcome)
        assertTrue(syncCalled)
    }

    @Test
    fun syncException_requestsRetry() = runBlocking {
        val outcome = executeMatchSync(
            expectedAccountId = "account-a",
            currentAccountId = "account-a"
        ) {
            throw IllegalStateException("Temporary sync failure")
        }

        assertEquals(MatchSyncOutcome.RETRY, outcome)
    }


    @Test
    fun syncRunsAnotherPassWhenOutboxChangesDuringUpload() = runBlocking {
        var revision = 1L
        var syncCalls = 0
        val outcome = executeMatchSync(
            expectedAccountId = "account-a",
            currentAccountId = "account-a",
            pendingRevisions = { if (revision == 0L) emptyMap() else mapOf("match-a" to revision) }
        ) {
            syncCalls++
            revision = if (syncCalls == 1) 2L else 0L
        }
        assertEquals(MatchSyncOutcome.SUCCESS, outcome)
        assertEquals(2, syncCalls)
        assertEquals(0L, revision)
    }

    @Test
    fun unchangedPendingRevisionDoesNotLoopOnConflict() = runBlocking {
        var syncCalls = 0
        val outcome = executeMatchSync(
            expectedAccountId = "account-a",
            currentAccountId = "account-a",
            pendingRevisions = { mapOf("match-a" to 1L) }
        ) { syncCalls++ }
        assertEquals(MatchSyncOutcome.SUCCESS, outcome)
        assertEquals(1, syncCalls)
    }

    @Test
    fun syncDrainStopsAtConfiguredPassLimit() = runBlocking {
        var revision = 1L
        var syncCalls = 0
        val outcome = executeMatchSync(
            expectedAccountId = "account-a",
            currentAccountId = "account-a",
            pendingRevisions = { mapOf("match-a" to revision) },
            maxPasses = 2
        ) {
            syncCalls++
            revision++
        }
        assertEquals(MatchSyncOutcome.SUCCESS, outcome)
        assertEquals(2, syncCalls)
    }

    @Test
    fun cancellationIsPropagated() {
        assertThrows(CancellationException::class.java) {
            runBlocking {
                executeMatchSync(
                    expectedAccountId = "account-a",
                    currentAccountId = "account-a"
                ) {
                    throw CancellationException("Worker cancelled")
                }
            }
        }
    }
}
