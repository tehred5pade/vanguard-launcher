package com.vanguard.launcher

import android.app.Application
import com.vanguard.launcher.data.prefs.SettingsRepository
import com.vanguard.launcher.data.prefs.WorkspaceRepository
import com.vanguard.launcher.data.security.SecureTokenStore
import com.vanguard.launcher.domain.apps.AppRepository
import com.vanguard.launcher.domain.apps.IconCache
import com.vanguard.launcher.domain.apps.IconPackManager
import com.vanguard.launcher.domain.fonts.FontManager
import com.vanguard.launcher.domain.gestures.GestureExecutor
import com.vanguard.launcher.domain.updater.UpdateCheckWorker
import com.vanguard.launcher.domain.widgets.VanguardWidgetHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class VanguardApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var workspaceRepository: WorkspaceRepository
        private set
    lateinit var secureTokenStore: SecureTokenStore
        private set
    lateinit var appRepository: AppRepository
        private set
    lateinit var iconPackManager: IconPackManager
        private set
    lateinit var iconCache: IconCache
        private set
    lateinit var fontManager: FontManager
        private set
    lateinit var gestureExecutor: GestureExecutor
        private set
    lateinit var widgetHost: VanguardWidgetHost
        private set

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(this)
        workspaceRepository = WorkspaceRepository(this)
        secureTokenStore = SecureTokenStore(this)
        appRepository = AppRepository(this) { removedPkg ->
            appScope.launch { workspaceRepository.pruneUninstalledPackage(removedPkg) }
        }
        iconPackManager = IconPackManager(this)
        iconCache = IconCache(this, appRepository, iconPackManager)
        fontManager = FontManager(this)
        gestureExecutor = GestureExecutor(this, appRepository)
        widgetHost = VanguardWidgetHost(this)

        // Keep WorkManager GitHub update schedule synchronized with user settings (GitHub flavor only)
        if (BuildConfig.ENABLE_SELF_UPDATE) {
            appScope.launch {
                settingsRepository.settings
                    .map { it.autoCheckUpdates to it.updateCheckIntervalHours }
                    .distinctUntilChanged()
                    .collect { (enabled, hours) ->
                        UpdateCheckWorker.syncSchedule(this@VanguardApp, enabled, hours)
                    }
            }
        } else {
            UpdateCheckWorker.syncSchedule(this@VanguardApp, enabled = false, intervalHours = 24)
        }
    }
}
