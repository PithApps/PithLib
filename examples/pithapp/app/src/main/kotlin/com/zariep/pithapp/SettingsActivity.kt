package com.zariep.pithapp

import com.zariep.pithlib.settings.*
import com.zariep.pithlib.theme.Slot

// The library class has the same name, so it is written in full here
class SettingsActivity : com.zariep.pithlib.settings.SettingsActivity() {

	override val prefs get() = Prefs.sp(this)
	override val excludedKeys = setOf(Prefs.LAUNCHES) // device specific, not part of backups
	override val backupName = "pithapp"
	override val info = AppInfo(help = R.string.help_message, desc = R.string.about_message, license = R.string.license_message)

	override val tree by lazy {
		SettingsTree(
			menu("root", R.string.n_root, 0,

				leaf("appearance", R.string.n_appearance, R.string.n_appearance_sum,
					Choice("theme", R.string.s_theme, 0,
						listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark),
						listOf("system", "light", "dark"), "system"),
					Header(R.string.hdr_colors),
					ColorPref(Slot.BG.key, R.string.s_color_bg),
					ColorPref(Slot.BG2.key, R.string.s_color_bg2),
					ColorPref(Slot.FG.key, R.string.s_color_fg),
					ColorPref(Slot.ACCENT.key, R.string.s_color_accent),
					ColorPref(Slot.ON_ACCENT.key, R.string.s_color_accent_fg),
					Header(R.string.hdr_theme_transfer),
					Act("share_theme", R.string.s_share_theme, R.string.s_share_theme_sum) { shareTheme() },
					Act("paste_theme", R.string.s_paste_theme, R.string.s_paste_theme_sum) { pasteTheme() }
				),

				leaf("behavior", R.string.n_behavior, R.string.n_behavior_sum,
					Sw(Prefs.SHOW_HINT, R.string.s_show_hint, R.string.s_show_hint_sum, true),
					Sw(Prefs.HINT_DIM, R.string.s_hint_dim, 0, false, dep = Prefs.SHOW_HINT),
					Slider(Prefs.TEXT_SIZE, R.string.s_text_size, 12, 32, 18, "sp", R.string.s_text_size_sum),
					Choice(Prefs.GREETING, R.string.s_greeting, 0,
						listOf(R.string.g_hello, R.string.g_hola, R.string.g_pith),
						listOf("Hello", "Hola", "Pith"), "Hello")
						.then { toast(getString(R.string.toast_greeting_saved)) }
				),

				leaf("extras", R.string.n_extras, R.string.n_extras_sum,
					Header(R.string.hdr_data),
					Custom(Prefs.LAUNCHES, R.string.s_launches) { _ ->
						listOf(row(getString(R.string.s_launches), prefs.getInt(Prefs.LAUNCHES, 0).toString(), true))
					},
					Act("reset_colors", R.string.s_reset, R.string.s_reset_sum) {
						val e = prefs.edit().remove("theme")
						Slot.values().forEach { e.remove(it.key) }
						e.apply()
						recreate()
					}
				)
			)
		)
	}
}
