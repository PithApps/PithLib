# theme module

Package `com.zariep.pithlib.theme`. Files: `Theme.kt`, `ThemeCodec.kt`, `Compat.kt`.

Provides a five color palette shared by all Pith apps, a light/dark/system mode, Material You defaults on Android 12+, and a text encoding for sharing themes.

## Concepts

### Slot

```kotlin
enum class Slot(val key: String, val monetTag: String)
```

| Slot | Pref key | Monet tag | Used for |
| --- | --- | --- | --- |
| `BG` | `color_bg` | `background` | Window / page background |
| `BG2` | `color_bg2` | `surface` | Bars, cards, raised surfaces |
| `FG` | `color_fg` | `foreground` | Text and icons |
| `ACCENT` | `color_accent` | `primary` | Highlights, switches, buttons |
| `ON_ACCENT` | `color_accent_fg` | `on_primary` | Text on accent |


`key` is the SharedPreferences key where the user's override is stored.

### Palette

```kotlin
class Palette(val bg: Int, val bg2: Int, val fg: Int, val accent: Int, val onAccent: Int)
operator fun Palette.get(s: Slot): Int
```

An immutable set of ARGB ints. Index it with a `Slot` (`palette[Slot.ACCENT]`).

### ThemeConfig

Per-app adapter. Override only what differs.

| Parameter | Default | Meaning |
| --- | --- | --- |
| `light` | Light palette (`#FAFAFA`, `#EEEEEE`, `#202020`, `#3F51B5`, white) | Fallback light colours |
| `dark` | Dark palette (`#121212`, `#212121`, `#EDEDED`, `#9FA8DA`, `#10163A`) | Fallback dark colours |
| `modeKey` | `"theme"` | Pref key for the mode |
| `materialDefaults` | `true` | On Android 12+, unset colours come from Material You |
| `tagAliases` | empty | Maps Monet tags stored by older app versions to current `Slot.monetTag` values |

### Stored value format

Each colour pref holds a string:

- `""`: not set, use the default
- `#RRGGBB` or `#AARRGGBB`
- `monet:<tag>`: a Material You system colour, resolved at runtime (night-aware)

Mode pref: `"system"`, `"light"` or `"dark"`. Anything else is treated as `"system"`.

## PithTheme

```kotlin
class PithTheme(val prefs: SharedPreferences, val config: ThemeConfig = ThemeConfig())
```

| Member | Description |
| --- | --- |
| `mode: String` | Current mode string from prefs |
| `isNight(c)` | `true` for dark; for `system`, follows `uiMode` night flag |
| `raw(key)` | Trimmed stored string, `""` if unset |
| `parse(c, value)` | Stored value to ARGB, or `null` if empty, invalid or the Monet colour is unavailable (API < 31) |
| `default(c, slot)` | Default for a slot: Material You when enabled and available, else `config.light`/`config.dark` |
| `color(c, slot)` | User value if valid, else `default` |
| `resolve(c)` | Whole `Palette`. Call once per screen setup, not per frame |


### Resolution order for one slot

1. Parse the stored pref (hex or `monet:`).
2. If empty/invalid/unavailable: Material You default (API 31+ and `materialDefaults`).
3. Else the `ThemeConfig` light or dark palette entry.

## ThemeCodec

Share a theme as a single line of text.

```
pith-theme:{"mode":"dark","color_bg":"","color_bg2":"#FF212121","color_fg":"","color_accent":"monet:primary","color_accent_fg":""}
```

```kotlin
ThemeCodec.encode(prefs, modeKey = "theme"): String
ThemeCodec.decode(text, prefs, modeKey = "theme"): Boolean
```

`decode` validates everything before writing: prefix, length (max 2000 characters), mode is one of `system|light|dark`, every slot is present and matches `""`, `#RRGGBB[AA]` or `monet:[a-z0-9_]{1,32}`. It returns `false` and changes nothing if any check fails. On success the values are written with `apply()`.

## Monet (internal)

`Monet.color(context, tag, night)` maps a tag to `android.R.color.system_*` resources (API 31+, otherwise `null`):

| Tag | Light | Dark |
| --- | --- | --- |
| `primary` | accent1_600 | accent1_200 |
| `on_primary` | accent1_0 | accent1_800 |
| `secondary` | accent2_600 | accent2_200 |
| `surface` | neutral1_100 | neutral1_800 |
| `background` | neutral1_10 | neutral1_900 |
| `foreground` | neutral1_900 | neutral1_100 |

## Usage

```kotlin
val theming = PithTheme(prefs) // default config
val palette = theming.resolve(context)
canvas.drawColor(palette.bg)
paint.color = palette.accent

// Custom defaults per app
val cfg = ThemeConfig(
    dark = Palette(0xFF000000.toInt(), 0xFF101010.toInt(), 0xFFFFFFFF.toInt(),
		  0xFFFFB300.toInt(), 0xFF000000.toInt()),
    materialDefaults = false
)
val theming = PithTheme(prefs, cfg)
```

Apply the mode to an Activity before `super.onCreate` by choosing the platform theme (as `SettingsActivity` does):

```kotlin
setTheme(if (theming.isNight(this))
    android.R.style.Theme_DeviceDefault_NoActionBar
else
    android.R.style.Theme_DeviceDefault_Light_NoActionBar)
```
