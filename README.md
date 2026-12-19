# PithLib

Small shared library for the Pith suite of Android apps: a theme, a settings screen and a settings backup format, built on the platform SDK only (no AndroidX).

| Module | Package | Purpose | Docs |
| --- | --- | --- | --- |
| `:theme` | `com.zariep.pithlib.theme` | Five colors palette, light/dark/system mode, Material You defaults, shareable theme string | [docs/theme.md](docs/theme.md) |
| `:backup` | `com.zariep.pithlib.backup` | Zip export/import of preferences and user files, with staged validation | [docs/backup.md](docs/backup.md) |
| `:settings` | `com.zariep.pithlib.settings` | Declarative settings tree, breadcrumb screen, search, backup and theme-sharing menu | [docs/settings.md](docs/settings.md) |


Read [DESIGN.md](DESIGN.md) first for the philosophy: no AndroidX, Canvas or inflated XML, breadcrumb navigation.

## Requirements

- `minSdk` 21 (the example app uses 21). Newer APIs are guarded with `Build.VERSION.SDK_INT`.
- Kotlin and Android Gradle Plugin versions equal to those in the PithLib root `build.gradle.kts`.
- Java/Kotlin toolchain 17.

## Adding PithLib to an app

PithLib is included as a composite build, typically as a git submodule.

`settings.gradle.kts` of the app:

```kotlin
rootProject.name = "myapp"
include(":app")

// Path to the PithLib submodule folder
includeBuild("pithlib")
```

`app/build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.zariep.pithlib:settings")   // also brings theme and backup
    // or only what you need:
    // implementation("com.zariep.pithlib:theme")
    // implementation("com.zariep.pithlib:backup")
}
```

Gradle substitutes the coordinates `com.zariep.pithlib:<module>` with the included build's projects (`group` is set to `com.zariep.pithlib` in the root build file).

## Quick start

### 1. Preferences holder

```kotlin
object Prefs {
    const val SHOW_HINT = "show_hint"
    fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences("myapp", Context.MODE_PRIVATE)
}
```

### 2. Settings activity

Subclass the library `SettingsActivity`, supply `prefs` and `tree`, and declare it in the manifest.

```kotlin
class SettingsActivity : com.zariep.pithlib.settings.SettingsActivity() {
    override val prefs get() = Prefs.sp(this)
    override val info = AppInfo(help = R.string.help_message, about = R.string.about_message)

    override val tree by lazy {
        SettingsTree(
            menu("root", R.string.n_root, 0,
                leaf("appearance", R.string.n_appearance, R.string.n_appearance_sum,
                    Choice("theme", R.string.s_theme, 0,
                        listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark),
                        listOf("system", "light", "dark"), "system"),
                    ColorPref(Slot.BG.key, R.string.s_color_bg),
                    ColorPref(Slot.ACCENT.key, R.string.s_color_accent)
                ),
                leaf("behavior", R.string.n_behavior, R.string.n_behavior_sum,
                    Sw(Prefs.SHOW_HINT, R.string.s_show_hint, 0, true)
                )
            )
        )
    }
}
```

```xml
<activity android:name=".SettingsActivity" android:exported="false" />
```

### 3. Use the theme on your own screens

```kotlin
override fun onResume() {
    super.onResume()
    val palette = PithTheme(Prefs.sp(this)).resolve(this)
    screen.colors = palette  // palette.bg, bg2, fg, accent, onAccent
    screen.invalidate()
}
```

A complete working app is in `examples/pithapp`.
