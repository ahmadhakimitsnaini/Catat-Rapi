# CatatRapi — Spesifikasi Penyedia Market Price API (Sprint 8)

Dokumen ini menetapkan arsitektur dan pilihan penyedia *Market Price API* untuk 4 kelas aset investasi di **CatatRapi** (**IV-07**, **NFR-S6**, **NFR-S7**, dan kebijakan **Offline-First Bagian 2.5 PRD**).

---

## 1. Matriks Penyedia API per Kelas Aset

| Kelas Aset (`AssetType`) | Penyedia API | Base URL (HTTPS Wajib) | Endpoint & Autentikasi | Pemetaan Simbol & Konversi Satuan |
| :--- | :--- | :--- | :--- | :--- |
| **Saham (`STOCK`)** | **Marketstack v2** *(fallback otomatis **Tiingo** untuk saham AS)* | `https://api.marketstack.com/` *(fallback: `https://api.tiingo.com/`)* | `GET v2/eod/latest?access_key={key}&symbols={csv}` *(fallback: `GET tiingo/daily/{ticker}/prices?token={key}`)* | Ticker IDX otomatis dinormalisasi ke `*.XIDX` (`BBCA` / `BBCA.JK` $\rightarrow$ `BBCA.XIDX`). Bila `unit == "lot"`, harga per lembar dikalikan `100` (`1 lot = 100 lembar`). Jika ticker saham AS (mis. `AAPL`, `BRK-B`) tidak ditemukan di IDX Marketstack, otomatis fallback ke Tiingo dan dikonversi USD $\rightarrow$ IDR via kurs MetalpriceAPI. |
| **Kripto (`CRYPTO`)** | **CoinMarketCap Pro v2** | `https://pro-api.coinmarketcap.com/` | `GET v2/cryptocurrency/quotes/latest?symbol={csv}&convert=IDR` + header `X-CMC_PRO_API_KEY` | Semua aset kripto di-query dalam 1 panggilan *batch* langsung dalam mata uang `IDR`. Nama penuh seperti `bitcoin`/`ethereum` otomatis dipetakan ke ticker (`BTC`/`ETH`), dan duplikasi ticker dipilih berdasarkan `cmc_rank` terbaik. |
| **Emas (`GOLD`)** | **MetalpriceAPI v1** | `https://api.metalpriceapi.com/` | `GET v1/latest?api_key={key}&base=USD&currencies=XAU,IDR` | Simbol `XAU`, `GOLD`, `EMAS`, `ANTM`, `ANTAM`, `LM` dikonversi dari USD/troy ounce (`USDXAU` atau `1 / XAU`) ke IDR/gram: $\text{IDR/g} = \frac{P_{\text{XAU,USD}} \times \text{USDIDR}}{31.1034768}$. Kurs `USD/IDR` dari panggilan yang sama di-cache dalam batch untuk konversi Tiingo/saham USD. |
| **Reksadana (`MUTUAL_FUND`)** | **Tiingo Daily EOD** | `https://api.tiingo.com/` | `GET tiingo/daily/{ticker}/prices?token={key}` | Kode produk/ticker mutual fund & ETF (mis. `VFINX`, `FXAIX`, `VOO`) mengambil nilai NAB/NAV penutupan terbaru (`close`) dalam USD lalu dikonversi ke IDR memakai kurs `USD/IDR` dari MetalpriceAPI. Bila produk lokal belum tersedia/offline, harga manual terakhir tetap dipakai. |

---

## 2. Manajemen API Key

Keempat API key disimpan di `local.properties` (sudah di-ignore di `.gitignore`) dan disuntikkan saat kompilasi ke `BuildConfig` melalui `app/build.gradle.kts` (dengan fallback environment variable):

```properties
TIINGO_API_KEY=...
COINMARKETCAP_API_KEY=...
METALPRICE_API_KEY=...
MARKETSTACK_API_KEY=...
```

`NetworkModule` menyuntikkan keempat key tersebut melalui `MarketPriceApiKeys` ke `DefaultMarketPriceRemoteDataSource` sehingga tetap mudah diuji secara terisolasi.

---

## 3. Kebijakan Keamanan & Privasi Jaringan (NFR-S6 & NFR-S7)

1. **HTTPS Wajib (`NFR-S6`):**
   - `AndroidManifest.xml` menetapkan `android:usesCleartextTraffic="false"`.
   - `OkHttpClient` membatasi koneksi ke `ConnectionSpec.MODERN_TLS`.
   - `HttpsOnlyInterceptor` menolak setiap permintaan non-HTTPS sebelum meninggalkan perangkat.
2. **Zero Personal Financial Data (`NFR-S7`):**
   - Tipe input lapisan remote dibatasi oleh `MarketPriceFetchRequest(portfolioId, assetType, symbol, unit)` — saldo dompet, kuantitas kepemilikan, dan harga beli rata-rata **tidak pernah** dikirim ke jaringan.
   - `HttpsOnlyInterceptor` memblokir metode selain `GET`, menolak permintaan ber-body, dan menghapus header `Authorization`/`Cookie` (sambil tetap mengizinkan header non-sesi seperti `X-CMC_PRO_API_KEY`).

---

## 4. Arsitektur Offline-First & Hierarki Fallback (Bagian 2.5 PRD)

1. **Room sebagai Single Source of Truth (SSOT):**
   - `PortfolioRepositoryImpl.syncMarketPrices()` mengambil harga dari `MarketPriceRemoteDataSource`, lalu menyimpan hanya harga valid (`price > 0`) ke tabel `portfolios` (`last_price`, `last_price_at`, `price_source = API`) dalam satu transaksi Room.
   - UI (`PortfolioViewModel`, `PortfolioDetailViewModel`, `DashboardViewModel`, `AnalyticsViewModel`) membaca perubahan secara reaktif dari `Flow` Room.
2. **Cache HTTP OkHttp (Lapisan Tambahan):**
   - `OkHttpClient` mengaktifkan cache disk 10 MB (`market_price_http_cache`) dengan `MarketPriceCacheInterceptor` (`max-age=5 menit`) untuk respons sukses saja; respons error (`4xx`/`5xx`) tidak di-cache.
3. **Ketahanan Terhadap Kegagalan Jaringan:**
   - Kegagalan koneksi, timeout, HTTP error, atau respons harga $\le 0$ diisolasi per aset dan **tidak pernah menghapus atau menolkan** `last_price`, `last_price_at`, maupun `price_source` yang sudah tersimpan di Room.
   - Valuasi tetap mengikuti urutan fallback deterministik di `CalculatePortfolioValuationUseCase`:
     1. Harga API terbaru (`LIVE_API`)
     2. Harga API tersimpan di Room (`CACHED_API`)
     3. Harga manual terakhir (`MANUAL`)
     4. Harga beli rata-rata (`ESTIMATE`)
   - Harga berusia $> 24$ jam tetap diberi penanda *stale* (*"harga tertunda"*).
