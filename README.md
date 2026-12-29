# Vanguard Launcher

A fast, secure, strictly **dockless** Pixel-inspired Android launcher built with Kotlin & Jetpack Compose.

## Features

- **Dockless Pixel-style Home Screen**
  - Custom grid from **3–10 columns × 3–10 rows**
  - Independent horizontal & vertical icon padding, icon sizing, label toggle & label sizing
  - Optional **At a Glance** widget (date, upcoming calendar event, battery)
  - Toggleable **Left-swipe news page** (hideable by default) supporting both a built-in HTTPS RSS/Atom reader and Google Discover companion bridge hooks
  - Wallpaper & live wallpaper support with horizontal parallax scrolling
  - **Lock home screen**, toggle **Status bar** visibility, and toggle **Dark status bar icons**
  - Settable as your default Android Home launcher (`ROLE_HOME`)
- **Full Widget Support**
  - Native `AppWidgetHost` with interactive move/resize overlay
  - Toggle **Allow overlapping widgets**
  - **Rounded corners** toggle & radius slider
  - Toggle **Remove widget size limit** (1×1 up to full grid)
  - Toggle **Enforce widget resizing** (even for providers declaring `RESIZE_NONE`)
  - Configurable **Widget padding**
- **App Drawer & Folders**
  - Show/hide search bar, **Top or Bottom** search bar position, **Auto-show keyboard**, **Haptic feedback**
  - **Hide apps** with optional **Hidden apps searchable** toggle
  - **Personal & Work** profile tabs plus **Custom user-created tabs**
  - Customizable **Drawer background color**, **Drawer blur intensity slider (0–100%)**, and **Tab bar background color**
  - Drawer grid **3–10 columns**, **Row height percentage**, horizontal & top padding, icon & label sizing
  - **Folders** follow the same customization rules including **Folder background color**, **Folder blur intensity slider (0–100%)**, corner radius, grid columns, row height %, padding, icon size, and label controls
- **Appearance, Icons & Notifications**
  - **Light, Dark, or System** theme + Material You dynamic colors
  - Third-party **Icon Pack** support (`appfilter.xml`), Android 13+ **Monochrome themed icons**, per-app custom icon picker, and **Reset custom icons** button
  - **Icon shapes** (System, Circle, Squircle, Rounded Square, Teardrop, Pebble)
  - Curated fonts + **Custom `.ttf` / `.otf` font importer**
  - **Notification dots** (and optional counts) + long-press notification previews & dynamic app shortcuts
- **Gestures & Sleep Mode**
  - Configurable actions for **Double tap**, **Swipe up**, **Swipe down**, **Two-finger swipe up**, **Two-finger swipe down**, **Home button**, and **Back button**
  - 10 actions: Do nothing, Sleep, Open Recents screen, Open notification panel, Open Quick Settings, Open app drawer, Open app search, Open search, Open app, Open assistant
  - **Sleep mode**: Automatic, Accessibility service, Device admin, or Screen timeout
- **Backup & Restore + GitHub Auto-Update**
  - Versioned **SHA-256 integrity-verified** JSON backups via Storage Access Framework (secrets are never exported)
  - Automatic periodic & manual **GitHub Releases** update checks (`WorkManager`), optional Android Keystore AES-256-GCM encrypted token for private repos, SHA-256 APK verification, and scoped `FileProvider` install

## Security & Efficiency

- `android:allowBackup="false"` and HTTPS-only `network_security_config.xml`
- Minimal `AccessibilityService` with `canRetrieveWindowContent="false"` (cannot read screen text)
- XXE-hardened XML parsing for RSS feeds and icon packs
- Hardware-backed Android Keystore AES-256-GCM token encryption
- Off-main-thread icon rendering with memory-bounded `LruCache`
- R8 minification and resource shrinking enabled for release builds

## Building

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```
