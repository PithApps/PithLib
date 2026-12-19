package com.zariep.pithlib.backup

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

interface BackupSource {
	fun export(zip: ZipOutputStream)
	fun accepts(entry: String): Boolean
	// Reads and validates one entry into [staging]. Must not touch live data.
	fun stage(entry: String, input: InputStream, staging: File)
	// Called once, only after every entry of every source was staged without errors.
	fun commit(staging: File)
}

private fun ZipOutputStream.entry(name: String, bytes: ByteArray) {
	putNextEntry(ZipEntry(name))
	write(bytes)
	closeEntry()
}

private fun InputStream.copyLimited(out: OutputStream, limit: Long) {
	val buf = ByteArray(8192)
	var total = 0L
	while (true) {
		val n = read(buf)
		if (n < 0) return
		total += n
		if (total > limit) throw IOException("Backup entry too large")
		out.write(buf, 0, n)
	}
}

/*
	SharedPreferences as preferences.json. Keys in [exclude] are never written or restored.
	float and long keys are listed in preference_types.json, since JSON cannot tell them apart.
*/
class PrefsSource(
	private val prefs: SharedPreferences,
	private val exclude: Set<String> = emptySet()
) : BackupSource {
	private var values: JSONObject? = null
	private var types = JSONObject()

	override fun export(zip: ZipOutputStream) {
		val json = JSONObject()
		val t = JSONObject()
		prefs.all.forEach { (k, v) ->
			if (k in exclude || v == null) return@forEach
			when (v) {
				is Set<*> -> json.put(k, JSONArray(v.map { it.toString() }))
				is Float -> { json.put(k, v.toDouble()); t.put(k, "float") }
				is Long -> { json.put(k, v); t.put(k, "long") }
				else -> json.put(k, v)
			}
		}
		zip.entry("preferences.json", json.toString().toByteArray())
		zip.entry("preference_types.json", t.toString().toByteArray())
	}

	override fun accepts(entry: String) = entry == "preferences.json" || entry == "preference_types.json"

	override fun stage(entry: String, input: InputStream, staging: File) {
		val bytes = java.io.ByteArrayOutputStream().also { input.copyLimited(it, 4L shl 20) }.toByteArray()
		val json = JSONObject(String(bytes, Charsets.UTF_8))
		if (entry == "preferences.json") values = json else types = json
	}

	// Merges over the current values: keys missing from the backup are kept.
	override fun commit(staging: File) {
		val json = values ?: return
		val editor = prefs.edit()
		val current = prefs.all
		val keys = json.keys()
		while (keys.hasNext()) {
			val k = keys.next() as String
			if (k in exclude) continue
			val v = json.get(k)
			val new: Any = when (types.optString(k)) {
				"float" -> (v as Number).toFloat()
				"long" -> (v as Number).toLong()
				else -> v
			}

			// A value of the wrong type would crash the app's typed getters: skip it.
			val old = current[k]
			val floatFromOldBackup = old is Float && new is Number
			if (old != null && !floatFromOldBackup && !sameType(old, new)) continue
			when {
				floatFromOldBackup -> editor.putFloat(k, new.toFloat())
				new is String -> editor.putString(k, new)
				new is Int -> editor.putInt(k, new)
				new is Boolean -> editor.putBoolean(k, new)
				new is Long -> editor.putLong(k, new)
				new is Float -> editor.putFloat(k, new)
				new is Double -> editor.putFloat(k, new.toFloat())
				new is JSONArray -> editor.putStringSet(k, (0 until new.length()).map { new.getString(it) }.toSet())
			}
		}
		editor.apply()
		values = null
		types = JSONObject()
	}

	private fun sameType(old: Any, new: Any) =
		if (old is Set<*>) new is JSONArray else old.javaClass == new.javaClass
}

// Flat folder of user files, stored as <name>/<file>
class FilesSource(
	private val name: String,
	private val dir: File,
	private val maxBytes: Long = 64L shl 20,
	private val filter: (String) -> Boolean
) : BackupSource {
	private val staged = ArrayList<String>()

	override fun export(zip: ZipOutputStream) {
		dir.listFiles()?.filter { it.isFile && filter(it.name) }?.forEach { f ->
			zip.putNextEntry(ZipEntry("$name/${f.name}"))
			f.inputStream().use { it.copyTo(zip) }
			zip.closeEntry()
		}
	}

	override fun accepts(entry: String) = entry.startsWith("$name/")

	override fun stage(entry: String, input: InputStream, staging: File) {
		val base = File(entry).name // never trust paths from the zip
		if (base.startsWith(".") || !filter(base)) return
		val target = File(File(staging, name).apply { mkdirs() }, base)
		target.outputStream().use { input.copyLimited(it, maxBytes) }
		staged.add(base)
	}

	override fun commit(staging: File) {
		if (staged.isEmpty()) return
		dir.mkdirs()
		staged.forEach { File(File(staging, name), it).copyTo(File(dir, it), overwrite = true) }
		staged.clear()
	}
}

class Backup(private val sources: List<BackupSource>) {
	fun export(out: OutputStream) {
		ZipOutputStream(out.buffered()).use { zip -> sources.forEach { it.export(zip) } }
	}

	// [staging] is a scratch folder. it is deleted afterwards
	fun import(input: InputStream, staging: File) {
		staging.deleteRecursively()
		staging.mkdirs()
		try {
			val used = LinkedHashSet<BackupSource>()
			ZipInputStream(input.buffered()).use { zip ->
				var count = 0
				while (true) {
					val e = zip.nextEntry ?: break
					if (++count > 5000) throw IOException("Too many entries")
					val source = sources.firstOrNull { it.accepts(e.name) } ?: continue
					source.stage(e.name, zip, staging)
					used.add(source)
				}
			}
			if (used.isEmpty()) throw IOException("Nothing to import")
			used.forEach { it.commit(staging) }
		} finally {
			staging.deleteRecursively()
		}
	}
}
