package com.example.catatrapi.di

import android.content.Context
import com.example.catatrapi.BuildConfig
import com.example.catatrapi.data.remote.api.CoinMarketCapApi
import com.example.catatrapi.data.remote.api.DefaultMarketPriceRemoteDataSource
import com.example.catatrapi.data.remote.api.HttpsOnlyInterceptor
import com.example.catatrapi.data.remote.api.MarketPriceApiKeys
import com.example.catatrapi.data.remote.api.MarketPriceCacheInterceptor
import com.example.catatrapi.data.remote.api.MarketPriceRemoteDataSource
import com.example.catatrapi.data.remote.api.MarketstackApi
import com.example.catatrapi.data.remote.api.MetalPriceApi
import com.example.catatrapi.data.remote.api.SupabaseAuthApi
import com.example.catatrapi.data.remote.api.SupabaseAuthConfig
import com.example.catatrapi.data.remote.api.TiingoApi
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import okhttp3.Cache
import okhttp3.ConnectionSpec
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

/**
 * Modul Hilt untuk lapisan jaringan Market Price API (Sprint 8 — IV-07, NFR-S6, NFR-S7).
 *
 * Kebijakan keamanan & performa:
 * - HTTPS wajib (TLS modern via [ConnectionSpec.MODERN_TLS] + [HttpsOnlyInterceptor]).
 * - HTTP Cache lokal 10 MB sebagai lapisan tambahan; Room tetap Single Source of Truth.
 * - API key dibaca dari `local.properties` -> `BuildConfig` agar tidak di-commit ke Git.
 * - Hanya metode GET simbol aset publik, tanpa pengiriman data keuangan pribadi.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    private const val HTTP_CACHE_DIR_NAME = "market_price_http_cache"
    private const val HTTP_CACHE_SIZE_BYTES: Long = 10L * 1024L * 1024L // 10 MB
    private const val NETWORK_TIMEOUT_SECONDS: Long = 15L

    @Provides
    @Singleton
    fun provideGson(): Gson = GsonBuilder().create()

    @Provides
    @Singleton
    fun provideMarketPriceApiKeys(): MarketPriceApiKeys = MarketPriceApiKeys(
        marketstackApiKey = BuildConfig.MARKETSTACK_API_KEY,
        tiingoApiKey = BuildConfig.TIINGO_API_KEY,
        coinMarketCapApiKey = BuildConfig.COINMARKETCAP_API_KEY,
        metalPriceApiKey = BuildConfig.METALPRICE_API_KEY,
    )

    @Provides
    @Singleton
    fun provideMarketPriceHttpCache(
        @ApplicationContext context: Context,
    ): Cache = Cache(
        directory = File(context.cacheDir, HTTP_CACHE_DIR_NAME),
        maxSize = HTTP_CACHE_SIZE_BYTES,
    )

    @Provides
    @Singleton
    fun provideMarketPriceOkHttpClient(
        cache: Cache,
    ): OkHttpClient = OkHttpClient.Builder()
        .cache(cache)
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .addInterceptor(HttpsOnlyInterceptor())
        .addNetworkInterceptor(MarketPriceCacheInterceptor())
        .connectTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Provides
    @Singleton
    fun provideMarketstackApi(
        okHttpClient: OkHttpClient,
        gson: Gson,
    ): MarketstackApi = Retrofit.Builder()
        .baseUrl(MarketstackApi.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(MarketstackApi::class.java)

    @Provides
    @Singleton
    fun provideTiingoApi(
        okHttpClient: OkHttpClient,
        gson: Gson,
    ): TiingoApi = Retrofit.Builder()
        .baseUrl(TiingoApi.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(TiingoApi::class.java)

    @Provides
    @Singleton
    fun provideCoinMarketCapApi(
        okHttpClient: OkHttpClient,
        gson: Gson,
    ): CoinMarketCapApi = Retrofit.Builder()
        .baseUrl(CoinMarketCapApi.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(CoinMarketCapApi::class.java)

    @Provides
    @Singleton
    fun provideMetalPriceApi(
        okHttpClient: OkHttpClient,
        gson: Gson,
    ): MetalPriceApi = Retrofit.Builder()
        .baseUrl(MetalPriceApi.BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(MetalPriceApi::class.java)

    @Provides
    @Singleton
    fun provideSupabaseAuthConfig(): SupabaseAuthConfig = SupabaseAuthConfig(
        projectUrl = BuildConfig.SUPABASE_URL,
        anonKey = BuildConfig.SUPABASE_ANON_KEY,
    )

    /**
     * OkHttpClient khusus Supabase Auth tanpa HTTP cache agar token/kredensial tidak pernah
     * tersimpan polos pada cache disk HTTP (NFR-S3, NFR-S6).
     */
    @Provides
    @Singleton
    @Named("supabaseAuth")
    fun provideSupabaseAuthOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .addInterceptor { chain ->
            val request = chain.request()
            if (!request.url.isHttps) {
                throw IOException("Koneksi non-HTTPS ditolak (NFR-S6).")
            }
            val updated = request.newBuilder()
                .header("Accept", "application/json")
                .build()
            chain.proceed(updated)
        }
        .connectTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(NETWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Provides
    @Singleton
    fun provideSupabaseAuthApi(
        @Named("supabaseAuth") okHttpClient: OkHttpClient,
        gson: Gson,
    ): SupabaseAuthApi = Retrofit.Builder()
        // Base URL placeholder karena seluruh endpoint memakai @Url dinamis dari SupabaseAuthConfig
        .baseUrl("https://supabase.co/")
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create(gson))
        .build()
        .create(SupabaseAuthApi::class.java)

    @Provides
    @Singleton
    fun provideMarketPriceRemoteDataSource(
        marketstackApi: MarketstackApi,
        tiingoApi: TiingoApi,
        coinMarketCapApi: CoinMarketCapApi,
        metalPriceApi: MetalPriceApi,
        apiKeys: MarketPriceApiKeys,
    ): MarketPriceRemoteDataSource = DefaultMarketPriceRemoteDataSource(
        marketstackApi = marketstackApi,
        tiingoApi = tiingoApi,
        coinMarketCapApi = coinMarketCapApi,
        metalPriceApi = metalPriceApi,
        apiKeys = apiKeys,
    )
}
