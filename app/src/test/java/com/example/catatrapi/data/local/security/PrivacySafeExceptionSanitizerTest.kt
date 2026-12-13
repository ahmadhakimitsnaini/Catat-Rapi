package com.example.catatrapi.data.local.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacySafeExceptionSanitizerTest {

    @Test
    fun sanitizeMessage_redactsRupiahAmountsNotesAndSensitiveKeys() {
        val raw = "Failed saving tx amount=1250000 balance=Rp 9.500.000 note=\"Gaji bulan ini\" apikey=secret123"
        val sanitized = PrivacySafeExceptionSanitizer.sanitizeMessage(raw)

        assertFalse("Nominal tidak boleh bocor: $sanitized", sanitized.contains("1250000"))
        assertFalse("Saldo Rupiah tidak boleh bocor: $sanitized", sanitized.contains("9.500.000"))
        assertFalse("Catatan transaksi tidak boleh bocor: $sanitized", sanitized.contains("Gaji bulan ini"))
        assertFalse("API key tidak boleh bocor: $sanitized", sanitized.contains("secret123"))
        assertTrue(sanitized.contains("[REDACTED]"))
    }

    @Test
    fun sanitizeMessage_handlesNullOrBlankGracefully() {
        assertEquals("Unexpected application error", PrivacySafeExceptionSanitizer.sanitizeMessage(null))
        assertEquals("Unexpected application error", PrivacySafeExceptionSanitizer.sanitizeMessage("   "))
    }

    @Test
    fun createSanitizedThrowable_preservesStackTraceAndClassNameWithoutSensitiveData() {
        val original = IllegalStateException("Saldo tidak cukup: Rp2.500.000 untuk \"Bayar Kost\"")
        val sanitized = PrivacySafeExceptionSanitizer.createSanitizedThrowable(original)

        assertTrue(sanitized.message!!.startsWith("IllegalStateException:"))
        assertFalse(sanitized.message!!.contains("2.500.000"))
        assertFalse(sanitized.message!!.contains("Bayar Kost"))
        assertEquals(original.stackTrace.size, sanitized.stackTrace.size)
    }
}
