package com.zariep.pithlib.theme

import android.content.Context
import android.os.Build

// Material You lookups
internal object Monet {
	fun color(c: Context, tag: String, night: Boolean): Int? {
		if (Build.VERSION.SDK_INT < 31) return null
		val id = when (tag) {
			"primary" -> if (night) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
			"on_primary" -> if (night) android.R.color.system_accent1_800 else android.R.color.system_accent1_0
			"secondary" -> if (night) android.R.color.system_accent2_200 else android.R.color.system_accent2_600
			"surface" -> if (night) android.R.color.system_neutral1_800 else android.R.color.system_neutral1_100
			"background" -> if (night) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10
			"foreground" -> if (night) android.R.color.system_neutral1_100 else android.R.color.system_neutral1_900
			else -> return null
		}
		return c.getColor(id)
	}
}
