package com.zariep.pithlib.theme

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

// The About dialog every app in the suite shows
object AboutDialog {

	// [context] must be an Activity, so the dialog can be shown and takes its theme
	fun show(context: Context, desc: Int, license: Int = 0, sourceUrl: String = "", donateUrl: String = "") {
		val name = context.applicationInfo.loadLabel(context.packageManager)
		val version = try {
			context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
		} catch (e: Exception) { "" }
		val message = listOf(version, context.getString(desc), if (license == 0) "" else context.getString(license))
			.filter { it.isNotEmpty() }
			.joinToString("\n\n")

		val b = AlertDialog.Builder(context)
			.setTitle(context.getString(R.string.core_about_title, name))
			.setMessage(message)
			.setPositiveButton(android.R.string.ok, null)
		if (sourceUrl.isNotEmpty()) b.setNeutralButton(R.string.core_source) { _, _ -> openUrl(context, sourceUrl) }
		if (donateUrl.isNotEmpty()) b.setNegativeButton(R.string.core_donate) { _, _ -> openUrl(context, donateUrl) }
		b.show()
	}

	private fun openUrl(context: Context, url: String) {
		try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
		catch (e: ActivityNotFoundException) { Toast.makeText(context, R.string.pith_no_app, Toast.LENGTH_SHORT).show() }
	}
}
