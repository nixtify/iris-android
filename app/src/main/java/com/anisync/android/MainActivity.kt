package com.anisync.android

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import com.anisync.android.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.anisync.android.data.AppLocale
import com.anisync.android.data.AppSettings
import com.anisync.android.presentation.MainScreen
import com.anisync.android.presentation.onboarding.OnboardingScreen
import com.anisync.android.presentation.util.LocalAdaptiveInfo
import com.anisync.android.presentation.util.LocalAppSettings
import com.anisync.android.presentation.util.LocalGridColumnCount
import com.anisync.android.presentation.util.LocalGridColumnsAuto
import com.anisync.android.presentation.util.rememberAdaptiveInfo
import com.anisync.android.ui.theme.AppTheme
import com.anisync.android.ui.theme.ProvideDisplaySize
import com.anisync.android.ui.theme.applySystemBarAppearance
import com.anisync.android.ui.theme.PresetPalettes
import com.anisync.android.ui.theme.resolveDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    @Inject
    lateinit var appSettings: AppSettings

    @Inject
    lateinit var appLockManager: com.anisync.android.data.security.AppLockManager

    override fun onCreate(savedInstanceState: Bundle?) {
        // Splash hand-off and edge-to-edge setup are unchanged from AniSync (GPL-3.0).
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { splashProvider ->
            val splashView = splashProvider.view
            val fade = ObjectAnimator.ofFloat(splashView, View.ALPHA, splashView.alpha, 0f)
            val rise = ObjectAnimator.ofFloat(
                splashView, View.TRANSLATION_Y, 0f, -splashView.height * 0.04f
            )
            AnimatorSet().apply {
                playTogether(fade, rise)
                duration = 260L
                interpolator = DecelerateInterpolator()
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        splashProvider.remove()
                        applySystemBarAppearance(
                            window,
                            appSettings.themeMode.value
                                .resolveDarkTheme(applicationContext.resources.configuration)
                        )
                    }
                })
                start()
            }
        }

        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val savedLocale = appSettings.appLocale.value
        if (savedLocale != AppLocale.SYSTEM) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(savedLocale.tag)
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            lifecycleScope.launch {
                appLockManager.enabled.collect { lockEnabled ->
                    setRecentsScreenshotEnabled(!lockEnabled)
                }
            }
        }

        setContent {
            val themeMode by appSettings.themeMode.collectAsStateWithLifecycle()
            val amoledEnabled by appSettings.amoledEnabled.collectAsStateWithLifecycle()
            val selectedPaletteId by appSettings.selectedPaletteId.collectAsStateWithLifecycle()
            val customSeedColor by appSettings.customSeedColor.collectAsStateWithLifecycle()
            val paletteStyle by appSettings.paletteStyle.collectAsStateWithLifecycle()
            val gridColumnsAuto by appSettings.gridColumnsAuto.collectAsStateWithLifecycle()
            val gridColumnCount by appSettings.gridColumnCount.collectAsStateWithLifecycle()
            val typographyOverrides by appSettings.typographyOverrides.collectAsStateWithLifecycle()
            val avatarShape by appSettings.avatarShape.collectAsStateWithLifecycle()
            val avatarBackgroundEnabled by appSettings.avatarBackgroundEnabled.collectAsStateWithLifecycle()
            val disableAvatarShapeProfile by appSettings.disableAvatarShapeProfile.collectAsStateWithLifecycle()
            val displaySize by appSettings.displaySize.collectAsStateWithLifecycle()

            val useDarkTheme = themeMode.resolveDarkTheme()

            val seedColor = remember(selectedPaletteId, customSeedColor) {
                when (selectedPaletteId) {
                    "dynamic" -> null
                    "custom" -> customSeedColor
                    else -> PresetPalettes.findById(selectedPaletteId)?.seedColor
                }
            }
            val useDynamicColor = remember(selectedPaletteId) { selectedPaletteId == "dynamic" }

            ProvideDisplaySize(displaySize) {
                CompositionLocalProvider(
                    LocalAdaptiveInfo provides rememberAdaptiveInfo(),
                    LocalGridColumnsAuto provides gridColumnsAuto,
                    LocalGridColumnCount provides gridColumnCount,
                    LocalAppSettings provides appSettings,
                    com.anisync.android.ui.theme.LocalAvatarShape provides avatarShape.toComposeShape(),
                    com.anisync.android.ui.theme.LocalAvatarShapeId provides avatarShape,
                    com.anisync.android.ui.theme.LocalAvatarBackgroundEnabled provides avatarBackgroundEnabled,
                    com.anisync.android.ui.theme.LocalDisableAvatarShapeProfile provides disableAvatarShapeProfile
                ) {
                    AppTheme(
                        darkTheme = useDarkTheme,
                        dynamicColor = useDynamicColor,
                        amoled = amoledEnabled,
                        seedColor = seedColor,
                        paletteStyle = paletteStyle,
                        typographyOverrides = typographyOverrides
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                val onboardingCompleted by appSettings.onboardingCompleted
                                    .collectAsStateWithLifecycle()
                                val onboardingReplay by appSettings.onboardingReplay
                                    .collectAsStateWithLifecycle()
                                if (!onboardingCompleted || onboardingReplay) {
                                    OnboardingScreen()
                                } else {
                                    MainScreen()
                                }
                                com.anisync.android.presentation.security.AppLockGate(appLockManager)
                            }
                        }
                    }
                }
            }
        }
    }
}
