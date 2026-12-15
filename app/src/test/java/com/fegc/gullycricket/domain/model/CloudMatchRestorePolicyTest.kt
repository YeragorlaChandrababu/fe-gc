package com.fegc.gullycricket.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudMatchRestorePolicyTest {
    @Test
    fun missingLocalMatchCanBeRestoredWithoutReplacement() {
        assertTrue(
            canRestoreCloudMatch(
                existingOwnerUid = null,
                currentUserId = "account-a",
                replaceExisting = false
            )
        )
    }

    @Test
    fun sameAccountMatchCanOnlyBeReplacedWhenExplicitlyRequested() {
        assertFalse(
            canRestoreCloudMatch(
                existingOwnerUid = "account-a",
                currentUserId = "account-a",
                replaceExisting = false
            )
        )
        assertTrue(
            canRestoreCloudMatch(
                existingOwnerUid = "account-a",
                currentUserId = "account-a",
                replaceExisting = true
            )
        )
    }

    @Test
    fun anotherAccountsMatchCanNeverBeReplaced() {
        assertFalse(
            canRestoreCloudMatch(
                existingOwnerUid = "account-a",
                currentUserId = "account-b",
                replaceExisting = false
            )
        )
        assertFalse(
            canRestoreCloudMatch(
                existingOwnerUid = "account-a",
                currentUserId = "account-b",
                replaceExisting = true
            )
        )
    }

    @Test
    fun blankAccountIdIsRejected() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            canRestoreCloudMatch(
                existingOwnerUid = null,
                currentUserId = " ",
                replaceExisting = false
            )
        }
    }
}
