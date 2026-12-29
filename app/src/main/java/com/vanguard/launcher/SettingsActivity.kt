package com.vanguard.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.vanguard.launcher.ui.settings.SettingsNavHost
import com.vanguard.launcher.ui.theme.VanguardTheme

class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val app = application as VanguardApp
        val startRoute = intent.getStringExtra(EXTRA_START_ROUTE) ?: "root"

        setContent {
            val settings by app.settingsRepository.settings.collectAsState()
            VanguardTheme(settings = settings, fontManager = app.fontManager) {
                SettingsNavHost(
                    app = app,
                    startRoute = startRoute,
                    onFinish = { finish() }
                )
            }
        }
    }

    companion object {
        const val EXTRA_START_ROUTE = "extra_start_route"
    }
}
