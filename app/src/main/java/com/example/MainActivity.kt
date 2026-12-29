package com.example

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.app.UiModeManager
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.LocalUserProfile
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferencesRepository
import com.example.ui.MainAppShell
import com.example.ui.theme.QingLedgerTheme
import com.example.widget.WidgetLaunchContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import ui.feice.mochi.icons.MochiLucide
import ui.feice.mochi.utils.mochiEnableEdgeToEdge

data class WidgetLaunchRequest(val token: Long, val action: String)

class MainActivity : ComponentActivity() {
    @Volatile
    private var isFirstFrameReady: Boolean = false
    private var launchEntranceTrigger by mutableStateOf(false)
    private var pendingLaunchAction by mutableStateOf<WidgetLaunchRequest?>(null)
    private var launchTokenSeq: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        mochiEnableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val isColdLaunch = savedInstanceState == null
        if (isColdLaunch) {
            captureLaunchAction(intent)
        }
        val launchStartMs = SystemClock.uptimeMillis()
        if (!isColdLaunch) {
            isFirstFrameReady = true
            launchEntranceTrigger = true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isColdLaunch) {
            installSmoothSplashExit()
        }
        if (isColdLaunch) {
            val contentView = findViewById<View>(android.R.id.content)
            contentView.viewTreeObserver.addOnPreDrawListener(
                object : ViewTreeObserver.OnPreDrawListener {
                    override fun onPreDraw(): Boolean {
                        val ready = isFirstFrameReady || (SystemClock.uptimeMillis() - launchStartMs >= MAX_SPLASH_HOLD_MS)
                        if (ready) {
                            contentView.viewTreeObserver.removeOnPreDrawListener(this)
                            launchEntranceTrigger = true
                        }
                        return ready
                    }
                },
            )
        }

        val prefsRepo = UserPreferencesRepository(applicationContext)
        setContent {
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) { MochiLucide.preload(applicationContext) }
            }
            val loadedProfile: LocalUserProfile? by prefsRepo.profileFlow.collectAsStateWithLifecycle(initialValue = null)
            val profile = loadedProfile ?: return@setContent

            val systemDark = isSystemInDarkTheme()
            val effectiveDark = when (profile.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(effectiveDark, profile.pureBlackDark) {
                val bgColor = when {
                    effectiveDark && profile.pureBlackDark -> 0xFF000000.toInt()
                    effectiveDark -> 0xFF111218.toInt()
                    else -> 0xFFF4F5FA.toInt()
                }
                window.setBackgroundDrawable(ColorDrawable(bgColor))
            }
            // Persist app-level night mode to Android 12+ WindowManager so future cold-launch splash matches in-app theme.
            LaunchedEffect(profile.themeMode) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    delay(450L)
                    val targetMode = when (profile.themeMode) {
                        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                        ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
                        ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                    }
                    runCatching {
                        getSystemService(UiModeManager::class.java)?.setApplicationNightMode(targetMode)
                    }
                }
            }

            QingLedgerTheme(
                themeMode = profile.themeMode,
                pureBlackDark = profile.pureBlackDark,
            ) {
                MainAppShell(
                    animateColdEntrance = isColdLaunch,
                    entranceTriggered = launchEntranceTrigger,
                    pendingLaunchAction = pendingLaunchAction,
                    onConsumeLaunchAction = { pendingLaunchAction = null },
                    onInitialDataReady = { isFirstFrameReady = true },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureLaunchAction(intent)
    }

    private fun captureLaunchAction(targetIntent: Intent?) {
        val action = targetIntent?.action ?: return
        if (action in WidgetLaunchContract.supportedActions) {
            launchTokenSeq += 1L
            pendingLaunchAction = WidgetLaunchRequest(token = launchTokenSeq, action = action)
        }
    }

    private fun installSmoothSplashExit() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        splashScreen.setOnExitAnimationListener { splashView ->
            launchEntranceTrigger = true
            val easeOut = PathInterpolator(0.22f, 1f, 0.36f, 1f)
            val animators = mutableListOf<Animator>()
            runCatching { splashView.iconView }.getOrNull()?.let { icon ->
                val liftPx = -18f * resources.displayMetrics.density
                animators += ObjectAnimator.ofFloat(icon, View.SCALE_X, 1f, 1.14f).apply { duration = 240L; interpolator = easeOut }
                animators += ObjectAnimator.ofFloat(icon, View.SCALE_Y, 1f, 1.14f).apply { duration = 240L; interpolator = easeOut }
                animators += ObjectAnimator.ofFloat(icon, View.TRANSLATION_Y, 0f, liftPx).apply { duration = 240L; interpolator = easeOut }
                animators += ObjectAnimator.ofFloat(icon, View.ALPHA, 1f, 0f).apply { duration = 210L; interpolator = easeOut }
            }
            animators += ObjectAnimator.ofFloat(splashView, View.ALPHA, 1f, 0f).apply {
                startDelay = 30L; duration = 320L; interpolator = easeOut
            }
            AnimatorSet().apply {
                playTogether(animators)
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) = splashView.remove()
                    override fun onAnimationCancel(animation: Animator) = splashView.remove()
                })
                start()
            }
        }
    }

    private companion object {
        const val MAX_SPLASH_HOLD_MS = 650L
    }
}
