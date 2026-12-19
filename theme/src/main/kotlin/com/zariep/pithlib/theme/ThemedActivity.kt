package com.zariep.pithlib.theme

import android.app.Activity
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import com.zariep.pithlib.utils.MediaDeleter

object SystemBars {
	private fun isLight(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) > 153

	@Suppress("DEPRECATION")
	fun apply(a: Activity, p: Palette) {
		val w = a.window
		val lightBar = isLight(p.bg2)
		val lightNav = isLight(p.bg)
		w.statusBarColor = if (lightBar && Build.VERSION.SDK_INT < 23) 0xFF000000.toInt() else p.bg2
		w.navigationBarColor = if (lightNav && Build.VERSION.SDK_INT < 26) 0xFF000000.toInt() else p.bg
		if (Build.VERSION.SDK_INT >= 30) {
			val s = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
			val n = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
			w.insetsController?.setSystemBarsAppearance((if (lightBar) s else 0) or (if (lightNav) n else 0), s or n)
		} else {
			var f = w.decorView.systemUiVisibility
			if (Build.VERSION.SDK_INT >= 23 && lightBar) f = f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
			if (Build.VERSION.SDK_INT >= 26 && lightNav) f = f or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
			w.decorView.systemUiVisibility = f
		}
	}

	@Suppress("DEPRECATION")
	fun insets(i: WindowInsets): IntArray {
		if (Build.VERSION.SDK_INT >= 30) {
			val r = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
			return intArrayOf(r.left, r.top, r.right, r.bottom)
		}
		return intArrayOf(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)
	}
}

abstract class ThemedActivity : Activity() {
	abstract val prefs: SharedPreferences
	open val themeConfig = ThemeConfig()
	val theming by lazy { PithTheme(prefs, themeConfig) }
	lateinit var p: Palette
	private var sig = ""
	private val deleter by lazy { MediaDeleter(this) { d, f -> onMediaDeleted(d, f) } }

	fun deleteMedia(uris: List<Uri>, title: Int, message: CharSequence? = null) = deleter.delete(uris, title, message)
	open fun onMediaDeleted(deleted: List<Uri>, failed: Int) {}

	open fun layoutSig() = ""
	open fun onInsets(root: View, l: Int, t: Int, r: Int, b: Int) = root.setPadding(l, t, r, b)

	override fun onCreate(b: Bundle?) {
		setTheme(if (theming.isNight(this)) android.R.style.Theme_DeviceDefault_NoActionBar
			else android.R.style.Theme_DeviceDefault_Light_NoActionBar)
		super.onCreate(b)
		p = theming.resolve(this)
		sig = layoutSig()
		window.decorView.setBackgroundColor(p.bg)
		if (b != null) deleter.restore(b)
	}

	override fun onSaveInstanceState(o: Bundle) { super.onSaveInstanceState(o); deleter.save(o) }

	@Deprecated("Deprecated in Java")
	override fun onActivityResult(rc: Int, res: Int, data: Intent?) {
		if (!deleter.onResult(rc, res)) @Suppress("DEPRECATION") super.onActivityResult(rc, res, data)
	}

	override fun onResume() {
		super.onResume()
		val n = theming.resolve(this)
		if (n.bg != p.bg || n.bg2 != p.bg2 || n.fg != p.fg || n.accent != p.accent || n.onAccent != p.onAccent || layoutSig() != sig) recreate()
	}

	override fun setContentView(view: View) {
		super.setContentView(view)
		SystemBars.apply(this, p)
		view.setOnApplyWindowInsetsListener { v, ins -> val i = SystemBars.insets(ins); onInsets(v, i[0], i[1], i[2], i[3]); ins }
		view.requestApplyInsets()
	}
}
