package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalUserProfile
import com.example.data.local.UserPreferencesRepository
import com.example.ui.MainAppShell
import com.example.ui.theme.QingLedgerTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ui.feice.mochi.icons.MochiLucide
import ui.feice.mochi.utils.mochiEnableEdgeToEdge

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        mochiEnableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val prefsRepo = UserPreferencesRepository(applicationContext)
        setContent {
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) {
                    MochiLucide.preload(applicationContext)
                }
            }
            val profile by prefsRepo.profileFlow.collectAsStateWithLifecycle(initialValue = LocalUserProfile())
            QingLedgerTheme(
                themeMode = profile.themeMode,
                pureBlackDark = profile.pureBlackDark,
                liquidGlass = profile.liquidGlass,
            ) {
                MainAppShell()
            }
        }
    }
}
