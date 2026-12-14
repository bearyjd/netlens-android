package com.ventouxlabs.netlens.feature.diagnosis

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Its own subclass so the manifest entry cannot collide with another module's FileProvider. */
class DiagnosisReportFileProvider : FileProvider()

internal const val DIAGNOSIS_REPORT_DIR = "diagnosis-reports"

/**
 * Writes the previewed CSV to the private cache and offers it to the app the user picks. This is the
 * only place a report file is created, so closing the preview leaves nothing behind.
 */
internal fun shareDiagnosisCsv(context: Context, title: String, csv: String) {
    val uri = try {
        val directory = File(context.cacheDir, DIAGNOSIS_REPORT_DIR).apply { mkdirs() }
        // Named after its content: a later, different report never changes a file already shared.
        val digest = MessageDigest.getInstance("SHA-256").digest(csv.toByteArray())
        val name = digest.take(6).joinToString("") { "%02x".format(it) }
        val file = File(directory, "netlens-diagnosis-$name.csv").apply { writeText(csv) }
        FileProvider.getUriForFile(context, "${context.packageName}.diagnosis.reports", file)
    } catch (_: IOException) {
        Toast.makeText(context, R.string.diagnosis_csv_share_failed, Toast.LENGTH_LONG).show()
        return
    }
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, title))
}
