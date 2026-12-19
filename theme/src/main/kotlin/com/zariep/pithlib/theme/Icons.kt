package com.zariep.pithlib.theme

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.widget.ImageView

// Drawing helpers on a 24x24 grid
class IconScope(val canvas: Canvas, val paint: Paint, val path: Path) {
	fun move(x: Float, y: Float) = path.moveTo(x, y)
	fun line(x: Float, y: Float) = path.lineTo(x, y)
	fun quad(x1: Float, y1: Float, x: Float, y: Float) = path.quadTo(x1, y1, x, y)
	fun close() = path.close()

	// draws the pending path and starts a new one
	fun stroke() { paint.style = Paint.Style.STROKE; canvas.drawPath(path, paint); path.reset() }
	fun fill() { paint.style = Paint.Style.FILL_AND_STROKE; canvas.drawPath(path, paint); path.reset() }

	fun segment(x1: Float, y1: Float, x2: Float, y2: Float) = canvas.drawLine(x1, y1, x2, y2, paint)
	fun ring(x: Float, y: Float, r: Float) { paint.style = Paint.Style.STROKE; canvas.drawCircle(x, y, r, paint) }
	fun dot(x: Float, y: Float, r: Float) { paint.style = Paint.Style.FILL; canvas.drawCircle(x, y, r, paint) }
	fun box(l: Float, t: Float, r: Float, b: Float) { paint.style = Paint.Style.FILL; canvas.drawRect(l, t, r, b, paint) }
	fun mirror() { canvas.translate(24f, 0f); canvas.scale(-1f, 1f) }
}

// [system] is an android.R.drawable id.
// [draw] is used when there is none or it fails to load/
class IconDef(val id: String, val system: Int, val draw: IconScope.() -> Unit)

fun icon(id: String, system: Int = 0, draw: IconScope.() -> Unit) = IconDef(id, system, draw)

/*
	Icon registry. Only generic icons live here; each app registers its own, once, in Application.onCreate.
	Registering an existing id replaces it, so apps can also restyle the built-in ones.
*/
object Icons {
	private val defs = HashMap<String, IconDef>()

	fun register(vararg icons: IconDef) = icons.forEach { defs[it.id] = it }

	operator fun get(id: String): IconDef = requireNotNull(defs[id]) { "Icon not registered: $id" }

	init {
		register(
			icon("more") { dot(12f, 5f, 2f); dot(12f, 12f, 2f); dot(12f, 19f, 2f) },
			icon("search", android.R.drawable.ic_menu_search) { ring(10f, 10f, 6f); segment(15f, 15f, 20f, 20f) },
			icon("back") { move(20f, 12f); line(4f, 12f); move(10f, 6f); line(4f, 12f); line(10f, 18f); stroke() }
		)
	}
}

// A registered icon tinted with [color] and sized to [sizeDp]
class PithIcon(c: Context, id: String, color: Int, sizeDp: Int) : Drawable() {
	private val def = Icons[id]
	private val px = (sizeDp * c.resources.displayMetrics.density + .5f).toInt()
	private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
	private val path = Path()
	private val system: Drawable? = if (def.system == 0) null else try {
		@Suppress("DEPRECATION")
		c.resources.getDrawable(def.system).mutate().apply { setTint(color) }
	} catch (e: Exception) { null }

	init {
		paint.color = color
		paint.strokeWidth = 2f
		paint.strokeCap = Paint.Cap.ROUND
		paint.strokeJoin = Paint.Join.ROUND
	}

	override fun getIntrinsicWidth() = px
	override fun getIntrinsicHeight() = px
	override fun setAlpha(alpha: Int) { paint.alpha = alpha; system?.alpha = alpha }
	override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf; system?.colorFilter = cf }
	@Deprecated("Deprecated in Java")
	override fun getOpacity() = PixelFormat.TRANSLUCENT

	override fun draw(canvas: Canvas) {
		val b = bounds
		if (system != null) { system.bounds = b; system.draw(canvas); return }
		canvas.save()
		canvas.translate(b.left.toFloat(), b.top.toFloat())
		canvas.scale(b.width() / 24f, b.height() / 24f)
		path.reset()
		paint.style = Paint.Style.STROKE
		def.draw(IconScope(canvas, paint, path))
		canvas.restore()
	}
}

fun ImageView.icon(id: String, color: Int, sizeDp: Int = 24) = setImageDrawable(PithIcon(context, id, color, sizeDp))
