package com.example

import android.app.Application
import com.example.data.local.LedgerDatabase
import com.example.data.local.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ui.feice.mochi.icons.MochiLucide

class QingLedgerApplication : Application() {
    private val warmUpScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val appContext = applicationContext
        warmUpScope.launch {
            runCatching { MochiLucide.preload(appContext) }
        }
        warmUpScope.launch {
            runCatching { LedgerDatabase.getInstance(appContext).openHelper.writableDatabase }
        }
        warmUpScope.launch {
            runCatching { UserPreferencesRepository(appContext).warmUpBootCache() }
        }
    }
}
