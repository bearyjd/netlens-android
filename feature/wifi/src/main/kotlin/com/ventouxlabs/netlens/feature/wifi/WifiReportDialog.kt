package com.ventouxlabs.netlens.feature.wifi

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.network.export.ResultExporter
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WifiReportProvider : FileProvider()

internal suspend fun wifiCsvIntent(context: Context, title: String, csv: String): Intent = withContext(Dispatchers.IO) {
    // A fresh file keeps a later share from changing the bytes an earlier recipient can read.
    val directory = File(context.cacheDir, "wifi-reports").apply { mkdirs() }
    val file = File.createTempFile("netlens-wifi-", ".csv", directory)
    file.writeText(csv)
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.wifi.reports", file)
    Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri(title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

@Composable
internal fun WifiReportDialog(title: String, csv: String, text: String? = null, onClose: () -> Unit) {
    val context = LocalContext.current
    val isPro by LocalProStatus.current.isPro.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var showCsv by remember { mutableStateOf(text == null) }
    var writing by remember { mutableStateOf(false) }
    val preview = if (showCsv || text == null) csv else text
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = {
            Column(
                Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(if (text == null) R.string.wifi_csv_privacy else R.string.wifi_compare_privacy))
                if (isPro && showCsv) Text(stringResource(R.string.wifi_csv_cache))
                if (text != null) {
                    TextButton(enabled = !writing, onClick = { showCsv = !showCsv }) {
                        Text(stringResource(if (showCsv) R.string.wifi_export_show_text else R.string.wifi_export_show_csv))
                    }
                }
                Text(preview, style = if (showCsv) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {
            TextButton(onClick = { ResultExporter.copyToClipboard(context, title, preview) }) {
                Text(stringResource(R.string.wifi_report_copy))
            }
            if (isPro) {
                TextButton(enabled = !writing, onClick = {
                    if (!showCsv) {
                        ResultExporter.shareAsText(context, title, preview)
                    } else if (!writing) {
                        writing = true
                        scope.launch {
                            try {
                                val send = wifiCsvIntent(context, title, preview)
                                if (isPro) context.startActivity(Intent.createChooser(send, title))
                            } catch (_: IOException) {
                                Toast.makeText(context, R.string.wifi_csv_failed, Toast.LENGTH_LONG).show()
                            } finally {
                                writing = false
                            }
                        }
                    }
                }) { Text(stringResource(R.string.wifi_report_share)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.wifi_survey_compare_close)) }
        },
    )
}
