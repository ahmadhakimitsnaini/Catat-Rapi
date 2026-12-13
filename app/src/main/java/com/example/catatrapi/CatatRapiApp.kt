package com.example.catatrapi

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.catatrapi.data.local.security.PrivacySafeExceptionSanitizer
import com.example.catatrapi.data.worker.WorkManagerScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class CatatRapiApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        // NFR-R6 & NFR-S7: Pastikan laporan crash tidak pernah memuat nominal/isi transaksi
        PrivacySafeExceptionSanitizer.installGlobalUncaughtExceptionSanitizer()
        WorkManagerScheduler.schedulePeriodicWork(this)
    }
}
