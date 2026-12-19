package com.zariep.pithlib.settings

import android.content.Context
import android.view.View

// Titles and summaries are string resource ids (0 = no summary), resolved when shown so they follow the current locale
open class Item(val key: String, val title: Int, val summary: Int = 0, val dep: String? = null) {
	// Runs after the user changes this item
	var onChange: (SettingsActivity.() -> Unit)? = null
}

fun <T : Item> T.then(block: SettingsActivity.() -> Unit): T = apply { onChange = block }

class Header(title: Int) : Item("", title)
class Sw(key: String, title: Int, summary: Int = 0, val def: Boolean = false, dep: String? = null) : Item(key, title, summary, dep)

// [entries] are string resource ids, parallel to [values]
class Choice(key: String, title: Int, summary: Int, val entries: List<Int>, val values: List<String>, val def: String, dep: String? = null) : Item(key, title, summary, dep)

// Choice whose options are computed when shown. The stored value is the option itself
class DynChoice(
	key: String, title: Int, summary: Int, val def: String,
	val options: (Context) -> List<String>,
	dep: String? = null,
	val label: (Context, String) -> String = { _, v -> v }
) : Item(key, title, summary, dep)

class Slider(key: String, title: Int, val min: Int, val max: Int, val def: Int, val unit: String = "", summary: Int = 0, dep: String? = null) : Item(key, title, summary, dep)

// [fallback] is the color shown when unset
class ColorPref(key: String, title: Int, summary: Int = 0, dep: String? = null, val fallback: ((Context) -> Int)? = null) : Item(key, title, summary, dep)

class Act(key: String, title: Int, summary: Int = 0, val run: SettingsActivity.() -> Unit) : Item(key, title, summary)

// App-specific rows, such as a list of installed files. Build them with [SettingsActivity.row].
class Custom(key: String, title: Int, val searchable: Boolean = false, val views: SettingsActivity.(enabled: Boolean) -> List<View>) : Item(key, title)

class Node(val id: String, val title: Int, val summary: Int, val children: List<Node>, val items: List<Item>) {
	val isLeaf get() = children.isEmpty()
}

fun menu(id: String, title: Int, summary: Int, vararg c: Node?) = Node(id, title, summary, c.filterNotNull(), emptyList())
fun leaf(id: String, title: Int, summary: Int, vararg i: Item?) = Node(id, title, summary, emptyList(), i.filterNotNull())

class SettingsTree(val root: Node) {
	fun find(id: String, n: Node = root): Node? {
		if (n.id == id) return n
		for (c in n.children) {
			find(id, c)?.let { return it }
		}
		return null
	}

	// Ids from the root down to [id]
	fun pathTo(id: String, n: Node = root): ArrayList<String>? {
		if (n.id == id) return arrayListOf(n.id)
		for (c in n.children) {
			pathTo(id, c)?.let { it.add(0, n.id); return it }
		}
		return null
	}
}
