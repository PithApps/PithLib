package com.zariep.pithlib.theme

import android.app.Activity
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.zariep.pithlib.theme.Palette
import com.zariep.pithlib.theme.PithIcon

class FloatingSelMenu(private val a: Activity, root: FrameLayout, private val pal: Palette) {

	private class Entry(val label: Int, val reopen: Boolean, val action: () -> Unit)

	// each row is resolved when the menu open
	private val rows = ArrayList<() -> Entry?>()
	private val d = a.resources.displayMetrics.density
	private val fab = TextView(a)
	private val card = ScrollView(a)
	private val fabLp = FrameLayout.LayoutParams(-2, px(56), Gravity.BOTTOM or Gravity.END)
	private val cardLp = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END)

	private fun px(dp: Int) = (dp * d).toInt()

	init {
		fab.gravity = Gravity.CENTER
		fab.setTextColor(pal.onAccent)
		fab.textSize = 16f
		fab.setTypeface(fab.typeface, Typeface.BOLD)
		fab.background = GradientDrawable().apply { cornerRadius = 28 * d; setColor(pal.accent) }
		fab.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, PithIcon(a, "more", pal.onAccent, 24), null)
		fab.compoundDrawablePadding = px(6)
		fab.setPadding(px(20), 0, px(10), 0)
		fab.elevation = 6 * d
		fab.visibility = View.GONE
		fab.setOnClickListener { if (!dismiss()) open() }

		card.background = GradientDrawable().apply { cornerRadius = 16 * d; setColor(pal.bg2) }
		card.clipToOutline = true
		card.elevation = 8 * d
		card.visibility = View.GONE

		root.addView(card, cardLp)
		root.addView(fab, fabLp)
		setInsets(0, 0, 0)
	}

	// [reopen]: show the menu again afterwards if something is still selected
	fun item(label: Int, reopen: Boolean = false, action: () -> Unit) {
		val e = Entry(label, reopen, action)
		rows.add { e }
	}

	// An entry that turns into its opposite when [isOn] is true at the time the menu opens
	fun toggle(isOn: () -> Boolean, offLabel: Int, offAction: () -> Unit, onLabel: Int, onAction: () -> Unit) {
		val off = Entry(offLabel, false, offAction)
		val on = Entry(onLabel, false, onAction)
		rows.add { if (isOn()) on else off }
	}

	fun separator() { rows.add { null } }

	// Shows the button while [count] > 0
	fun update(count: Int, description: CharSequence) {
		fab.visibility = if (count > 0) View.VISIBLE else View.GONE
		fab.text = count.toString()
		fab.contentDescription = description
		card.visibility = View.GONE
	}

	// Closes the card
	fun dismiss(): Boolean {
		if (card.visibility != View.VISIBLE) return false
		card.visibility = View.GONE
		return true
	}

	fun setInsets(top: Int, right: Int, bottom: Int) {
		fabLp.setMargins(0, 0, px(16) + right, px(16) + bottom)
		cardLp.setMargins(0, top + px(8), px(16) + right, px(80) + bottom)
		fab.layoutParams = fabLp
		card.layoutParams = cardLp
	}

	private fun open() {
		val list = LinearLayout(a)
		list.orientation = LinearLayout.VERTICAL
		for (row in rows) {
			val e = row()
			if (e == null) {
				val sep = View(a)
				sep.setBackgroundColor((pal.fg and 0x00FFFFFF) or (0x33 shl 24))
				list.addView(sep, LinearLayout.LayoutParams(-1, px(1).coerceAtLeast(1)))
				continue
			}
			val t = TextView(a)
			t.setText(e.label)
			t.setTextColor(pal.fg)
			t.textSize = 16f
			t.gravity = Gravity.CENTER_VERTICAL
			t.setPadding(px(20), px(13), px(24), px(13))
			t.setOnClickListener {
				card.visibility = View.GONE
				e.action()
				if (e.reopen && fab.visibility == View.VISIBLE) open()
			}
			list.addView(t, LinearLayout.LayoutParams(-1, -2))
		}
		card.removeAllViews()
		card.addView(list)
		card.visibility = View.VISIBLE
	}
}
