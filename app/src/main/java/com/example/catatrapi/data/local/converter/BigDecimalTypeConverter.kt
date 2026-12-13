package com.example.catatrapi.data.local.converter

import androidx.room.TypeConverter
import java.math.BigDecimal

class BigDecimalTypeConverter {
    @TypeConverter
    fun fromBigDecimal(value: BigDecimal?): String? = when {
        value == null -> null
        value.compareTo(BigDecimal.ZERO) == 0 && value.scale() == 0 -> "0"
        else -> value.toPlainString()
    }

    @TypeConverter
    fun toBigDecimal(value: String?): BigDecimal? = when (value) {
        null -> null
        "0" -> BigDecimal.ZERO
        "1" -> BigDecimal.ONE
        else -> BigDecimal(value)
    }
}