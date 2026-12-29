package com.vanguard.launcher.domain.apps

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.net.Uri
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import com.vanguard.launcher.data.model.InstalledApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

class AppRepository(
    private val context: Context,
    private val onPackageRemoved: (String) -> Unit = {}
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager

    private val _apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val apps: StateFlow<List<InstalledApp>> = _apps.asStateFlow()

    private val _hasWorkProfile = MutableStateFlow(false)
    val hasWorkProfile: StateFlow<Boolean> = _hasWorkProfile.asStateFlow()

    private val userHandlesBySerial = ConcurrentHashMap<Long, UserHandle>()
    private val activityInfoByKey = ConcurrentHashMap<String, LauncherActivityInfo>()

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            onPackageRemoved(packageName)
            reloadApps()
        }

        override fun onPackageAdded(packageName: String, user: UserHandle) {
            reloadApps()
        }

        override fun onPackageChanged(packageName: String, user: UserHandle) {
            reloadApps()
        }

        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle, replacing: Boolean) {
            reloadApps()
        }

        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle, replacing: Boolean) {
            reloadApps()
        }
    }

    init {
        runCatching { launcherApps.registerCallback(callback) }
        reloadApps()
    }

    fun reloadApps() {
        scope.launch {
            val loaded = loadInstalledApps()
            _apps.value = loaded
        }
    }

    private suspend fun loadInstalledApps(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val myHandle = Process.myUserHandle()
        val profiles = runCatching { userManager.userProfiles }.getOrDefault(listOf(myHandle))
        var foundWork = false
        val result = ArrayList<InstalledApp>(96)
        val newActivityMap = HashMap<String, LauncherActivityInfo>()

        for (profile in profiles) {
            val serial = userManager.getSerialNumberForUser(profile)
            userHandlesBySerial[serial] = profile
            val isWork = profile != myHandle
            val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrDefault(emptyList())
            if (isWork && activities.isNotEmpty()) {
                foundWork = true
            }
            for (info in activities) {
                val pkg = info.componentName.packageName
                // Exclude Vanguard Launcher itself from cluttering the drawer
                if (pkg == context.packageName) continue
                val app = InstalledApp(
                    packageName = pkg,
                    activityName = info.componentName.className,
                    label = info.label?.toString()?.trim().orEmpty().ifBlank { pkg },
                    userSerialNumber = serial,
                    isWorkProfile = isWork
                )
                result += app
                newActivityMap[app.componentKey] = info
            }
        }
        activityInfoByKey.clear()
        activityInfoByKey.putAll(newActivityMap)
        _hasWorkProfile.value = foundWork
        result.sortWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
        result
    }

    fun getActivityInfo(componentKey: String): LauncherActivityInfo? = activityInfoByKey[componentKey]

    fun getUserHandle(serial: Long): UserHandle =
        userHandlesBySerial[serial] ?: Process.myUserHandle()

    fun findByComponentKey(key: String?): InstalledApp? {
        if (key.isNullOrBlank()) return null
        return _apps.value.firstOrNull { it.componentKey == key }
            ?: _apps.value.firstOrNull { it.flatComponent == key }
    }

    fun launchApp(app: InstalledApp): Boolean {
        return runCatching {
            val component = ComponentName(app.packageName, app.activityName)
            val handle = getUserHandle(app.userSerialNumber)
            launcherApps.startMainActivity(component, handle, null, null)
            true
        }.getOrDefault(false)
    }

    fun launchByComponentKey(componentKey: String): Boolean {
        val app = findByComponentKey(componentKey) ?: return false
        return launchApp(app)
    }

    fun openAppInfo(app: InstalledApp) {
        runCatching {
            val component = ComponentName(app.packageName, app.activityName)
            val handle = getUserHandle(app.userSerialNumber)
            launcherApps.startAppDetailsActivity(component, handle, null, null)
        }.onFailure {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", app.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun requestUninstall(app: InstalledApp) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", app.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun getAppShortcuts(app: InstalledApp): List<ShortcutInfo> {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        return runCatching {
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(app.packageName)
                setQueryFlags(
                    LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                        LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
                )
            }
            launcherApps.getShortcuts(query, getUserHandle(app.userSerialNumber))
                ?.take(4)
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    fun launchShortcut(shortcut: ShortcutInfo) {
        runCatching {
            launcherApps.startShortcut(shortcut, null, null)
        }
    }
}
