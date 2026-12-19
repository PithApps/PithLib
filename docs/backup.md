# backup module

Package `com.zariep.pithlib.backup`. File: `Backup.kt`. 

Exports and imports app data as a single zip. The data is described by a list of `BackupSource`s. Import is two-phase (stage, then commit) so a bad file never half-restores the app.

## API

### BackupSource

```kotlin
interface BackupSource {
    fun export(zip: ZipOutputStream)
    fun accepts(entry: String): Boolean
    fun stage(entry: String, input: InputStream, staging: File)   // validate only, never touch live data
    fun commit(staging: File)                                     // apply, called once after all staging succeeded
}
```

- `export` writes this source's entries into the zip.
- `accepts` says whether a zip entry name belongs to this source. The first source that accepts an entry gets it.
- `stage` reads and validates one entry, writing anything it needs into the scratch `staging` folder or memory.
- `commit` makes the staged data live. It is only called for sources that staged at least one entry, and only if **every** entry of **every** source staged without exceptions.

### Backup

```kotlin
class Backup(sources: List<BackupSource>) {
    fun export(out: OutputStream)
    fun import(input: InputStream, staging: File)
}
```

`export` wraps `out` in a buffered `ZipOutputStream` and asks every source to write. The stream is closed.

`import`:

1. Deletes and recreates `staging` (use a folder in `cacheDir`).
2. Reads zip entries. Hard limit of **5000 entries** (`IOException("Too many entries")`). Entries no source accepts are skipped.
3. Each accepted entry goes to `source.stage`.
4. If no source accepted anything: `IOException("Nothing to import")`.
5. Calls `commit` on each used source.
6. Always deletes `staging` in `finally`.

Any exception aborts before step 5, leaving live data untouched. Run `export`/`import` off the UI thread (`SettingsActivity` does).

## PrefsSource

```kotlin
class PrefsSource(prefs: SharedPreferences, exclude: Set<String> = emptySet())
```

Stores SharedPreferences as two entries:

- `preferences.json`: all values. String sets become JSON arrays.
- `preference_types.json`: lists keys that are `float` or `long`, since JSON cannot distinguish them from other numbers.

Keys in `exclude` (private or device-specific prefs) are never written and never restored. `null` values are skipped.

**Staging:** each file is read (max 4 MiB) and parsed as JSON. Nothing is written yet.

**Commit** merges *over* the current prefs. Keys missing from the backup keep their value. For each key:

- The type comes from `preference_types.json` (`float`/`long`), otherwise from the JSON value.
- If the key already exists with a different type, it is **skipped**, because a wrong-typed value would crash the app's typed getters (`getInt` on a string, etc.).
- Exception: an existing `Float` pref accepts any JSON number, which lets backups from older versions (floats stored as plain doubles) restore correctly.
- Mapping: `String`/`Int`/`Boolean`/`Long`/`Float`; `Double` becomes float; `JSONArray` becomes a string set.
- Written with a single `editor.apply()`.

## FilesSource

```kotlin
class FilesSource(name: String, dir: File, maxBytes: Long = 64 MiB, filter: (String) -> Boolean)
```

Backs up a **flat** folder of user files (for example custom fonts or sounds), stored in the zip as `<name>/<file>`.

- `export`: every regular file in `dir` whose name passes `filter`.
- `stage`: uses only the base file name (`File(entry).name`), so path traversal like `../x` is neutralised. Skips hidden files (leading `.`) and names rejected by `filter`. Copies to `staging/<name>/<file>` with a size limit of `maxBytes` (`IOException("Backup entry too large")` if exceeded).
- `commit`: creates `dir` and copies staged files into it, overwriting same-named files. Does nothing if nothing was staged. Existing files not in the backup are kept.

## Zip layout

```
preferences.json
preference_types.json
<filesSourceName>/<file1>
<filesSourceName>/<file2>
```

## Writing your own source

```kotlin
class NotesSource(private val db: NotesDb) : BackupSource {
    private var pending: List<Note>? = null

    override fun export(zip: ZipOutputStream) {
        zip.putNextEntry(ZipEntry("notes.json"))
        zip.write(db.toJson().toByteArray())
        zip.closeEntry()
    }
    override fun accepts(entry: String) = entry == "notes.json"
    override fun stage(entry: String, input: InputStream, staging: File) {
        pending = parseAndValidate(input.readBytes())      // throw on bad data
    }
    override fun commit(staging: File) {
        pending?.let { db.replaceAll(it) }; pending = null
    }
}
```

Guidelines: validate fully in `stage`, mutate only in `commit`, clear staged state after `commit`, bound sizes of whatever you read from the zip, never trust entry paths.

## Hooking into SettingsActivity

Override `backupSources()` to add sources:

```kotlin
override fun backupSources() =
    listOf(PrefsSource(prefs, excludedKeys), FilesSource("fonts", fontsDir) { it.endsWith(".ttf") })
```
