package com.example

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.ui.PendingDownloadDraft
import com.example.ui.VdmAppRoot
import com.example.ui.VdmViewModel
import com.example.ui.theme.VdmTheme

class MainActivity : ComponentActivity() {

    private val viewModel: VdmViewModel by viewModels {
        val app = application as VdmApplication
        VdmViewModel.Factory(app.repository, app.engine)
    }

    private var incomingMagnet by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.BLACK),
            navigationBarStyle = SystemBarStyle.dark(Color.BLACK)
        )
        handleIncomingIntent(intent)

        setContent {
            VdmTheme {
                VdmAppRoot(
                    viewModel = viewModel,
                    incomingTorrentMagnet = incomingMagnet,
                    onConsumeIncomingMagnet = { incomingMagnet = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            inspectClipboardForLinks()
        }
    }

    private fun inspectClipboardForLinks() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount > 0) {
            val text = clip.getItemAt(0).coerceToText(this)?.toString().orEmpty()
            if (text.isNotBlank()) {
                viewModel.offerClipboardUrl(text)
            }
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                if (sharedText.startsWith("magnet:?", ignoreCase = true)) {
                    incomingMagnet = sharedText
                } else {
                    val urlMatch = Regex("https?://\\S+", RegexOption.IGNORE_CASE).find(sharedText)?.value
                    if (!urlMatch.isNullOrBlank()) {
                        viewModel.openAddSheetWithDraft(PendingDownloadDraft(url = urlMatch))
                    }
                }
            }
            Intent.ACTION_VIEW -> {
                val dataStr = intent.dataString?.trim().orEmpty()
                if (dataStr.startsWith("magnet:?", ignoreCase = true)) {
                    incomingMagnet = dataStr
                } else if (dataStr.startsWith("http://", true) || dataStr.startsWith("https://", true)) {
                    viewModel.openAddSheetWithDraft(PendingDownloadDraft(url = dataStr))
                }
            }
        }
    }
}
