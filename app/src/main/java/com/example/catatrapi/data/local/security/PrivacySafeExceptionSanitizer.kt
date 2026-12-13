package com.example.catatrapi.data.local.security

/**
 * NFR-R6 & NFR-S7: Menyaring data finansial sensitif (nominal Rupiah, catatan transaksi,
 * nilai angka panjang, dan token/kunci) dari pesan exception sebelum diteruskan ke crash reporter
 * atau log sistem.
 */
object PrivacySafeExceptionSanitizer {

    private val RUPIAH_REGEX = Regex("""(?i)\bRp\.?\s*-?\d[\d.,]*""")
    private val SENSITIVE_KV_REGEX = Regex(
        """(?i)\b(note|catatan|amount|nominal|balance|saldo|passphrase|key|apikey|token|secret)\s*[:=]\s*("[^"]*"|'[^']*'|[^,\s;)\]}]+)"""
    )
    private val LONG_NUMBER_REGEX = Regex("""\b\d[\d.,]{3,}\b""")
    private val QUOTED_TEXT_REGEX = Regex(""""[^"]{2,}"""")

    fun sanitizeMessage(rawMessage: String?): String {
        if (rawMessage.isNullOrBlank()) return "Unexpected application error"
        var sanitized = rawMessage
        sanitized = SENSITIVE_KV_REGEX.replace(sanitized) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        sanitized = RUPIAH_REGEX.replace(sanitized, "Rp[REDACTED]")
        sanitized = QUOTED_TEXT_REGEX.replace(sanitized, "\"[REDACTED]\"")
        sanitized = LONG_NUMBER_REGEX.replace(sanitized, "[NUM]")
        return sanitized
    }

    /**
     * Membungkus exception dengan salinan yang pesannya sudah disanitasi sambil mempertahankan
     * jenis kelas asal dan stack trace untuk investigasi crash tanpa kebocoran data keuangan.
     */
    fun createSanitizedThrowable(throwable: Throwable): Throwable {
        val safeMessage = "${throwable.javaClass.simpleName}: ${sanitizeMessage(throwable.message)}"
        return RuntimeException(safeMessage).apply {
            stackTrace = throwable.stackTrace
        }
    }

    /**
     * Memasang pembungkus [Thread.UncaughtExceptionHandler] global untuk memastikan pesan crash
     * tidak pernah memuat nominal, saldo, atau catatan transaksi pengguna.
     */
    fun installGlobalUncaughtExceptionSanitizer() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is SanitizingUncaughtExceptionHandler) return
        Thread.setDefaultUncaughtExceptionHandler(SanitizingUncaughtExceptionHandler(previous))
    }

    private class SanitizingUncaughtExceptionHandler(
        private val delegate: Thread.UncaughtExceptionHandler?,
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, throwable: Throwable) {
            val sanitized = createSanitizedThrowable(throwable)
            delegate?.uncaughtException(thread, sanitized)
        }
    }
}
