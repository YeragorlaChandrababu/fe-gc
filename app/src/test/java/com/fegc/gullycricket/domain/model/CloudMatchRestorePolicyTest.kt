package com.fegc.gullycricket.domain.model

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudMatchRestorePolicyTest {
    @Test
    fun missingLocalMatchCanBeRestoredWithoutReplacement() {
        assertTrue(canRestoreCloudMatch(false, null, "account-a", false))
    }

    @Test
    fun existingSameAccountMatchRequiresExplicitReplacement() {
        assertFalse(canRestoreCloudMatch(true, "account-a", "account-a", false))
        assertTrue(canRestoreCloudMatch(true, "account-a", "account-a", true))
    }

    @Test
    fun anotherAccountsMatchCanNeverBeReplaced() {
        assertFalse(canRestoreCloudMatch(true, "account-a", "account-b", false))
        assertFalse(canRestoreCloudMatch(true, "account-a", "account-b", true))
    }

    @Test
    fun unassignedLegacyMatchCannotBeSilentlyOverwritten() {
        assertFalse(canRestoreCloudMatch(true, null, "account-a", false))
        assertFalse(canRestoreCloudMatch(true, null, "account-a", true))
    }

    @Test
    fun blankAccountIdIsRejected() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            canRestoreCloudMatch(false, null, " ", false)
        }
    }
}
