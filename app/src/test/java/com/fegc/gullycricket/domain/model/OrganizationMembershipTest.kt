package com.fegc.gullycricket.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OrganizationMembershipTest {
    @Test
    fun organizationNameIsTrimmedAndWhitespaceNormalized() {
        assertEquals("Sunday League", validateOrganizationName("  Sunday   League "))
    }

    @Test
    fun blankAndOverlongOrganizationNamesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            validateOrganizationName(" ")
        }
        assertThrows(IllegalArgumentException::class.java) {
            validateOrganizationName("x".repeat(61))
        }
    }

    @Test
    fun memberIdsAreTrimmedAndRequired() {
        assertEquals("uid-123", validateMemberUserId(" uid-123 "))
        assertThrows(IllegalArgumentException::class.java) {
            validateMemberUserId(" ")
        }
    }
}
