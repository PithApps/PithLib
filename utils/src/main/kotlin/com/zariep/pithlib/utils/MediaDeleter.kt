package com.zariep.pithlib.utils

import android.app.Activity
import android.app.AlertDialog
import android.app.RecoverableSecurityException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore

/*
	Deletes MediaStore items
	- 11+: system dialog
	- 10 (scoped): system dialog, once per file the app does not own
	- 10 legacy, 9- : our own dialog, since the system would delete silently
	State is saved with the activity, so a recreation while a system dialog is open loses nothing.
*/
class MediaDeleter(private val a: Activity, private val done: (List<Uri>, Int) -> Unit) {
	private var pending = ArrayList<Uri>()
	private var deleted = ArrayList<Uri>()
	private var failed = 0

	fun delete(uris: List<Uri>, title: Int, message: CharSequence?) {
		if (uris.isEmpty() || pending.isNotEmpty()) return
		val items = ArrayList(uris)
		val silent = Build.VERSION.SDK_INT < 29 ||
			(Build.VERSION.SDK_INT == 29 && Environment.isExternalStorageLegacy())
		if (!silent) { start(items); return }
		AlertDialog.Builder(a).setTitle(title).setMessage(message)
			.setPositiveButton(title) { _, _ -> start(items) }
			.setNegativeButton(android.R.string.cancel, null).show()
	}

	private fun start(items: ArrayList<Uri>) {
		pending = items; deleted = ArrayList(); failed = 0
		if (Build.VERSION.SDK_INT >= 30) {
			try { ask(MediaStore.createDeleteRequest(a.contentResolver, pending).intentSender) }
			catch (e: Exception) { failed = pending.size; finish() }
		} else step()
	}

	// API 29-: one by one
	private fun step() {
		while (pending.isNotEmpty()) {
			val uri = pending[0]
			try {
				if (a.contentResolver.delete(uri, null, null) > 0) deleted.add(uri) else failed++
			} catch (e: SecurityException) {
				if (Build.VERSION.SDK_INT >= 29 && e is RecoverableSecurityException) {
					try { ask(e.userAction.actionIntent.intentSender); return } // resumes in onResult
					catch (x: Exception) { failed++ }
				} else failed++
			} catch (e: Exception) { failed++ }
			pending.removeAt(0)
		}
		finish()
	}

	private fun ask(sender: android.content.IntentSender) =
		a.startIntentSenderForResult(sender, REQUEST, null, 0, 0, 0)

	fun onResult(rc: Int, res: Int): Boolean {
		if (rc != REQUEST) return false
		if (pending.isEmpty()) return true
		if (res != Activity.RESULT_OK) finish() // cancelled: report what was already deleted
		else if (Build.VERSION.SDK_INT >= 30) { deleted.addAll(pending); finish() }
		else step() // access granted: retry the same item
		return true
	}

	private fun finish() {
		val d = deleted
		val f = failed
		pending = ArrayList()
		deleted = ArrayList()
		failed = 0
		if (d.isNotEmpty() || f > 0) done(d, f)
	}

	fun save(b: Bundle) {
		b.putParcelableArrayList(K_PENDING, pending)
		b.putParcelableArrayList(K_DELETED, deleted)
		b.putInt(K_FAILED, failed)
	}

	@Suppress("DEPRECATION")
	fun restore(b: Bundle) {
		pending = b.getParcelableArrayList<Uri>(K_PENDING) ?: ArrayList()
		deleted = b.getParcelableArrayList<Uri>(K_DELETED) ?: ArrayList()
		failed = b.getInt(K_FAILED)
	}

	private companion object {
		const val REQUEST = 0x5D01
		const val K_PENDING = "pith_del_pending"
		const val K_DELETED = "pith_del_done"
		const val K_FAILED = "pith_del_failed"
	}
}
