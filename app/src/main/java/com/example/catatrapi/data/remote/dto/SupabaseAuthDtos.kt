package com.example.catatrapi.data.remote.dto

import com.google.gson.annotations.SerializedName

data class SupabaseSignUpRequestDto(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
    @SerializedName("data") val data: Map<String, String>,
)

data class SupabaseSignInRequestDto(
    @SerializedName("email") val email: String,
    @SerializedName("password") val password: String,
)

data class SupabaseRefreshTokenRequestDto(
    @SerializedName("refresh_token") val refreshToken: String,
)

data class SupabaseUpdateUserRequestDto(
    @SerializedName("email") val email: String? = null,
    @SerializedName("password") val password: String? = null,
    @SerializedName("data") val data: Map<String, String>? = null,
)

data class SupabaseVerifyOtpRequestDto(
    @SerializedName("type") val type: String = "signup",
    @SerializedName("email") val email: String,
    @SerializedName("token") val token: String,
)

data class SupabaseResendOtpRequestDto(
    @SerializedName("type") val type: String = "signup",
    @SerializedName("email") val email: String,
)

data class SupabaseRecoverRequestDto(
    @SerializedName("email") val email: String,
)

data class SupabaseUserDto(
    @SerializedName("id") val id: String? = null,
    @SerializedName("email") val email: String? = null,
    @SerializedName("user_metadata") val userMetadata: Map<String, Any?>? = null,
)

data class SupabaseAuthResponseDto(
    @SerializedName("access_token") val accessToken: String? = null,
    @SerializedName("refresh_token") val refreshToken: String? = null,
    @SerializedName("expires_in") val expiresIn: Long? = null,
    @SerializedName("expires_at") val expiresAt: Long? = null,
    @SerializedName("user") val user: SupabaseUserDto? = null,
    // Pada beberapa konfigurasi signup (email confirmation ON), field user langsung berada di root
    @SerializedName("id") val rootUserId: String? = null,
    @SerializedName("email") val rootEmail: String? = null,
    @SerializedName("user_metadata") val rootUserMetadata: Map<String, Any?>? = null,
)

data class SupabaseErrorDto(
    @SerializedName("error") val error: String? = null,
    @SerializedName("error_description") val errorDescription: String? = null,
    @SerializedName("msg") val msg: String? = null,
    @SerializedName("message") val message: String? = null,
    @SerializedName("error_code") val errorCode: String? = null,
)
