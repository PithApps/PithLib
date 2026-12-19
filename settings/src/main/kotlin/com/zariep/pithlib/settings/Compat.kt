package com.zariep.pithlib.settings

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.inputmethod.InputMethodManager
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher

// Platform differences
internal object Compat {

	// Returns a function that unregisters the callback.
	fun onBack(a: Activity, action: () -> Unit): () -> Unit {
		if (Build.VERSION.SDK_INT < 33) return {}
		val cb = OnBackInvokedCallback { action() }
		a.onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
		return { if (Build.VERSION.SDK_INT >= 33) a.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb) }
	}

	@Suppress("DEPRECATION")
	fun systemBars(a: Activity, barColor: Int, lightBar: Boolean, navColor: Int, lightNav: Boolean) {
		val w = a.window

		// Light system bar icons need API 23 (status) and 26 (navigation), stay dark below that
		w.statusBarColor = if (lightBar && Build.VERSION.SDK_INT < 23) 0xFF000000.toInt() else barColor
		w.navigationBarColor = if (lightNav && Build.VERSION.SDK_INT < 26) 0xFF000000.toInt() else navColor

		if (Build.VERSION.SDK_INT >= 30) {
			val status = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
			val nav = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
			w.insetsController?.setSystemBarsAppearance(
				(if (lightBar) status else 0) or (if (lightNav) nav else 0), status or nav
			)
		} else {
			var flags = w.decorView.systemUiVisibility
			if (Build.VERSION.SDK_INT >= 23 && lightBar) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
			if (Build.VERSION.SDK_INT >= 26 && lightNav) flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
			w.decorView.systemUiVisibility = flags
		}
	}

	/// left, top, right, bottom, including the keyboard where the platform reports it
	@Suppress("DEPRECATION")
	fun insets(i: WindowInsets): IntArray {
		if (Build.VERSION.SDK_INT >= 30) {
			val r = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
			return intArrayOf(r.left, r.top, r.right, r.bottom)
		}
		return intArrayOf(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)
	}

	fun showKeyboard(a: Activity, v: View) {
		val imm = a.getSystemService(Activity.INPUT_METHOD_SERVICE) as InputMethodManager
		if (!imm.showSoftInput(v, 0) && Build.VERSION.SDK_INT >= 30) a.window.insetsController?.show(WindowInsets.Type.ime())
	}
}
