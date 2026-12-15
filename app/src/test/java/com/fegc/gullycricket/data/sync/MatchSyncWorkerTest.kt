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
