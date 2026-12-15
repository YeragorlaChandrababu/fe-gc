package com.fegc.gullycricket.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UserProfileTest {
    @Test
    fun displayNameIsTrimmedAndWhitespaceIsNormalized() {
        assertEquals("Alex Morgan", validateDisplayName("  Alex   Morgan  "))
    }

    @Test
    fun blankDisplayNameIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            validateDisplayName("   ")
        }
    }

    @Test
    fun displayNameLongerThanSixtyCharactersIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            validateDisplayName("A".repeat(61))
        }
    }
}
