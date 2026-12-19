package com.zariep.pithlib.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import com.zariep.pithlib.backup.Backup
import com.zariep.pithlib.backup.BackupSource
import com.zariep.pithlib.backup.PrefsSource
import com.zariep.pithlib.theme.AboutDialog
import com.zariep.pithlib.theme.Palette
import com.zariep.pithlib.theme.PithTheme
import com.zariep.pithlib.theme.Slot
import com.zariep.pithlib.theme.ThemeCodec
import com.zariep.pithlib.theme.ThemeConfig
import java.io.File

// Static information about an app
class AppInfo(
	val help: Int = 0,
	val desc: Int = 0,
	val license: Int  = 0,
	val sourceUrl: String = "",
	val donateUrl: String = "",
	val wikiUrl: String = ""
)

class MenuAction(val title: Int, val run: SettingsActivity.() -> Unit)

// Subclass this, supply [prefs] and [tree], and declare it in the app manifest
abstract class SettingsActivity : Activity() {

	companion object {
		const val EXTRA_NODE = "open_node"
		const val EXTRA_KEY = "open_key"
		private const val REQ_EXPORT = 0x5001
		private const val REQ_IMPORT = 0x5002
	}

	// Adapter //
	abstract val prefs: SharedPreferences
	abstract val tree: SettingsTree
	open val info = AppInfo()
	open val themeConfig = ThemeConfig()
	// Prefs that are private or device specific, never written to backup
	open val excludedKeys: Set<String> = emptySet()
	// File name prefix for export
	open val backupName: String get() = packageName.substringAfterLast('.')
	open fun backupSources(): List<BackupSource> = listOf(PrefsSource(prefs, excludedKeys))
	open fun menuActions(): List<MenuAction> = emptyList()
	open fun onPageShown(node: Node) {}
	// Called after a backup or a shared theme replaced settings
	open fun onSettingsImported() {}

	// State //
	val theming by lazy { PithTheme(prefs, themeConfig) }
	private lateinit var colors: Palette
	private var fullPath = arrayListOf<String>()
	private var index = 0
	private var searchMode = false
	private var pendingHighlight: String? = null
	private var unregisterBack: () -> Unit = {}

	private lateinit var bar: LinearLayout
	private lateinit var crumbScroll: HorizontalScrollView
	private lateinit var crumbRow: LinearLayout
	private lateinit var searchInput: EditText
	private lateinit var scroll: ScrollView
	private lateinit var content: LinearLayout

	private val searchIndex by lazy { SettingsSearch.build(tree) { getString(it) } }

	private fun s(id: Int): String? = if (id == 0) null else getString(id)

	override fun onCreate(state: Bundle?) {
		val night = theming.isNight(this)
		setTheme(if (night) android.R.style.Theme_DeviceDefault_NoActionBar else android.R.style.Theme_DeviceDefault_Light_NoActionBar)
		super.onCreate(state)
		colors = theming.resolve(this)
		buildLayout()
		unregisterBack = Compat.onBack(this) { handleBack() }

		fullPath = arrayListOf(tree.root.id)
		if (state != null) {
			fullPath = state.getStringArrayList("path") ?: fullPath
			index = state.getInt("index", 0).coerceIn(0, fullPath.lastIndex)
		} else {
			intent?.getStringExtra(EXTRA_NODE)?.let { id ->
				tree.pathTo(id)?.let { p ->
					fullPath = p
					index = p.lastIndex
					pendingHighlight = intent.getStringExtra(EXTRA_KEY)
				}
			}
		}
		render()
	}

	override fun onDestroy() {
		unregisterBack()
		super.onDestroy()
	}

	override fun onSaveInstanceState(out: Bundle) {
		super.onSaveInstanceState(out)
		out.putStringArrayList("path", ArrayList(fullPath))
		out.putInt("index", index)
	}

	@Deprecated("Deprecated in Java")
	override fun onBackPressed() = handleBack()

	private fun handleBack() {
		when {
			searchMode -> endSearch()
			index > 0 -> goTo(index - 1)
			else -> finish()
		}
	}

	// Layout //

	private fun barButton(label: String, description: Int, click: (View) -> Unit) = TextView(this).apply {
		text = label
		textSize = 24f
		gravity = Gravity.CENTER
		setTextColor(colors.fg)
		minWidth = dp(48)
		contentDescription = getString(description)
		setBackgroundResource(selectable())
		isFocusable = true
		setOnClickListener { click(it) }
	}

	private fun buildLayout() {
		window.decorView.setBackgroundColor(colors.bg)
		val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
		bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL
			setBackgroundColor(colors.bg2) }
		bar.addView(barButton("←", R.string.core_back) { handleBack() }, ViewGroup.LayoutParams(dp(52), dp(56)))

		val header = FrameLayout(this)
		crumbScroll = HorizontalScrollView(this).apply {
			isHorizontalScrollBarEnabled = false
			overScrollMode = View.OVER_SCROLL_NEVER
			isFillViewport = true
		}

		crumbRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
		crumbScroll.addView(crumbRow, ViewGroup.LayoutParams(-2, -1))
		searchInput = EditText(this).apply {
			background = null
			hint = getString(R.string.core_search_hint)
			setSingleLine()
			textSize = 17f
			imeOptions = EditorInfo.IME_ACTION_SEARCH
			visibility = View.GONE
			setTextColor(colors.fg)
			setHintTextColor((colors.fg and 0x00FFFFFF) or (140 shl 24))
		}

		searchInput.addTextChangedListener(object : TextWatcher {
			override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
			override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
			override fun afterTextChanged(s: Editable?) { if (searchMode) renderResults(s?.toString().orEmpty()) }
		})

		searchInput.setOnEditorActionListener { _, id, _ ->
			if (id == EditorInfo.IME_ACTION_SEARCH) { hideKeyboard(); true } else false
		}
		header.addView(crumbScroll, FrameLayout.LayoutParams(-1, -1))
		header.addView(searchInput, FrameLayout.LayoutParams(-1, -1))
		bar.addView(header, LinearLayout.LayoutParams(0, dp(56), 1f))
		bar.addView(barButton("⋮", R.string.core_more) { showMenu(it) }, ViewGroup.LayoutParams(dp(48), dp(56)))

		scroll = ScrollView(this).apply { clipToPadding = false }
		content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
		scroll.addView(content, ViewGroup.LayoutParams(-1, -2))
		root.addView(bar, LinearLayout.LayoutParams(-1, -2))
		root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
		setContentView(root)

		Compat.systemBars(this, colors.bg2, isLight(colors.bg2), colors.bg, isLight(colors.bg))
		root.setOnApplyWindowInsetsListener { _, insets ->
			val i = Compat.insets(insets)
			bar.setPadding(i[0], i[1], i[2], 0)
			content.setPadding(i[0], 0, i[2], i[3])
			insets
		}
		root.requestApplyInsets()
	}

	private fun isLight(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) > 153

	// Navigation //

	fun navigateTo(id: String, highlightKey: String? = null) {
		val target = tree.pathTo(id) ?: return
		if (highlightKey == null && fullPath.getOrNull(index) == id) return
		val keepsTail = fullPath.size >= target.size && fullPath.subList(0, target.size) == target
		if (!keepsTail) fullPath = ArrayList(target)
		index = target.lastIndex
		pendingHighlight = highlightKey
		render()
		scroll.scrollTo(0, 0)
	}

	private fun goTo(i: Int) {
		index = i.coerceIn(0, fullPath.lastIndex)
		render()
		scroll.scrollTo(0, 0)
	}

	// Redraws the current page, keeping the scroll position
	fun refresh() {
		val y = scroll.scrollY
		render()
		scroll.post { scroll.scrollTo(0, y) }
	}

	private fun render() {
		val node = tree.find(fullPath[index]) ?: tree.root
		renderCrumbs()
		content.removeAllViews()
		if (node.isLeaf) node.items.forEach { addItem(node, it) }
		else node.children.forEach { c ->
			content.addView(row(getString(c.title), s(c.summary), true, arrow()) { navigateTo(c.id) })
		}
		onPageShown(node)
		pendingHighlight?.let { k ->
			pendingHighlight = null
			content.post {
				val v = content.findViewWithTag<View>(k) ?: tree.find(fullPath[index])
					?.children?.indexOfFirst { it.id == k }?.let { content.getChildAt(it) }
				v?.let {
					scroll.smoothScrollTo(0, maxOf(0, it.top - dp(80)))
					it.setBackgroundColor((colors.accent and 0x00FFFFFF) or 0x55000000)
					it.postDelayed({ if (!searchMode) refresh() }, 1500)
				}
			}
		}
	}

	private fun renderCrumbs() {
		crumbRow.removeAllViews()
		var current: View? = null
		fullPath.forEachIndexed { i, id ->
			val node = tree.find(id) ?: return@forEachIndexed
			val dimmed = i > index
			if (i > 0) crumbRow.addView(TextView(this).apply {
				text = "›"
				textSize = 18f
				setTextColor(colors.fg)
				alpha = if (dimmed) 0.2f else 0.5f
			})
			val crumb = TextView(this).apply {
				text = getString(node.title)
				textSize = 15f
				setTextColor(colors.fg)
				setPadding(dp(10), dp(10), dp(10), dp(10))
				setTypeface(typeface, if (i == index) Typeface.BOLD else Typeface.NORMAL)
				alpha = when { dimmed -> 0.35f; i == index -> 1f; else -> 0.75f }
				setBackgroundResource(selectable())
				isFocusable = true
				setOnClickListener { navigateTo(node.id) }
			}
			crumbRow.addView(crumb)
			if (i == index) current = crumb
		}
		crumbScroll.post {
			val v = current ?: return@post
			val w = crumbScroll.width
			when {
				v.right > crumbScroll.scrollX + w -> crumbScroll.smoothScrollTo(v.right - w + dp(16), 0)
				v.left < crumbScroll.scrollX -> crumbScroll.smoothScrollTo(maxOf(0, v.left - dp(16)), 0)
			}
		}
	}

	// Search //

	private fun startSearch() {
		searchMode = true
		crumbScroll.visibility = View.GONE
		searchInput.visibility = View.VISIBLE
		searchInput.post { searchInput.requestFocus(); Compat.showKeyboard(this, searchInput) }
	}

	private fun endSearch(restore: Boolean = true) {
		searchMode = false
		searchInput.setText("")
		searchInput.clearFocus()
		searchInput.visibility = View.GONE
		crumbScroll.visibility = View.VISIBLE
		hideKeyboard()
		if (restore) render()
	}

	private fun renderResults(raw: String) {
		val q = raw.trim()
		if (q.isEmpty()) { render(); return }
		val results = SettingsSearch.search(searchIndex, q)
		content.removeAllViews()
		if (results.isEmpty()) content.addView(row(getString(R.string.core_no_results), null, false))
		results.forEach { e ->
			content.addView(row(e.title, e.path.ifEmpty { null }, true) {
				endSearch(restore = false)
				navigateTo(e.nodeId, e.key)
			})
		}
		scroll.scrollTo(0, 0)
	}

	private fun hideKeyboard() {
		(getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(searchInput.windowToken, 0)
	}

	// Items //

	private fun addItem(node: Node, item: Item) {
		val before = content.childCount
		addItemView(node, item)
		if (item.key.isNotEmpty() && content.childCount > before) content.getChildAt(before).tag = item.key
	}

	private fun changed(item: Item) {
		item.onChange?.invoke(this)
		if (item.key == themeConfig.modeKey || Slot.values().any { it.key == item.key }) recreate() else refresh()
	}

	private fun choose(title: String, labels: List<String>, checked: Int, pick: (Int) -> Unit) {
		AlertDialog.Builder(this).setTitle(title)
			.setSingleChoiceItems(labels.toTypedArray(), checked) { d, which -> d.dismiss(); pick(which) }
			.setNegativeButton(android.R.string.cancel, null).show()
	}

	private fun summaryOf(item: Item, value: String?) = listOfNotNull(s(item.summary), value).joinToString("\n")

	private fun addItemView(node: Node, item: Item) {
		val on = item.dep == null ||
			prefs.getBoolean(item.dep, (node.items.firstOrNull { it.key == item.dep } as? Sw)?.def ?: false)

		when (item) {
			is Header -> content.addView(TextView(this).apply {
				text = getString(item.title)
				textSize = 13f
				setTextColor(colors.accent)
				setTypeface(typeface, Typeface.BOLD)
				setPadding(dp(20), dp(20), dp(20), dp(4))
			})

			is Sw -> {
				val w = Switch(this).apply {
					isChecked = prefs.getBoolean(item.key, item.def)
					isClickable = false
					isFocusable = false
					val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
					thumbDrawable?.setTintList(ColorStateList(states, intArrayOf(colors.accent, Color.LTGRAY)))
					trackDrawable?.setTintList(ColorStateList(states, intArrayOf(colors.accent, colors.fg)))
				}
				val r = row(getString(item.title), s(item.summary), on, w) {
					prefs.edit().putBoolean(item.key, !w.isChecked).apply()
					changed(item)
				}
				// Screen readers announce the row as one switch.
				r.setAccessibilityDelegate(object : View.AccessibilityDelegate() {
					override fun onInitializeAccessibilityNodeInfo(host: View, i: android.view.accessibility.AccessibilityNodeInfo) {
						super.onInitializeAccessibilityNodeInfo(host, i)
						i.className = Switch::class.java.name
						i.isCheckable = true
						i.isChecked = w.isChecked
					}
				})
				content.addView(r)
			}

			is Choice -> {
				val i = item.values.indexOf(prefs.getString(item.key, item.def)).coerceAtLeast(0)
				val labels = item.entries.map { getString(it) }
				content.addView(row(getString(item.title), summaryOf(item, labels[i]), on) {
					choose(getString(item.title), labels, i) {
						prefs.edit().putString(item.key, item.values[it]).apply(); changed(item)
					}
				})
			}

			is DynChoice -> {
				val names = item.options(this)
				val labels = names.map { item.label(this, it) }
				val i = names.indexOf(prefs.getString(item.key, item.def)).coerceAtLeast(0)
				content.addView(row(getString(item.title), summaryOf(item, labels.getOrNull(i)), on) {
					choose(getString(item.title), labels, i) {
						prefs.edit().putString(item.key, names[it]).apply()
						changed(item)
					}
				})
			}

			is Slider -> content.addView(
				sliderView(this, getString(item.title), s(item.summary), item, prefs.getInt(item.key, item.def), on) {
					if (it != prefs.getInt(item.key, item.def)) {
						prefs.edit().putInt(item.key, it).apply()
						item.onChange?.invoke(this)
					}
				}
			)

			is ColorPref -> addColor(item, on)
			is Act -> content.addView(row(getString(item.title), s(item.summary), on) { item.run(this) })
			is Custom -> item.views(this, on).forEach { content.addView(it) }
		}
	}

	// Colors //

	private val monetNames = listOf(
		"primary" to R.string.core_monet_primary, "on_primary" to R.string.core_monet_on_primary,
		"secondary" to R.string.core_monet_secondary, "surface" to R.string.core_monet_surface,
		"background" to R.string.core_monet_background, "foreground" to R.string.core_monet_foreground
	)

	private fun addColor(item: ColorPref, on: Boolean) {
		val raw = theming.raw(item.key)
		val set = theming.parse(this, raw)
		val shown = set ?: item.fallback?.invoke(this)
			?: Slot.values().firstOrNull { it.key == item.key }?.let { theming.default(this, it) } ?: Color.GRAY
		val desc = when {
			raw.isEmpty() -> getString(R.string.core_color_default)
			set == null -> getString(R.string.core_color_invalid)
			raw.startsWith("monet:") -> {
				val tag = raw.removePrefix("monet:").let { themeConfig.tagAliases[it] ?: it }
				val name = monetNames.firstOrNull { it.first == tag }?.let { getString(it.second) } ?: tag
				getString(R.string.core_color_monet_fmt, name)
			}
			else -> String.format("#%08X", set)
		}
		val swatch = View(this).apply {
			layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
			background = GradientDrawable().apply {
				cornerRadius = dp(6).toFloat()
				setColor(shown)
				setStroke(dp(1), 0x66808080)
			}
		}
		content.addView(row(getString(item.title), summaryOf(item, desc), on, swatch) { colorDialog(item, shown) })
	}

	private fun colorDialog(item: ColorPref, current: Int) {
		fun save(v: String) { prefs.edit().putString(item.key, v).apply(); changed(item) }
		val labels = arrayListOf(getString(R.string.core_color_custom))
		val acts = arrayListOf<() -> Unit>({ colorPicker(this, getString(item.title), current) { save(String.format("#%08X", it)) } })
		if (Build.VERSION.SDK_INT >= 31) {
			labels.add(getString(R.string.core_color_monet_title))
			acts.add {
				AlertDialog.Builder(this).setTitle(R.string.core_color_monet_title)
					.setItems(monetNames.map { getString(it.second) }.toTypedArray()) { _, i -> save("monet:" + monetNames[i].first) }
					.show()
			}
		}
		labels.add(getString(R.string.core_color_default))
		acts.add { save("") }
		AlertDialog.Builder(this).setTitle(getString(item.title))
			.setItems(labels.toTypedArray()) { _, i -> acts[i]() }.show()
	}

	// Menu, backup, sharing //

	private fun showMenu(anchor: View) {
		val actions = ArrayList<MenuAction>()
		actions.add(MenuAction(R.string.core_menu_search) { startSearch() })
		actions.add(MenuAction(R.string.core_menu_export) { export() })
		actions.add(MenuAction(R.string.core_menu_import) { pickFile(REQ_IMPORT) })
		actions.addAll(menuActions())
		if (info.help != 0) actions.add(MenuAction(R.string.core_menu_help) { showHelp() })
		if (info.desc != 0) actions.add(MenuAction(R.string.core_menu_about) { showAbout() })
		PopupMenu(this, anchor).apply {
			actions.forEachIndexed { i, a -> menu.add(0, i, i, a.title) }
			setOnMenuItemClickListener { actions[it.itemId].run(this@SettingsActivity); true }
			show()
		}
	}

	fun pickFile(requestCode: Int, type: String = "*/*") {
		try {
			startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type), requestCode)
		} catch (e: ActivityNotFoundException) { toast(getString(R.string.core_no_app)) }
	}

	private fun export() {
		try {
			startActivityForResult(
				Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip")
					.putExtra(Intent.EXTRA_TITLE, "${backupName}_settings_${System.currentTimeMillis()}.zip"),
				REQ_EXPORT
			)
		} catch (e: ActivityNotFoundException) { toast(getString(R.string.core_no_app)) }
	}

	// Apps overriding this must call super. Request codes 0x5001 and 0x5002 are taken
	@Deprecated("Deprecated in Java")
	override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
		super.onActivityResult(requestCode, resultCode, data)
		val uri = data?.data ?: return
		if (resultCode != RESULT_OK) return
		when (requestCode) {
			REQ_EXPORT -> io(R.string.core_exported, R.string.core_export_failed) { b ->
				b.export(contentResolver.openOutputStream(uri)!!)
			}
			REQ_IMPORT -> AlertDialog.Builder(this)
				.setTitle(R.string.core_import_title)
				.setMessage(R.string.core_import_message)
				.setPositiveButton(R.string.core_import_confirm) { _, _ -> import(uri) }
				.setNegativeButton(android.R.string.cancel, null).show()
		}
	}

	private fun import(uri: Uri) = io(R.string.core_imported, R.string.core_import_failed, { onSettingsImported(); recreate() }) { b ->
		contentResolver.openInputStream(uri)!!.use { b.import(it, File(cacheDir, "pith_import")) }
	}

	private fun io(ok: Int, failed: Int, after: () -> Unit = {}, work: (Backup) -> Unit) {
		val backup = Backup(backupSources())
		Thread {
			val success = try { work(backup); true } catch (e: Exception) { false }
			runOnUiThread {
				toast(getString(if (success) ok else failed))
				if (success && !isFinishing) after()
			}
		}.start()
	}

	fun shareTheme() {
		val text = ThemeCodec.encode(prefs, themeConfig.modeKey)
		(getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
			.setPrimaryClip(ClipData.newPlainText("theme", text))
		startActivity(Intent.createChooser(
			Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text),
			getString(R.string.core_menu_share_theme)
		))
	}

	fun pasteTheme() {
		val input = EditText(this).apply { hint = "pith-theme:{…}" }
		AlertDialog.Builder(this).setTitle(R.string.core_menu_paste_theme).setView(input)
			.setPositiveButton(android.R.string.ok) { _, _ ->
				if (ThemeCodec.decode(input.text.toString(), prefs, themeConfig.modeKey)) { onSettingsImported(); recreate() }
				else toast(getString(R.string.core_theme_invalid))
			}
			.setNegativeButton(android.R.string.cancel, null).show()
	}

	private fun showHelp() {
		val b = AlertDialog.Builder(this).setTitle(R.string.core_menu_help).setMessage(info.help)
			.setPositiveButton(android.R.string.ok, null)
		if (info.wikiUrl.isNotEmpty()) b.setNeutralButton(R.string.core_wiki) { _, _ -> openUrl(info.wikiUrl) }
		b.show()
	}

	private fun showAbout() = AboutDialog.show(this, info.desc, info.license, info.sourceUrl, info.donateUrl)

	fun openUrl(url: String) {
		try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
		catch (e: ActivityNotFoundException) { toast(getString(R.string.core_no_app)) }
	}

	// View helpers //

	fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

	fun row(title: String, summary: String?, enabled: Boolean, widget: View? = null, click: (() -> Unit)? = null): View {
		val r = LinearLayout(this).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			setPadding(dp(20), dp(14), dp(20), dp(14))
			alpha = if (enabled) 1f else 0.4f
		}
		val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
		col.addView(TextView(this).apply { text = title; textSize = 16f; setTextColor(colors.fg) })
		if (!summary.isNullOrEmpty()) col.addView(TextView(this).apply {
			text = summary
			textSize = 13f
			alpha = 0.6f
			setTextColor(colors.fg)
		})
		r.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
		widget?.let { r.addView(it) }
		if (enabled && click != null) {
			r.setBackgroundResource(selectable())
			r.isFocusable = true
			r.setOnClickListener { click() }
		}
		return r
	}

	private fun arrow() = TextView(this).apply { text = "›"; textSize = 22f; alpha = 0.5f; setTextColor(colors.fg) }

	private fun selectable(): Int {
		val o = TypedValue()
		theme.resolveAttribute(android.R.attr.selectableItemBackground, o, true)
		return o.resourceId
	}
}
