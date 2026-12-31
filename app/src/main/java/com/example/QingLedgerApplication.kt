package com.example

import android.app.Application
import com.example.data.LedgerPhotos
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
        val startedAt = System.currentTimeMillis()
        warmUpScope.launch {
            runCatching { MochiLucide.preload(appContext) }
        }
        warmUpScope.launch {
            runCatching {
                val db = LedgerDatabase.getInstance(appContext)
                db.openHelper.writableDatabase
                LedgerPhotos(appContext, db.ledgerDao()).recoverAfterRestart(startedAt)
            }
        }
        warmUpScope.launch {
            runCatching { UserPreferencesRepository(appContext).warmUpBootCache() }
        }
    }
}
