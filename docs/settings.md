# settings module

Package `com.zariep.pithlib.settings`. Files: `SettingsActivity.kt`, `SettingsTree.kt`, `SettingsSearch.kt`, `Dialogs.kt`, `Compat.kt`.

A complete settings UI built from a declarative tree, using only platform views. 

Features: 

- breadcrumb navigation
- search with jump-and-highlight dependent items
- colour pickers (custom and Material You)
- backup export/import
- help and about dialogs.

Depends on `theme` and `backup`.

## Building the tree

Titles and summaries are **string resource ids** (`0` means no summary) resolved when shown, so they follow the locale.

### Nodes

```kotlin
fun menu(id: String, title: Int, summary: Int, vararg c: Node?): Node  // has children
fun leaf(id: String, title: Int, summary: Int, vararg i: Item?): Node  // has items
```

`null` children/items are dropped, so you can write `if (cond) Sw(...) else null`. A node with children shows a list of child rows; a leaf shows its items. Node `id`s must be unique in the tree. `SettingsTree(root)` offers `find(id)` and `pathTo(id)`.

### Items

All items share `key` (pref key), `title`, `summary`, `dep` and `onChange`.

| Item | Stored as | Description |
| --- | --- | --- |
| `Header(title)` | none | Section label in accent colour |
| `Sw(key, title, summary=0, def=false, dep=null)` | Boolean | Switch row |
| `Choice(key, title, summary, entries, values, def, dep=null)` | String | Single-choice dialog; `entries` are label string ids parallel to `values` |
| `DynChoice(key, title, summary, def, options, dep=null, label)` | String | Choice whose options are computed when shown (`options(ctx)`); stored value is the option itself; `label(ctx, option)` formats it |
| `Slider(key, title, min, max, def, unit="", summary=0, dep=null)` | Int | Number field plus `SeekBar`; saved on release or when the field loses focus or confirms |
| `ColorPref(key, title, summary=0, dep=null, fallback=null)` | String | Colour row with swatch; `fallback(ctx)` is the shown colour when unset and not a theme slot |
| `Act(key, title, summary=0, run)` | none | A row that runs an action |
| `Custom(key, title, searchable=false, views)` | up to you | App-specific rows: `views(enabled)` returns `List<View>`; build rows with `row(...)` |


### Dependencies

`dep = "some_key"` greys an item out (alpha 0.4, not clickable) unless the boolean pref `some_key` is true. The default of the controlling switch is taken from the `Sw` with that key in the same leaf.

### onChange

```kotlin
Choice(...).then { toast("saved") }
```

`then` sets `onChange`, run after the user changes the item. The activity is recreated if the item is the theme mode or any `Slot` colour (so the new palette applies), otherwise the page is refreshed.

### Example

```kotlin
override val tree by lazy {
    SettingsTree(
        menu("root", R.string.n_root, 0,
            leaf("behavior", R.string.n_behavior, R.string.n_behavior_sum,
                Sw("show_hint", R.string.s_show_hint, R.string.s_show_hint_sum, true),
                Sw("hint_dim", R.string.s_hint_dim, 0, false, dep = "show_hint"),
                Slider("text_size", R.string.s_text_size, 12, 32, 18, "sp"),
                Choice("greeting", R.string.s_greeting, 0,
                    listOf(R.string.g_hello, R.string.g_hola), listOf("Hello", "Hola"), "Hello")
            )
        )
    )
}
```

## SettingsActivity

`abstract class SettingsActivity : Activity()`. Subclass it, declare it in the manifest. If your subclass has the same simple name, write the parent with its full package name (as in the example app).

### What to provide

| Member | Required | Description |
| --- | --- | --- |
| `prefs: SharedPreferences` | yes | Preferences to edit |
| `tree: SettingsTree` | yes | The settings tree (use `by lazy`) |
| `info: AppInfo` | no | Help text, about text (with one `%1$s` for the version), `sourceUrl`, `donateUrl`, `wikiUrl`. Menu entries and buttons appear only if set |
| `themeConfig: ThemeConfig` | no | Palette defaults and mode key |
| `excludedKeys: Set<String>` | no | Prefs never written to or restored from backup |
| `backupName: String` | no | Export file prefix; default is the last segment of the package name |
| `backupSources()` | no | Default is `PrefsSource(prefs, excludedKeys)`; override to add `FilesSource` etc. |
| `menuActions(): List<MenuAction>` | no | Extra entries in the ⋮ menu (`MenuAction(titleRes) { ... }`) |
| `onPageShown(node)` | no | Called after each page renders |
| `onSettingsImported()` | no | Called after a backup import or pasted theme, before the activity is recreated. Reload app state here |



### Public helpers

| Function | Description |
| --- | --- |
| `navigateTo(id, highlightKey = null)` | Go to a node by id, optionally scrolling to and flashing an item |
| `refresh()` | Re-render the current page, keeping scroll |
| `toast(text)` | Short toast |
| `row(title, summary, enabled, widget = null, click = null)` | Build a standard row; use it in `Custom` items |
| `pickFile(requestCode, type = "*/*")` | `ACTION_OPEN_DOCUMENT` launcher |
| `openUrl(url)` | View intent, toast if no app |
| `shareTheme()` | Copy `pith-theme:{...}` to the clipboard and open the share sheet |
| `pasteTheme()` | Dialog to paste a theme string; applies it, or toasts if invalid |



Launch directly to a page from elsewhere in the app:

```kotlin
startActivity(Intent(this, SettingsActivity::class.java)
    .putExtra(SettingsActivity.EXTRA_NODE, "appearance")
    .putExtra(SettingsActivity.EXTRA_KEY, "color_accent")) // optional highlight
```

### Navigation and breadcrumb

The screen keeps `fullPath` (ids from root to the deepest visited page) and `index` (the current one). The bar shows `←`, the crumb row (or the search field), and `⋮` (See [DESIGN.md](../DESIGN.md)). State (`path`, `index`) survives rotation via `onSaveInstanceState`.

`handleBack()`: if searching, close search; else if `index > 0`, go to `index - 1`; else finish. It is wired to `onBackPressed` and, on API 33+, to `OnBackInvokedDispatcher` through `Compat.onBack`.

### Menu (⋮)

Search, Export, Import, your `menuActions()`, Help (if `info.help != 0`), About (if `info.about != 0`)

### Backup flow

- **Export:** `ACTION_CREATE_DOCUMENT` creates `<backupName>_settings_<millis>.zip`. Work runs on a background thread; a toast reports success or failure.
- **Import:** `ACTION_OPEN_DOCUMENT`, then a confirmation dialog, then `Backup.import(stream, cacheDir/pith_import)` on a background thread. On success: `onSettingsImported()` then `recreate()`.
- Request codes `0x5001` and `0x5002` are reserved. If you override `onActivityResult`, call `super`.

### Colors UI

Tapping a `ColorPref` shows: **Custom** (ARGB sliders plus hex field, validated), **Material You** (API 31+: primary, on primary, secondary, surface, background, foreground), **Default** (clears the pref). The row summary shows the hex value, the Monet name, "default" or "invalid".

### Accessibility

Switch rows announce as a single switch (custom `AccessibilityDelegate`), sliders, bar buttons and the colour sliders have content descriptions.

## SettingsSearch

```kotlin
SettingsSearch.build(tree, str: (Int) -> String): List<SearchEntry>
SettingsSearch.search(index, query, limit = 50): List<SearchEntry>
```

Indexes node titles and summaries plus every keyed item (title, summary, and for `Choice` all option labels). `Header`s, keyless items and non-`searchable` `Custom` items are left out. Search is case-insensitive, all whitespace-separated tokens must appear, and results whose title contains the first token come first. Each result shows its `A › B` path. The index is built lazily from `getString`; it must be rebuilt after a language change.

## Dialogs.kt (internal)

- `Context.dp(v)`: dp to pixels.
- `sliderView(...)`: title, number field, optional unit, optional summary, `SeekBar`; values are clamped to `[min, max]`.
- `colorPicker(context, title, startColor, picked)`: dialog with a preview, ARGB seekbars and a `#AARRGGBB` field. OK stays open with an error on invalid hex.

## Compat.kt (internal)

Wraps platform differences without AndroidX:

| Function | Behaviour |
| --- | --- |
| `onBack(activity, action)` | Registers `OnBackInvokedCallback` on API 33+, no-op below; returns an unregister function |
| `systemBars(activity, barColor, lightBar, navColor, lightNav)` | Sets status/navigation bar colours and light-icon appearance via `WindowInsetsController` (API 30+) or `systemUiVisibility` (older) |
| `insets(WindowInsets)` | `[left, top, right, bottom]` including system bas, cutout and keyboard on API 30+, `systemWindowInset*` before |
| `showKeyboard(activity, view)` | `showSoftInput`, falling back to `insetsController` on API 30+ |

## Implementation notes

- The UI is built in code: root `LinearLayout` (bar plus `ScrollView`). `render()` clears `content` and re-adds rows; there is no adapter or recycler, which is fine for settings-sized lists.
- Items get `tag = item.key`, which is how search highlighting finds the row (`findViewWithTag`). The highlight is cleared after 1.5 s.
- Window insets are applied as padding to the bar and the content so the layout works edge-to-edge.
- The activity theme (`Theme.DeviceDefault[.Light].NoActionBar`) is chosen before `super.onCreate` from `PithTheme.isNight`; all other colours come from the resolved `Palette`.
