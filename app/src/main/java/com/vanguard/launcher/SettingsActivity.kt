package com.vanguard.launcher

import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.vanguard.launcher.domain.display.RefreshRateController
import com.vanguard.launcher.ui.settings.SettingsNavHost
import com.vanguard.launcher.ui.theme.VanguardTheme

class SettingsActivity : ComponentActivity() {

    private lateinit var refreshRateController: RefreshRateController

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (::refreshRateController.isInitialized) {
            refreshRateController.notifyLauncherActivity()
        }
        return super.dispatchTouchEvent(ev)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        refreshRateController = RefreshRateController(this)
        window.decorView.post {
            findViewById<android.view.View>(android.R.id.content)?.let {
                refreshRateController.attachToContentView(it)
            }
        }

        val app = application as VanguardApp
        val startRoute = intent.getStringExtra(EXTRA_START_ROUTE) ?: "root"

        setContent {
            val settings by app.settingsRepository.settings.collectAsState()
            LaunchedEffect(settings.refreshRateMode) {
                refreshRateController.setRefreshRateMode(settings.refreshRateMode)
            }
            VanguardTheme(settings = settings, fontManager = app.fontManager) {
                SettingsNavHost(
                    app = app,
                    startRoute = startRoute,
                    onFinish = { finish() }
                )
            }
        }
    }

    override fun onDestroy() {
        if (::refreshRateController.isInitialized) {
            refreshRateController.detach()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_START_ROUTE = "extra_start_route"
    }
}
