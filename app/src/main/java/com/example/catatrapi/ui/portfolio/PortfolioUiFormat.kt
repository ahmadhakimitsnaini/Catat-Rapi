package com.example.catatrapi.ui.portfolio

import com.example.catatrapi.domain.model.EffectivePriceSource
import com.example.catatrapi.domain.model.Portfolio
import com.example.catatrapi.domain.model.PriceSource
import com.example.catatrapi.ui.components.CurrencyFormatter
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")

/**
 * Memformat kuantitas desimal `BigDecimal` untuk tampilan Bahasa Indonesia
 * (misal `0.0025` -> `"0,0025"`, `10.000` -> `"10"`, `1250.5` -> `"1.250,5"`).
 */
internal fun formatAssetQuantity(quantity: BigDecimal, maxFractionDigits: Int = 8): String {
    val symbols = DecimalFormatSymbols(ID_LOCALE).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    val fractionPattern = "#".repeat(maxFractionDigits.coerceAtLeast(0))
    val pattern = if (fractionPattern.isEmpty()) "#,##0" else "#,##0.$fractionPattern"
    val df = DecimalFormat(pattern, symbols).apply {
        roundingMode = RoundingMode.HALF_UP
    }
    val normalized = if (quantity.signum() == 0) BigDecimal.ZERO else quantity.stripTrailingZeros()
    return df.format(normalized)
}

/**
 * Memformat nilai nominal bertanda (+/-) untuk Floating P/L dan Realized P/L
 * (misal `+Rp150.000`, `-Rp75.000`, `Rp0`).
 */
internal fun formatSignedCurrency(amount: BigDecimal): String = when {
    amount.signum() > 0 -> "+${CurrencyFormatter.format(amount)}"
    amount.signum() < 0 -> CurrencyFormatter.format(amount)
    else -> CurrencyFormatter.format(BigDecimal.ZERO)
}

/**
 * Memformat persentase ROI bertanda (+/-) dengan 2 digit desimal dalam locale Indonesia
 * (misal `+12,50%`, `-4,25%`, `0,00%`, atau `"-"` bila belum terdefinisi).
 */
internal fun formatSignedPercent(percent: BigDecimal?): String {
    if (percent == null) return "-"
    val symbols = DecimalFormatSymbols(ID_LOCALE).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    val df = DecimalFormat("#,##0.00", symbols).apply {
        roundingMode = RoundingMode.HALF_UP
    }
    val rounded = percent.setScale(2, RoundingMode.HALF_UP)
    val prefix = when {
        rounded.signum() > 0 -> "+"
        rounded.signum() < 0 -> "-"
        else -> ""
    }
    return "$prefix${df.format(rounded.abs())}%"
}

/**
 * Menyaring input desimal dari keyboard agar hanya mengandung digit dan paling banyak
 * satu pemisah desimal (`.` atau `,`) dengan maksimal [maxFractionDigits] digit pecahan.
 */
internal fun sanitizeDecimalInput(raw: String, maxFractionDigits: Int = 8): String {
    val sb = StringBuilder()
    var hasSeparator = false
    var fractionDigits = 0
    for (ch in raw) {
        when {
            ch.isDigit() -> {
                if (hasSeparator) {
                    if (fractionDigits < maxFractionDigits) {
                        sb.append(ch)
                        fractionDigits++
                    }
                } else {
                    sb.append(ch)
                }
            }
            (ch == '.' || ch == ',') && !hasSeparator -> {
                if (sb.isEmpty()) sb.append('0')
                sb.append(ch)
                hasSeparator = true
            }
        }
    }
    return sb.toString()
}

/**
 * Mengurai string desimal (menerima `.` maupun `,` sebagai pemisah desimal) menjadi [BigDecimal].
 */
internal fun parseDecimalInput(raw: String): BigDecimal? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val normalized = trimmed.replace(',', '.')
    if (normalized == ".") return null
    return normalized.toBigDecimalOrNull()
}

internal fun priceSourceBadgeLabel(portfolio: Portfolio): String = when {
    portfolio.isEstimatedPrice -> "ESTIMATE"
    portfolio.priceSource == PriceSource.MANUAL -> "MANUAL"
    portfolio.priceSource == PriceSource.API -> "API"
    else -> "MANUAL"
}

internal fun effectivePriceSourceBadgeLabel(source: EffectivePriceSource): String = when (source) {
    EffectivePriceSource.LIVE_API, EffectivePriceSource.CACHED_API -> "API"
    EffectivePriceSource.MANUAL -> "MANUAL"
    EffectivePriceSource.ESTIMATE -> "ESTIMATE"
}
