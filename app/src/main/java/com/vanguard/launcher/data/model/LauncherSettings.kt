package com.vanguard.launcher.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

@Serializable
enum class IconShape(val label: String) {
    SYSTEM("System default"),
    CIRCLE("Circle"),
    SQUIRCLE("Squircle"),
    ROUNDED_SQUARE("Rounded square"),
    TEARDROP("Teardrop"),
    PEBBLE("Pebble")
}

@Serializable
enum class FontPreset(val label: String) {
    SYSTEM("System default"),
    SANS("Clean Sans"),
    SERIF("Editorial Serif"),
    MONO("Monospace"),
    ROUNDED("Rounded"),
    CUSTOM("Custom font file")
}

@Serializable
enum class SearchBarPosition(val label: String) {
    TOP("Top"),
    BOTTOM("Bottom")
}

@Serializable
enum class LeftFeedMode(val label: String) {
    RSS_FEED("Built-in RSS / News feed"),
    DISCOVER_BRIDGE("Google Discover companion bridge"),
    BOTH("RSS feed + Discover bridge")
}

@Serializable
enum class PageIndicatorStyle(val label: String) {
    DOTS("Dots"),
    SLIDING_BAR("Sliding bar"),
    PILL_DOTS("Expanding pill"),
    LINE_SEGMENTS("Line segments")
}

@Serializable
enum class RefreshRateMode(val label: String, val subtitle: String) {
    SYSTEM_DEFAULT("System default", "Let Android manage refresh rate automatically"),
    FORCED_60("Forced 60 FPS", "Lock launcher to 60 Hz"),
    FORCED_120("Forced 120 FPS", "Force 120 Hz (or closest supported up to 120 Hz)"),
    PEAK("Phone's peak refresh rate", "Always use your screen's highest supported Hz"),
    ADAPTIVE_IDLE_LOWEST(
        "Adaptive (Lowest idle → Instant peak)",
        "Drops to screen's lowest Hz when launcher pixels are static; jumps instantly to peak Hz on updates (ignores status bar)"
    )
}

@Serializable
enum class GestureAction(val label: String) {
    DO_NOTHING("Do nothing"),
    SLEEP("Sleep"),
    OPEN_RECENTS("Open Recents screen"),
    OPEN_NOTIFICATION_PANEL("Open notification panel"),
    OPEN_QUICK_SETTINGS("Open Quick Settings"),
    OPEN_APP_DRAWER("Open app drawer"),
    OPEN_APP_SEARCH("Open app search"),
    OPEN_SEARCH("Open search"),
    OPEN_APP("Open app"),
    OPEN_ASSISTANT("Open assistant")
}

@Serializable
enum class SleepMode(val label: String, val subtitle: String) {
    AUTOMATIC("Automatic", "Uses Accessibility lock first, then Device Admin, then timeout"),
    ACCESSIBILITY("Accessibility service", "Locks immediately without disabling biometrics"),
    DEVICE_ADMIN("Device admin", "Uses DevicePolicyManager lockNow()"),
    SCREEN_TIMEOUT("Screen timeout", "Dims screen until system display timeout")
}

@Immutable
@Serializable
data class GestureBinding(
    val action: GestureAction = GestureAction.DO_NOTHING,
    val targetComponent: String? = null,
    val targetLabel: String? = null
) {
    fun summary(): String = when {
        action == GestureAction.OPEN_APP && !targetLabel.isNullOrBlank() -> "Open $targetLabel"
        else -> action.label
    }
}

@Immutable
@Serializable
data class LauncherSettings(
    // Appearance & Theming
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColors: Boolean = true,
    val refreshRateMode: RefreshRateMode = RefreshRateMode.ADAPTIVE_IDLE_LOWEST,
    val iconShape: IconShape = IconShape.SQUIRCLE,
    val iconPackPackage: String? = null,
    val useMonochromeThemedIcons: Boolean = false,
    val fontPreset: FontPreset = FontPreset.SYSTEM,
    val customFontFileName: String? = null,
    val showNotificationDots: Boolean = true,
    val showNotificationCount: Boolean = false,

    // Home Screen (strictly dockless)
    val homeColumns: Int = 5,
    val homeRows: Int = 10,
    val homeIconHorizontalPaddingDp: Int = 6,
    val homeIconVerticalPaddingDp: Int = 8,
    val homeIconSizePercent: Int = 90,
    val homeShowLabels: Boolean = true,
    val homeLabelSizeSp: Int = 12,
    val lockHomeScreen: Boolean = false,
    val allowScreenRotation: Boolean = true,
    val showStatusBar: Boolean = true,
    val darkStatusBar: Boolean = false,
    val showAtAGlance: Boolean = false,
    val showLeftFeed: Boolean = false,
    val leftFeedMode: LeftFeedMode = LeftFeedMode.BOTH,
    val rssFeedUrls: List<String> = DEFAULT_RSS_FEEDS,

    // Page Indicator (show/hide + customizable styles like sliding bar)
    val showPageIndicator: Boolean = true,
    val pageIndicatorStyle: PageIndicatorStyle = PageIndicatorStyle.DOTS,
    val pageIndicatorColor: Long = 0xFFFFFFFFL,
    val pageIndicatorSizeDp: Int = 6,

    // Widgets
    val allowOverlappingWidgets: Boolean = true,
    val widgetRoundedCorners: Boolean = true,
    val widgetCornerRadiusDp: Int = 20,
    val removeWidgetSizeLimit: Boolean = false,
    val enforceWidgetResizing: Boolean = true,
    val widgetPaddingDp: Int = 6,

    // App Drawer
    val drawerShowSearchBar: Boolean = true,
    val drawerSearchBarPosition: SearchBarPosition = SearchBarPosition.TOP,
    val drawerSearchBarTransparency: Int = 10,
    val drawerSearchBarBlurIntensity: Int = 35,
    val drawerHiddenAppsSearchable: Boolean = true,
    val drawerAutoShowKeyboard: Boolean = false,
    val drawerHapticFeedback: Boolean = true,
    val drawerBackgroundColor: Long = 0xFF121318L,
    val drawerBackgroundTransparency: Int = 25,
    val drawerBlurIntensity: Int = 25,
    val drawerTabBarBackgroundColor: Long = 0xCC1C1E26L,
    val drawerShowTabs: Boolean = true,
    val drawerColumns: Int = 5,
    val drawerRowHeightPercent: Int = 80,
    val drawerHorizontalPaddingDp: Int = 12,
    val drawerTopPaddingDp: Int = 12,
    val drawerIconSizePercent: Int = 80,
    val drawerShowLabels: Boolean = true,
    val drawerLabelSizeSp: Int = 12,

    // Folders (following drawer customization rules + blur & transparency)
    val folderBackgroundColor: Long = 0xFF1A1C23L,
    val folderBackgroundTransparency: Int = 15,
    val folderBlurIntensity: Int = 50,
    val folderColumns: Int = 4,
    val folderRowHeightPercent: Int = 100,
    val folderHorizontalPaddingDp: Int = 12,
    val folderTopPaddingDp: Int = 12,
    val folderIconSizePercent: Int = 100,
    val folderShowLabels: Boolean = true,
    val folderLabelSizeSp: Int = 12,
    val folderCornerRadiusDp: Int = 24,

    // Gestures (matching user's screenshots)
    val gestureDoubleTap: GestureBinding = GestureBinding(GestureAction.DO_NOTHING),
    val gestureSwipeUp: GestureBinding = GestureBinding(GestureAction.OPEN_APP_DRAWER),
    val gestureSwipeDown: GestureBinding = GestureBinding(GestureAction.OPEN_NOTIFICATION_PANEL),
    val gestureTwoFingerSwipeUp: GestureBinding = GestureBinding(GestureAction.DO_NOTHING),
    val gestureTwoFingerSwipeDown: GestureBinding = GestureBinding(GestureAction.DO_NOTHING),
    val gestureHomeButton: GestureBinding = GestureBinding(GestureAction.DO_NOTHING),
    val gestureBackButton: GestureBinding = GestureBinding(GestureAction.DO_NOTHING),
    val sleepMode: SleepMode = SleepMode.AUTOMATIC,

    // GitHub Auto-Update
    val autoCheckUpdates: Boolean = true,
    val updateCheckIntervalHours: Int = 24,
    val lastUpdateCheckEpochMs: Long = 0L
) {
    /**
     * Clamps every numeric bound and validates feed URLs so restored backups or corrupted prefs
     * can never produce invalid grids, negative padding, or cleartext/unsafe URLs.
     */
    fun sanitized(): LauncherSettings = copy(
        homeColumns = homeColumns.coerceIn(MIN_GRID, MAX_GRID),
        homeRows = homeRows.coerceIn(MIN_GRID, MAX_GRID),
        homeIconHorizontalPaddingDp = homeIconHorizontalPaddingDp.coerceIn(0, 24),
        homeIconVerticalPaddingDp = homeIconVerticalPaddingDp.coerceIn(0, 24),
        homeIconSizePercent = homeIconSizePercent.coerceIn(60, 150),
        homeLabelSizeSp = homeLabelSizeSp.coerceIn(8, 20),
        rssFeedUrls = rssFeedUrls
            .map { it.trim() }
            .filter { it.startsWith("https://", ignoreCase = true) && it.length <= 512 }
            .distinct()
            .take(15)
            .ifEmpty { DEFAULT_RSS_FEEDS },
        pageIndicatorSizeDp = pageIndicatorSizeDp.coerceIn(4, 12),
        widgetCornerRadiusDp = widgetCornerRadiusDp.coerceIn(0, 36),
        widgetPaddingDp = widgetPaddingDp.coerceIn(0, 24),
        drawerSearchBarTransparency = drawerSearchBarTransparency.coerceIn(0, 100),
        drawerSearchBarBlurIntensity = drawerSearchBarBlurIntensity.coerceIn(0, 100),
        drawerBackgroundTransparency = drawerBackgroundTransparency.coerceIn(0, 100),
        drawerBlurIntensity = drawerBlurIntensity.coerceIn(0, 100),
        drawerColumns = drawerColumns.coerceIn(MIN_GRID, MAX_GRID),
        drawerRowHeightPercent = drawerRowHeightPercent.coerceIn(70, 150),
        drawerHorizontalPaddingDp = drawerHorizontalPaddingDp.coerceIn(0, 32),
        drawerTopPaddingDp = drawerTopPaddingDp.coerceIn(0, 48),
        drawerIconSizePercent = drawerIconSizePercent.coerceIn(60, 150),
        drawerLabelSizeSp = drawerLabelSizeSp.coerceIn(8, 20),
        folderBackgroundTransparency = folderBackgroundTransparency.coerceIn(0, 100),
        folderBlurIntensity = folderBlurIntensity.coerceIn(0, 100),
        folderColumns = folderColumns.coerceIn(MIN_GRID, MAX_GRID),
        folderRowHeightPercent = folderRowHeightPercent.coerceIn(70, 150),
        folderHorizontalPaddingDp = folderHorizontalPaddingDp.coerceIn(0, 32),
        folderTopPaddingDp = folderTopPaddingDp.coerceIn(0, 48),
        folderIconSizePercent = folderIconSizePercent.coerceIn(60, 150),
        folderLabelSizeSp = folderLabelSizeSp.coerceIn(8, 20),
        folderCornerRadiusDp = folderCornerRadiusDp.coerceIn(0, 36),
        updateCheckIntervalHours = updateCheckIntervalHours.coerceIn(6, 168)
    )

    companion object {
        const val MIN_GRID = 3
        const val MAX_GRID = 10

        val DEFAULT_RSS_FEEDS = listOf(
            "https://9to5google.com/feed/",
            "https://www.theverge.com/rss/index.xml",
            "https://feeds.arstechnica.com/arstechnica/index"
        )
    }
}
