package com.zariep.pithlib.theme

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build

// five colors every app in the suite shares
enum class Slot(val key: String, val monetTag: String) {
	BG("color_bg", "background"),
	BG2("color_bg2", "surface"),
	FG("color_fg", "foreground"),
	ACCENT("color_accent", "primary"),
	ON_ACCENT("color_accent_fg", "on_primary")
}

class Palette(val bg: Int, val bg2: Int, val fg: Int, val accent: Int, val onAccent: Int) {
	operator fun get(s: Slot) = when (s) {
		Slot.BG -> bg
		Slot.BG2 -> bg2
		Slot.FG -> fg
		Slot.ACCENT -> accent
		Slot.ON_ACCENT -> onAccent
	}
}

// Per app theme adapter
open class ThemeConfig(
	val light: Palette = Palette(0xFFFAFAFA.toInt(), 0xFFEEEEEE.toInt(), 0xFF202020.toInt(), 0xFFA6A6A6.toInt(), Color.WHITE),
	val dark: Palette = Palette(0xFF121212.toInt(), 0xFF212121.toInt(), 0xFFEDEDED.toInt(), 0xFFA6A6A6.toInt(), 0xFF161616.toInt()),
	val modeKey: String = "theme",

	// Use Material You for colors the user has not set (Android 12+)
	val materialDefaults: Boolean = true,
	// Maps tags stored by older app versions to the tags in [Slot.monetTag]
	val tagAliases: Map<String, String> = emptyMap()
)

/*
	Stored color values: "" = default, "#AARRGGBB" / "#RRGGBB", or "monet:<tag>".
	Mode: "system", "light" or "dark" (anything else counts as "system").
*/
class PithTheme(val prefs: SharedPreferences, val config: ThemeConfig = ThemeConfig()) {

	val mode: String get() = prefs.getString(config.modeKey, "system") ?: "system"

	fun isNight(c: Context) = when (mode) {
		"light" -> false
		"dark" -> true
		else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
	}

	fun raw(key: String): String = prefs.getString(key, "")?.trim().orEmpty()

	// Resolves a stored value, or null when empty, invalid or unavailable on this device
	fun parse(c: Context, value: String): Int? {
		if (value.isEmpty()) return null
		if (value.startsWith("monet:")) {
			val tag = value.removePrefix("monet:")
			return Monet.color(c, config.tagAliases[tag] ?: tag, isNight(c))
		}
		return try { Color.parseColor(value) } catch (e: IllegalArgumentException) { null }
	}

	fun default(c: Context, s: Slot): Int {
		val night = isNight(c)
		if (config.materialDefaults && Build.VERSION.SDK_INT >= 31) Monet.color(c, s.monetTag, night)?.let { return it }
		return (if (night) config.dark else config.light)[s]
	}

	fun color(c: Context, s: Slot): Int = parse(c, raw(s.key)) ?: default(c, s)

	// Resolve once per screen or draw pass setup, not per frame
	fun resolve(c: Context) = Palette(
		color(c, Slot.BG), color(c, Slot.BG2), color(c, Slot.FG), color(c, Slot.ACCENT), color(c, Slot.ON_ACCENT)
	)
}
