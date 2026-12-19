# Pith Design

PithLib is the shared core of the Pith app suite. It exists so that small apps can share a settings screen, a theme and a backup format without pulling in a UI framework, Community apps should follow those rules to be accepted and listed by the Pith project.

## Principles

### Tiny sized apps, no AndroidX

Pith apps do **not** use AndroidX (no AppCompat, Material Components, ConstraintLayout, RecyclerView, Fragment, Compose, Preference, etc.). They use only the platform SDK: `android.app.Activity`, `android.view.*`, `android.widget.*`, `android.content.SharedPreferences`.

Why:

- AndroidX pulls in transitive dependencies, resources and code that R8 cannot fully remove. A "hello world" with AppCompat and Material is several MB. A platform-only app is a few hundred KB.
- Fewer dependencies means fewer version bumps, fewer breaking changes and a smaller attack surface.
- The platform already provides what a small app needs: `Activity`, `LinearLayout`, `ScrollView`, `AlertDialog`, `PopupMenu`, `SeekBar`, `Switch`.

Consequences for contributors:

- Never add an `androidx.*` or `com.google.android.material.*` dependency to PithLib or to an app.
- Platform differences are handled by hand with `Build.VERSION.SDK_INT` checks, collected in the `Compat` objects (one in `settings`, `Monet` in `theme`) instead of `ActivityCompat`/`WindowCompat`.
- Use `android.app.Activity`, not `AppCompatActivity`. Theme with the platform `Theme.DeviceDefault` family and color things yourself from the `Palette`.
- The only dependencies are the Kotlin stdlib (via the Kotlin plugin) and `org.json`, which is part of Android.
- Release builds should enable `isMinifyEnabled` and `isShrinkResources` (see `examples/pithapp`).

### QOL Features when easy to maintain and implement
(N/A for community apps), Pith suite is focused on users who wants power/QOL features while not carrying the bloat of real power apps, so the rule of thumb for accepting features is: if is easy to implement, it is welcome, if it is very hard, carry dependencies, or simply out of scope, better to create another app or directly use a more complete alternative instead of trying to model an incompatible design over the app

### Draw with Canvas, or inflate XML

For the app's own UI, Pith apps pick one of two approaches, whichever is simpler for the screen:

1. **Canvas.** A custom `View` that overrides `onDraw` and draws everything itself with `Canvas` and `Paint`. Good for games, boards, visualisations, or any screen that is mostly custom graphics. `examples/pithapp` `MainActivity` does this: one `Screen : View` draws the title, the colour slots and the button, and handles touch itself.
2. **Inflated XML.** Plain platform layouts (`LinearLayout`, `FrameLayout`, `TextView`, `Button`, ...) inflated with `setContentView(R.layout.x)`. Good for forms and lists. Use platform widgets only, no `androidx` or Material attributes.

Programmatic view building (as `SettingsActivity` does, with `LinearLayout`/`TextView` created in Kotlin) is acceptable for small, dynamic screens like settings, since it avoids a layout resource per row type.

What to avoid: view frameworks, view binding libraries, annotation processors, and large widget hierarchies. Each extra layer costs bytes and startup time.

#### Rules of thumb for Canvas screens:

- Resolve the palette **once** (`PithTheme.resolve(context)`) in `onResume` and keep it in a field. Never resolve per frame.
- Pre compute strings and reuse `Paint`/`RectF` objects, do not allocate in `onDraw`.
- Handle `performClick()` for accessibility when overriding touch handling.
- Redraw with `invalidate()` after settings change; reload prefs in `onResume`, so returning from Settings updates the screen.

### Navigation uses a breadcrumb

Pith settings screens use a **breadcrumb** (the "crumb" bar) rather than a toolbar title with a drill-down back stack. The bar shows the path from the root to the current page, for example `Settings › Appearance`.

- Every crumb is tappable and jumps straight to that level.
- Crumbs deeper than the current page stay visible but dimmed (`alpha 0.35`), so after going back one step you can go forward again by tapping.
- The bar is horizontally scrollable and auto-scrolls to keep the current crumb visible.
- Back (`←`, system back, predictive back on API 33+) moves one crumb up; at the root it finishes the activity.
- Search results display their location as the same `A › B › C` path, which reinforces the mental model.

Apps built on PithLib should keep this pattern for any nested screens they add, and not introduce their own title bar or nav drawer.

### Settings are data, not layout

A settings screen is described as a **tree of nodes and items** (`menu`, `leaf`, `Sw`, `Choice`, ...). The library renders it, searches it, backs it up and restores it. Apps do not write settings layouts. String resources are referenced by id so the UI follows the locale.

### Same look across the suite

Five colour slots (`BG`, `BG2`, `FG`, `ACCENT`, `ON_ACCENT`) are shared by every app. Themes are portable as a single text string (`pith-theme:{...}`), so a user can paste a theme from one Pith app into another. On Android 12+, defaults come from Material You (Monet) through platform resources, with no Material library.

### Backups are safe by construction

Import is two-phase: every entry is *staged* and validated first.

Only if everything succeeds are the sources *committed*. A corrupt or hostile zip cannot leave the app half-restored. Limits on entry count and size, path stripping, and type checks protect against bad input.

## Module layout

```
PithLib
├── theme    # Slot, Palette, ThemeConfig, PithTheme, ThemeCodec
├── backup   # BackupSource, PrefsSource, FilesSource, Backup
└── settings # SettingsActivity, SettingsTree/Items, SettingsSearch, dialogs, Compat
```

Apps consume it with a Gradle composite build (`includeBuild("path/to/PithLib")`) and `implementation("com.zariep.pithlib:settings")`. Keep the Android Gradle Plugin and Kotlin plugin versions in the PithLib root `build.gradle.kts` equal to the ones used by the apps.

See [README.md](README.md) for a quick start and `docs/` for per-module reference.
