package com.fegc.gullycricket.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SigningFingerprintTest {
    @Test fun fingerprintsPreserveEveryByteAndLeadingZero() {
        val sha1 = formatSigningDigest(ByteArray(20) { if (it == 0) 2.toByte() else 0xff.toByte() })
        val sha256 = formatSigningDigest(ByteArray(32) { it.toByte() })
        assertEquals(59, sha1.length)
        assertEquals(95, sha256.length)
        assertTrue(sha1.startsWith("02:FF:"))
        assertTrue(sha1.matches(Regex("([0-9A-F]{2}:){19}[0-9A-F]{2}")))
        assertTrue(sha256.matches(Regex("([0-9A-F]{2}:){31}[0-9A-F]{2}")))
    }
}
