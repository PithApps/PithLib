package com.zariep.pithlib.saf

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

// One file found through SAF. [type] is the name it was registered
class SafFile(val path: String, val date: Long, val type: String, val uri: Uri, val hidden: Boolean)

// Folder access through SAF. Each app extends this, registers the file
// types it wants, and reacts to [onGrantsChanged]/[onProblem]

open class SafAccess {

	companion object {
		const val RC_TREE = 0x7003
		private const val AUTH = "com.android.externalstorage.documents"
	}

	enum class Problem { NO_PICKER, WRONG_PROVIDER }

	private class Entry(val id: String, val name: String, val dir: Boolean, val date: Long)

	private val types = HashMap<String, String>() // extension -> type
	private val primary: String = Environment.getExternalStorageDirectory().path

	// register("audio", "mp3", "ogg")
	fun register(type: String, vararg extensions: String) {
		for (e in extensions) {
			types[e.substringAfterLast('.').lowercase()] = type
		}
	}

	protected open fun onGrantsChanged() {}
	protected open fun onProblem(c: Context, problem: Problem) {}

	fun trees(c: Context): List<Uri> = c.contentResolver.persistedUriPermissions
		.filter { it.isWritePermission && it.uri.authority == AUTH && it.uri.pathSegments.firstOrNull() == "tree" }
		.map { it.uri }

	fun pathOf(docId: String): String {
		val vol = docId.substringBefore(':')
		val rel = docId.substringAfter(':', "").trim('/')
		val root = when (vol) {
			"primary" -> primary
			"home" -> "$primary/Documents"
			else -> "/storage/$vol"
		}
		return if (rel.isEmpty()) root else "$root/$rel"
	}

	private fun docId(path: String): String {
		if (path == primary || path.startsWith("$primary/")) return "primary:" + path.removePrefix(primary).trim('/')
		val p = path.split('/')
		return p.getOrElse(2) { "" } + ":" + p.drop(3).joinToString("/")
	}

	fun treePath(tree: Uri): String = pathOf(DocumentsContract.getTreeDocumentId(tree))

	// Document uri for [path], or null when no granted folder covers it
	fun docUri(c: Context, path: String): Uri? {
		val tree = trees(c).firstOrNull { val t = treePath(it); path == t || path.startsWith("$t/") } ?: return null
		return DocumentsContract.buildDocumentUriUsingTree(tree, docId(path))
	}

	// Opens the system folder picker, starting at [dir] where supported
	fun request(a: Activity, dir: String?) {
		val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
			Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
				Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
		if (dir != null && Build.VERSION.SDK_INT >= 26)
			i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUri(AUTH, docId(dir)))
		try { a.startActivityForResult(i, RC_TREE) } catch (_: Exception) { onProblem(a, Problem.NO_PICKER) }
	}

	// Keeps the grant returned by [request]
	fun accept(c: Context, data: Intent?): Boolean {
		val u = data?.data ?: return false
		if (u.authority != AUTH) { onProblem(c, Problem.WRONG_PROVIDER); return false }
		return try {
			c.contentResolver.takePersistableUriPermission(u,
				Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
			onGrantsChanged()
			true
		} catch (_: SecurityException) { false }
	}

	fun release(c: Context, tree: Uri) {
		try {
			c.contentResolver.releasePersistableUriPermission(tree,
				Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
		} catch (_: SecurityException) { }
		onGrantsChanged()
	}

	// Registered files in the granted folders that are hidden, or missing from [known]
	fun find(c: Context, known: Set<String>): List<SafFile> {
		val out = ArrayList<SafFile>()
		val seen = HashSet<String>() // granted folders may overlap
		for (tree in trees(c)) {
			val root = DocumentsContract.getTreeDocumentId(tree)
			val dotted = root.substringAfter(':').split('/').any { it.startsWith(".") }
			walk(c.contentResolver, tree, root, dotted, known, seen, out)
		}
		return out
	}

	private fun walk(cr: ContentResolver, tree: Uri, id: String, hidden: Boolean,
	known: Set<String>, seen: MutableSet<String>, out: MutableList<SafFile>) {
		val kids = list(cr, tree, id)
		val hide = hidden || kids.any { it.name == ".nomedia" }
		for (k in kids) {
			// system trash
			if (k.name.startsWith(".trashed-") || k.name.startsWith(".pending-") || k.name == ".thumbnails") continue
			if (k.dir) {
				if (pathOf(k.id) != "$primary/Android") {
					walk(cr, tree, k.id, hide || k.name.startsWith("."), known, seen, out)
				}
				continue
			}
			val type = types[k.name.substringAfterLast('.', "").lowercase()] ?: continue
			val path = pathOf(k.id)
			if (!seen.add(path)) continue
			if (hide || k.name.startsWith(".") || path !in known)
				out.add(SafFile(path, k.date, type, DocumentsContract.buildDocumentUriUsingTree(tree, k.id), true))
		}
	}

	private fun list(cr: ContentResolver, tree: Uri, id: String): List<Entry> {
		val out = ArrayList<Entry>()
		val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, id)
		val proj = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME,
			Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED)

		try {
			cr.query(uri, proj, null, null, null)?.use { q ->
				while (q.moveToNext()) {
					val name = q.getString(1) ?: continue
					out.add(Entry(q.getString(0), name, q.getString(2) == Document.MIME_TYPE_DIR, q.getLong(3)))
				}
			}
		} catch (_: Exception) { /* folder removed or grant revoked */ }
		return out
	}
}
