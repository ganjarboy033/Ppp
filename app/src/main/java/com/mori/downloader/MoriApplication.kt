package com.mori.downloader

import android.app.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class MoriApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch {
            val settings = container.settingsRepository.currentSettings()
            if (settings.autoClearHistoryDays > 0) {
                container.historyRepository.autoClearOldHistory(settings.autoClearHistoryDays)
            }
        }
    }
}
