package com.example

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.BrowserViewModel
import com.example.browser.ThemeMode
import com.example.ui.PaperSurfApp
import com.example.ui.theme.PaperSurfTheme

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()
    private var incomingUrl by mutableStateOf<Pair<Long, String>?>(null)
    private var incomingSearchQuery by mutableStateOf<Pair<Long, String>?>(null)
    private var incomingImportUri by mutableStateOf<Pair<Long, Uri>?>(null)
    private var incomingImportText by mutableStateOf<Pair<Long, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = when (state.settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            PaperSurfTheme(darkTheme = darkTheme) {
                PaperSurfApp(
                    viewModel = viewModel,
                    initialExternalUrl = incomingUrl,
                    externalSearchRequest = incomingSearchQuery,
                    externalImportUri = incomingImportUri,
                    externalImportText = incomingImportText,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val timestamp = System.nanoTime()
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val url = intent.dataString?.takeIf {
                    it.startsWith("http://", ignoreCase = true) ||
                        it.startsWith("https://", ignoreCase = true)
                }
                if (url != null) {
                    incomingUrl = timestamp to url
                }
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val selectedText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)
                    ?.toString()
                    ?.trim()
                if (!selectedText.isNullOrEmpty()) {
                    incomingSearchQuery = timestamp to selectedText
                }
            }
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (streamUri != null) {
                    incomingImportUri = timestamp to streamUri
                } else {
                    val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                    if (!sharedText.isNullOrEmpty()) {
                        incomingImportText = timestamp to sharedText
                    }
                }
            }
        }
    }
}
