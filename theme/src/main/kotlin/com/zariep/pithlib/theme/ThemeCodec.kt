package com.zariep.pithlib.theme

import android.content.SharedPreferences
import org.json.JSONException
import org.json.JSONObject

// Text form of a theme, so it can be shared between apps of the suite.
object ThemeCodec {
	private const val PREFIX = "pith-theme:"
	private val VALUE = Regex("|#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?|monet:[a-z0-9_]{1,32}")

	fun encode(prefs: SharedPreferences, modeKey: String = "theme"): String {
		val j = JSONObject().put("mode", prefs.getString(modeKey, "system"))
		Slot.values().forEach { j.put(it.key, prefs.getString(it.key, "")) }
		return PREFIX + j
	}

	// Applies [text]. returns false and changes nothing if it is not a valid theme.
	fun decode(text: String, prefs: SharedPreferences, modeKey: String = "theme"): Boolean {
		val s = text.trim()
		if (!s.startsWith(PREFIX) || s.length > 2000) return false
		return try {
			val j = JSONObject(s.removePrefix(PREFIX))
			val mode = j.getString("mode")
			if (mode !in listOf("system", "light", "dark")) return false
			val values = Slot.values().map { it.key to j.getString(it.key) }
			if (values.any { !VALUE.matches(it.second) }) return false
			val e = prefs.edit().putString(modeKey, mode)
			values.forEach { e.putString(it.first, it.second) }
			e.apply()
			true
		} catch (e: JSONException) { false }
	}
}
