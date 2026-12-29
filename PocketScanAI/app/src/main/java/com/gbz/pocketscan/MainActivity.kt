package com.gbz.pocketscan

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gbz.pocketscan.data.repository.AppSettings
import com.gbz.pocketscan.ui.navigation.AppNavGraph
import com.gbz.pocketscan.ui.theme.PocketScanTheme
import com.gbz.pocketscan.ui.theme.resolveDarkTheme

/** FragmentActivity (not just ComponentActivity) is required by androidx.biometric's BiometricPrompt. */
class MainActivity : FragmentActivity() {

    private val container: AppContainer get() = (application as PocketScanApp).container
    private var settingsReady by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !settingsReady }
        enableEdgeToEdge()

        setContent {
            val settings by container.preferences.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            LaunchedEffect(Unit) { container.preferences.settingsSnapshot(); settingsReady = true }
            val dark = resolveDarkTheme(settings.themeMode)
            val activity = LocalContext.current as ComponentActivity
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            CompositionLocalProvider(LocalContainer provides container) {
                PocketScanTheme(darkTheme = dark) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        AppNavGraph()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        container.vaultSession.onAppForegrounded()
    }

    override fun onStop() {
        super.onStop()
        // Vault auto-lock whenever the app leaves the foreground (see VaultSession for deliberate external actions).
        if (!isChangingConfigurations) container.vaultSession.onAppBackgrounded()
    }
}
