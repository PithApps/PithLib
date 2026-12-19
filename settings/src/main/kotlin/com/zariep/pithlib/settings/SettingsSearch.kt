package com.zariep.pithlib.settings

class SearchEntry(val nodeId: String, val key: String?, val title: String, val path: String, val haystack: String)

object SettingsSearch {

	// [str] is normally context::getString. Rebuild after a language change.
	fun build(tree: SettingsTree, str: (Int) -> String): List<SearchEntry> {
		val out = ArrayList<SearchEntry>()
		walk(tree.root, tree.root, emptyList(), { if (it == 0) "" else str(it) }, out)
		return out
	}

	private fun walk(root: Node, n: Node, parents: List<String>, str: (Int) -> String, out: MutableList<SearchEntry>) {
		val title = str(n.title)
		val here = if (n === root) parents else parents + title

		if (n !== root) {
			out.add(SearchEntry(n.id, null, title, parents.joinToString(" › "), "$title ${str(n.summary)}".lowercase()))
		}

		n.items.forEach { i ->
			if (i is Header || i.key.isEmpty() || (i is Custom && !i.searchable)) return@forEach
			val extra = if (i is Choice) i.entries.joinToString(" ") { str(it) } else ""
			val t = str(i.title)
			out.add(SearchEntry(n.id, i.key, t, here.joinToString(" › "), "$t ${str(i.summary)} $extra".lowercase()))
		}
		n.children.forEach { walk(root, it, here, str, out) }
	}

	fun search(index: List<SearchEntry>, query: String, limit: Int = 50): List<SearchEntry> {
		val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
		if (tokens.isEmpty()) return emptyList()
		return index.filter { e -> tokens.all { e.haystack.contains(it) } }
			.sortedBy { if (it.title.lowercase().contains(tokens[0])) 0 else 1 }
			.take(limit)
	}
}
