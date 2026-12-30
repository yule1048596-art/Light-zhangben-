package com.example.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.example.data.local.LedgerDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object LedgerWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refreshAll(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                val manager = AppWidgetManager.getInstance(appContext)
                val compactIds = manager.getAppWidgetIds(ComponentName(appContext, LedgerCompactWidgetProvider::class.java))
                val wideIds = manager.getAppWidgetIds(ComponentName(appContext, LedgerWideWidgetProvider::class.java))
                if (compactIds.isEmpty() && wideIds.isEmpty()) return@runCatching
                val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
                val snapshot = LedgerWidgetDataLoader.loadSnapshot(dao)
                if (compactIds.isNotEmpty()) {
                    val views = LedgerWidgetRenderer.buildCompactViews(appContext, snapshot)
                    manager.updateAppWidget(compactIds, views)
                }
                if (wideIds.isNotEmpty()) {
                    val views = LedgerWidgetRenderer.buildWideViews(appContext, snapshot)
                    manager.updateAppWidget(wideIds, views)
                }
            }
        }
    }

    suspend fun updateProviderWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        isWide: Boolean,
    ) {
        if (appWidgetIds.isEmpty()) return
        val appContext = context.applicationContext
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        val snapshot = LedgerWidgetDataLoader.loadSnapshot(dao)
        val views = if (isWide) {
            LedgerWidgetRenderer.buildWideViews(appContext, snapshot)
        } else {
            LedgerWidgetRenderer.buildCompactViews(appContext, snapshot)
        }
        appWidgetManager.updateAppWidget(appWidgetIds, views)
    }

    fun requestPinWidget(context: Context, wide: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val appContext = context.applicationContext
        val manager = AppWidgetManager.getInstance(appContext)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val provider = ComponentName(
            appContext,
            if (wide) LedgerWideWidgetProvider::class.java else LedgerCompactWidgetProvider::class.java,
        )
        return runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
    }
}

class LedgerCompactWidgetProvider : AppWidgetProvider() {
    private val providerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        providerScope.launch {
            try {
                runCatching { LedgerWidgetUpdater.updateProviderWidgets(context, appWidgetManager, appWidgetIds, isWide = false) }
            } finally {
                pending.finish()
            }
        }
    }
}

class LedgerWideWidgetProvider : AppWidgetProvider() {
    private val providerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        providerScope.launch {
            try {
                runCatching { LedgerWidgetUpdater.updateProviderWidgets(context, appWidgetManager, appWidgetIds, isWide = true) }
            } finally {
                pending.finish()
            }
        }
    }
}
