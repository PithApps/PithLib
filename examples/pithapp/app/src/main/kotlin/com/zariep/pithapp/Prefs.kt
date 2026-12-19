package com.zariep.pithapp

import android.content.Context
import android.content.SharedPreferences

object Prefs {
	const val SHOW_HINT = "show_hint"
	const val HINT_DIM = "hint_dim"
	const val TEXT_SIZE = "text_size"
	const val GREETING = "greeting"
	const val LAUNCHES = "launches"

	fun sp(c: Context): SharedPreferences = c.getSharedPreferences("pithapp", Context.MODE_PRIVATE)
}
