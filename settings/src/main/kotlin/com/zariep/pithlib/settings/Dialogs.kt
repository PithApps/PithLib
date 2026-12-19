package com.zariep.pithlib.settings

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

internal fun Context.dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

private fun SeekBar.onUser(change: (Int) -> Unit, release: () -> Unit = {}) =
	setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
		override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) { if (fromUser) change(p) }
		override fun onStartTrackingTouch(s: SeekBar?) {}
		override fun onStopTrackingTouch(s: SeekBar?) = release()
	})

// Title, number field and slider
internal fun sliderView(c: Context, title: String, summary: String?, item: Slider, value: Int, enabled: Boolean, save: (Int) -> Unit): LinearLayout {
	var current = value.coerceIn(item.min, item.max)
	val root = LinearLayout(c).apply {
		orientation = LinearLayout.VERTICAL
		setPadding(c.dp(20), c.dp(14), c.dp(20), c.dp(14))
		alpha = if (enabled) 1f else 0.4f
	}

	val field = EditText(c).apply {
		setText(current.toString())
		inputType = InputType.TYPE_CLASS_NUMBER
		gravity = Gravity.END
		isEnabled = enabled
		setSingleLine()
		minWidth = c.dp(48)
		contentDescription = title
	}

	val head = LinearLayout(c).apply { gravity = Gravity.CENTER_VERTICAL }
	head.addView(TextView(c).apply { text = title; textSize = 16f }, LinearLayout.LayoutParams(0, -2, 1f))
	head.addView(field)

	if (item.unit.isNotEmpty()) head.addView(TextView(c).apply { text = item.unit })
	root.addView(head)
	if (!summary.isNullOrEmpty()) root.addView(TextView(c).apply { text = summary; textSize = 13f; alpha = 0.6f })

	val bar = SeekBar(c).apply {
		max = item.max - item.min
		progress = current - item.min
		isEnabled = enabled
		contentDescription = title
	}

	bar.onUser({ current = item.min + it; field.setText(current.toString()) }, { save(current) })

	fun commit() {
		current = (field.text.toString().toIntOrNull() ?: current).coerceIn(item.min, item.max)
		field.setText(current.toString())
		bar.progress = current - item.min
		save(current)
	}

	field.setOnEditorActionListener { _, _, _ -> commit(); false }
	field.setOnFocusChangeListener { _, has -> if (!has) commit() }
	root.addView(bar)
	return root
}

// ARGB sliders plus a hex field.
internal fun colorPicker(c: Context, title: String, start: Int, picked: (Int) -> Unit) {
	var color = start
	val root = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(c.dp(20), c.dp(12), c.dp(20), 0) }
	val preview = android.view.View(c).apply { setBackgroundColor(color) }
	root.addView(preview, LinearLayout.LayoutParams(-1, c.dp(40)))
	val hex = EditText(c).apply { setSingleLine(); setText(String.format("#%08X", color)) }
	val shifts = intArrayOf(24, 16, 8, 0)
	val bars = shifts.mapIndexed { i, shift ->
		val line = LinearLayout(c)
		line.addView(TextView(c).apply { text = "ARGB"[i].toString() })
		val bar = SeekBar(c).apply { max = 255; progress = (color ushr shift) and 0xFF; contentDescription = "ARGB"[i].toString() }
		line.addView(bar, LinearLayout.LayoutParams(0, -2, 1f))
		root.addView(line)
		bar
	}

	bars.forEachIndexed { i, bar ->
		bar.onUser({ v ->
			color = (color and (0xFF shl shifts[i]).inv()) or (v shl shifts[i])
			preview.setBackgroundColor(color)
			hex.setText(String.format("#%08X", color))
		})
	}

	root.addView(hex)
	val dialog = AlertDialog.Builder(c).setTitle(title).setView(root)
		.setPositiveButton(android.R.string.ok, null)
		.setNegativeButton(android.R.string.cancel, null)
		.show()

	// keep dialog open on invalid input
	dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
		val typed = try { Color.parseColor(hex.text.toString().trim()) } catch (e: RuntimeException) { null }
		if (typed == null) hex.error = c.getString(R.string.core_color_invalid)
		else { picked(typed); dialog.dismiss() }
	}
}
