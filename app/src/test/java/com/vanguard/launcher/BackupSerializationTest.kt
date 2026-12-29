package com.vanguard.launcher

import com.vanguard.launcher.data.backup.BackupManager
import com.vanguard.launcher.data.backup.RestoreResult
import com.vanguard.launcher.data.model.CustomDrawerTab
import com.vanguard.launcher.data.model.GestureAction
import com.vanguard.launcher.data.model.GestureBinding
import com.vanguard.launcher.data.model.HomeItem
import com.vanguard.launcher.data.model.HomeItemType
import com.vanguard.launcher.data.model.LauncherSettings
import com.vanguard.launcher.data.model.SearchBarPosition
import com.vanguard.launcher.data.model.WorkspaceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSerializationTest {

    @Test
    fun roundTripPreservesSettingsAndWorkspace() {
        val settings = LauncherSettings(
            homeColumns = 7,
            homeRows = 8,
            drawerBlurIntensity = 75,
            folderBlurIntensity = 60,
            drawerSearchBarPosition = SearchBarPosition.BOTTOM,
            gestureDoubleTap = GestureBinding(GestureAction.SLEEP),
            showLeftFeed = false,
            allowOverlappingWidgets = true,
            removeWidgetSizeLimit = true
        )
        val workspace = WorkspaceState(
            pageCount = 3,
            homeItems = listOf(
                HomeItem(
                    id = "app-1",
                    type = HomeItemType.APP,
                    page = 0,
                    col = 2,
                    row = 3,
                    componentKey = "com.example/Main#0",
                    packageName = "com.example",
                    activityName = "Main"
                )
            ),
            hiddenComponentKeys = setOf("com.hidden/Act#0"),
            customDrawerTabs = listOf(CustomDrawerTab(id = "t1", name = "Games", componentKeys = listOf("com.game/A#0"))),
            initialized = true
        )

        val encoded = BackupManager.encodeBackup(settings, workspace, appVersionName = "1.0.0", nowEpochMs = 12345L)
        val decoded = BackupManager.decodeAndValidateBackup(encoded)
        assertTrue(decoded is RestoreResult.Success)
        val success = decoded as RestoreResult.Success
        assertEquals(7, success.data.settings.homeColumns)
        assertEquals(8, success.data.settings.homeRows)
        assertEquals(75, success.data.settings.drawerBlurIntensity)
        assertEquals(60, success.data.settings.folderBlurIntensity)
        assertEquals(SearchBarPosition.BOTTOM, success.data.settings.drawerSearchBarPosition)
        assertEquals(GestureAction.SLEEP, success.data.settings.gestureDoubleTap.action)
        assertEquals(setOf("com.hidden/Act#0"), success.data.workspace.hiddenComponentKeys)
        assertEquals(1, success.data.workspace.customDrawerTabs.size)
    }

    @Test
    fun tamperedBackupIsRejectedBySha256Check() {
        val encoded = BackupManager.encodeBackup(LauncherSettings(), WorkspaceState(), appVersionName = "1.0.0", nowEpochMs = 100L)
        val tampered = encoded.replace("\"homeColumns\": 5", "\"homeColumns\": 9")
        val decoded = BackupManager.decodeAndValidateBackup(tampered)
        assertTrue(decoded is RestoreResult.Failure)
    }

    @Test
    fun outOfBoundsSettingsAreSanitized() {
        val bad = LauncherSettings(
            homeColumns = 99,
            homeRows = 1,
            pageIndicatorSizeDp = 40,
            drawerSearchBarTransparency = 180,
            drawerSearchBarBlurIntensity = -5,
            drawerBackgroundTransparency = 150,
            drawerBlurIntensity = 500,
            folderBackgroundTransparency = -10,
            folderBlurIntensity = -20,
            rssFeedUrls = listOf("http://insecure.example/feed", "https://valid.example/rss")
        ).sanitized()

        assertEquals(10, bad.homeColumns)
        assertEquals(3, bad.homeRows)
        assertEquals(12, bad.pageIndicatorSizeDp)
        assertEquals(100, bad.drawerSearchBarTransparency)
        assertEquals(0, bad.drawerSearchBarBlurIntensity)
        assertEquals(100, bad.drawerBackgroundTransparency)
        assertEquals(100, bad.drawerBlurIntensity)
        assertEquals(0, bad.folderBackgroundTransparency)
        assertEquals(0, bad.folderBlurIntensity)
        assertEquals(listOf("https://valid.example/rss"), bad.rssFeedUrls)
    }
}
