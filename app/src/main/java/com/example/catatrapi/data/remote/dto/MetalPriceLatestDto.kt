package com.example.catatrapi.data.remote.dto

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

/**
 * DTO respons MetalpriceAPI Latest (`GET https://api.metalpriceapi.com/v1/latest?base=USD&currencies=XAU,IDR`).
 * Menyediakan harga emas spot (`USDXAU` atau `1 / XAU`) dan kurs `IDR` per 1 USD dalam satu panggilan.
 */
data class MetalPriceLatestResponseDto(
    @SerializedName("success")
    val success: Boolean? = null,
    @SerializedName("base")
    val base: String? = null,
    @SerializedName("timestamp")
    val timestamp: Long? = null,
    @SerializedName("rates")
    val rates: Map<String, BigDecimal>? = null,
    @SerializedName("error")
    val error: MetalPriceErrorDto? = null,
)

data class MetalPriceErrorDto(
    @SerializedName("statusCode")
    val statusCode: Int? = null,
    @SerializedName("message")
    val message: String? = null,
)
