package com.zariep.pithapp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import com.zariep.pithlib.theme.Palette
import com.zariep.pithlib.theme.Slot
import com.zariep.pithlib.theme.PithTheme

class MainActivity : Activity() {

	private lateinit var screen: Screen

	override fun onCreate(state: Bundle?) {
		super.onCreate(state)
		val sp = Prefs.sp(this)
		if (state == null) sp.edit().putInt(Prefs.LAUNCHES, sp.getInt(Prefs.LAUNCHES, 0) + 1).apply()
		screen = Screen(this) { startActivity(Intent(this, SettingsActivity::class.java)) }
		screen.fitsSystemWindows = true
		setContentView(screen)
	}

	override fun onResume() {
		super.onResume()
		val sp = Prefs.sp(this)
		screen.colors = PithTheme(sp).resolve(this)
		screen.greeting = sp.getString(Prefs.GREETING, "Hello") ?: "Hello"
		screen.textSp = sp.getInt(Prefs.TEXT_SIZE, 18)
		screen.showHint = sp.getBoolean(Prefs.SHOW_HINT, true)
		screen.dimHint = sp.getBoolean(Prefs.HINT_DIM, false)
		screen.invalidate()
	}
}

/*
	The whole screen is drawn on a Canvas with the palette from PithTheme.
*/
private class Screen(c: Context, private val openSettings: () -> Unit) : View(c) {

	var colors = Palette(0, 0, 0, 0, 0)
		set(value) {
			field = value
			labels = Slot.values().map { "${it.name} ${"#%08X".format(value[it])}" }
		}
	var greeting = "Hello"
	var textSp = 18
	var showHint = true
	var dimHint = false

	private var labels = emptyList<String>()
	private val hint = c.getString(R.string.hint_text)
	private val buttonText = c.getString(R.string.btn_settings)
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
	private val box = RectF()
	private val button = RectF()
	private val d = c.resources.displayMetrics.density

	private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

	override fun onDraw(canvas: Canvas) {
		canvas.drawColor(colors.bg)
		val left = paddingLeft + 20 * d
		val right = width - paddingRight - 20 * d
		var y = paddingTop + 40 * d

		paint.style = Paint.Style.FILL
		paint.textAlign = Paint.Align.LEFT
		paint.color = colors.fg
		paint.isFakeBoldText = true
		paint.textSize = sp(textSp + 10f)
		canvas.drawText(greeting, left, y, paint)

		paint.isFakeBoldText = false
		paint.textSize = sp(textSp.toFloat())
		if (showHint) {
			y += 12 * d + paint.textSize
			paint.color = if (dimHint) (colors.fg and 0x00FFFFFF) or (110 shl 24) else colors.fg
			canvas.drawText(hint, left, y, paint)
		}

		// One row per color slot
		y += 24 * d
		val row = 44 * d
		box.set(left, y, right, y + row * labels.size + 16 * d)
		paint.color = colors.bg2
		canvas.drawRoundRect(box, 12 * d, 12 * d, paint)
		paint.textSize = sp(14f)
		Slot.values().forEachIndexed { i, slot ->
			val cy = y + 8 * d + row * i + row / 2
			paint.style = Paint.Style.FILL
			paint.color = colors[slot]
			canvas.drawCircle(left + 32 * d, cy, 14 * d, paint)
			paint.style = Paint.Style.STROKE
			paint.strokeWidth = d
			paint.color = (colors.fg and 0x00FFFFFF) or 0x66000000
			canvas.drawCircle(left + 32 * d, cy, 14 * d, paint)
			paint.style = Paint.Style.FILL
			paint.color = colors.fg
			canvas.drawText(labels[i], left + 60 * d, cy + paint.textSize / 3, paint)
		}

		y += row * labels.size + 40 * d
		button.set(left, y, right, y + 52 * d)
		paint.color = colors.accent
		canvas.drawRoundRect(button, 26 * d, 26 * d, paint)
		paint.color = colors.onAccent
		paint.textAlign = Paint.Align.CENTER
		paint.textSize = sp(16f)
		canvas.drawText(buttonText, button.centerX(), button.centerY() + paint.textSize / 3, paint)
	}

	override fun onTouchEvent(e: MotionEvent): Boolean {
		val inside = button.contains(e.x, e.y)
		return when (e.actionMasked) {
			MotionEvent.ACTION_DOWN -> inside
			MotionEvent.ACTION_UP -> { if (inside) performClick(); true }
			else -> false
		}
	}

	override fun performClick(): Boolean {
		openSettings()
		return super.performClick()
	}
}
