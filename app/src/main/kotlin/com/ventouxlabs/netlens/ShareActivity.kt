package com.ventouxlabs.netlens

import android.content.ContentResolver
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import com.ventouxlabs.netlens.core.billing.LocalProStatus
import com.ventouxlabs.netlens.core.billing.ProStatus
import com.ventouxlabs.netlens.core.network.SharedHost
import com.ventouxlabs.netlens.navigation.NetLensNavHost
import com.ventouxlabs.netlens.navigation.ShareChooser
import com.ventouxlabs.netlens.ui.theme.NetLensTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

internal fun Intent.sharedHost(): SharedHost? = try {
    val clip = clipData
    when {
        action != Intent.ACTION_SEND || type != "text/plain" -> null
        data != null || hasExtra(Intent.EXTRA_STREAM) -> null
        clip != null && clip.itemCount != 1 -> null
        clip?.getItemAt(0)?.intent != null -> null
        // Browsers can attach a content URI for the share sheet thumbnail. Never
        // resolve it or coerce clip data to text. Only EXTRA_TEXT supplies a host.
        clip?.getItemAt(0)?.uri?.let { it.scheme != ContentResolver.SCHEME_CONTENT } == true -> null
        else -> SharedHost.parse(getCharSequenceExtra(Intent.EXTRA_TEXT))
    }
} catch (_: RuntimeException) {
    // Malformed parcel from another app. Do not log its contents.
    null
}

@AndroidEntryPoint
class ShareActivity : ComponentActivity() {
    @Inject lateinit var proStatus: ProStatus
    private val viewModel: MainViewModel by viewModels()
    private var shared: SharedHost? = null
    private var generation by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        generation = savedInstanceState?.getInt("generation") ?: 0
        shared = if (savedInstanceState == null) intent.sharedHost() else {
            savedInstanceState.getString("host")?.let { host ->
                SharedHost(host, savedInstanceState.getInt("port").takeIf { it > 0 })
            }
        }
        // Navigation also reads the activity intent. Never expose sender-supplied deep links to it.
        setIntent(Intent())
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.decorView.filterTouchesWhenObscured = true
        setContent {
            val mode by viewModel.themeMode.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalProStatus provides proStatus) {
                NetLensTheme(themeMode = mode) {
                    Surface(Modifier.safeDrawingPadding()) {
                        key(generation) {
                            NetLensNavHost(rememberNavController(), shareChooser = { run ->
                                ShareChooser(shared, onRun = run, onCancel = ::finish)
                            })
                        }
                    }
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("generation", generation)
        outState.putString("host", shared?.host)
        outState.putInt("port", shared?.port ?: 0)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(Intent())
        shared = intent.sharedHost()
        generation++
    }
}
