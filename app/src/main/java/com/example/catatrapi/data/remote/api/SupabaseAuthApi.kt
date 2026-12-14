package com.example.catatrapi.data.remote.api

import com.example.catatrapi.data.remote.dto.SupabaseAuthResponseDto
import com.example.catatrapi.data.remote.dto.SupabaseRecoverRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseRefreshTokenRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseResendOtpRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseSignInRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseSignUpRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseUpdateUserRequestDto
import com.example.catatrapi.data.remote.dto.SupabaseUserDto
import com.example.catatrapi.data.remote.dto.SupabaseVerifyOtpRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Url

data class SupabaseAuthConfig(
    val projectUrl: String,
    val anonKey: String,
) {
    val normalizedBaseUrl: String
        get() = projectUrl.trim().trimEnd('/')

    val isConfigured: Boolean
        get() = normalizedBaseUrl.isNotBlank() && anonKey.trim().isNotBlank()
}

/**
 * Kontrak REST API Supabase Auth (GoTrue) melalui Retrofit + OkHttp.
 * Menggunakan @Url dinamis agar aplikasi tidak crash saat konfigurasi local.properties belum diisi.
 */
interface SupabaseAuthApi {

    @POST
    suspend fun signUp(
        @Url url: String,
        @Header("apikey") apiKey: String,
        @Body body: SupabaseSignUpRequestDto,
    ): Response<SupabaseAuthResponseDto>

    @POST
    suspend fun signInWithPassword(
        @Url url: String,
        @Header("apikey") apiKey: String,
        @Body body: SupabaseSignInRequestDto,
    ): Response<SupabaseAuthResponseDto>

    @POST
    suspend fun refreshSession(
        @Url url: String,
        @Header("apikey") apiKey: String,
        @Body body: SupabaseRefreshTokenRequestDto,
    ): Response<SupabaseAuthResponseDto>

    @PUT
    suspend fun updateUser(
        @Url url: String,
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearerAccessToken: String,
        @Body body: SupabaseUpdateUserRequestDto,
    ): Response<SupabaseUserDto>

    @POST
    suspend fun verifyOtp(
        @Url url: String,
        @Header("apikey") apiKey: String,
        @Body body: SupabaseVerifyOtpRequestDto,
    ): Response<SupabaseAuthResponseDto>

    @POST
    suspend fun resendOtp(
        @Url url: String,
        @Header("apikey") apiKey: String,
        @Body body: SupabaseResendOtpRequestDto,
    ): Response<Unit>

    @POST
    suspend fun recoverPassword(
        @Url url: String,
        @Header("apikey") apiKey: String,
        @Body body: SupabaseRecoverRequestDto,
    ): Response<Unit>

    @POST
    suspend fun logout(
        @Url url: String,
        @Header("apikey") apiKey: String,
        @Header("Authorization") bearerAccessToken: String,
    ): Response<Unit>
}
