package com.pulse.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.pulse.player.recognition.TikTokLink
import com.pulse.player.ui.components.RecognitionDialog
import com.pulse.player.ui.i18n.AppLanguage

abstract class RecognitionActivity : ComponentActivity() {
    protected abstract val viewModel: RecognitionViewModel
    protected abstract fun openSongSearch(query: String)
    protected abstract fun acceptMusicLink(text: String)
    protected open fun closePrompt() = Unit
    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.selectClip(uri, shared = false) else closePrompt()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or declined */ }

    @Composable
    protected fun RecognitionPrompt(language: AppLanguage) {
        val recognition by viewModel.recognition.collectAsState()

        androidx.compose.runtime.CompositionLocalProvider(com.pulse.player.ui.i18n.LocalLanguage provides language) {
        recognition?.let { state ->
            RecognitionDialog(
                state, language,
                onIdentify = viewModel::identifyClip,
                onSearch = { query ->
                    viewModel.dismissRecognition()
                    openSongSearch(query)
                },
                isTikTok = viewModel.playbackLink() != null,
                onDismiss = {
                    viewModel.dismissRecognition()
                    closePrompt()
                }
            )
        }
        }
    }

    protected fun pickAudioOrVideo() {
        filePicker.launch(arrayOf("audio/*", "video/*", "application/ogg"))
    }

    protected fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND ||
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        viewModel.dismissRecognition()
        val type = intent.type.orEmpty().substringBefore(';').lowercase()
        val item = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?.takeIf { it.isNotBlank() } ?: item?.text?.toString() ?: item?.uri?.toString()
        val media = type.startsWith("audio/") || type.startsWith("video/") || type == "application/ogg"
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: item?.uri
        val link = sharedText?.let(TikTokLink::fromText)
        val streamType = if (!media && uri?.scheme == "content") {
            runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
        } else ""
        val attached = media || streamType.startsWith("audio/") || streamType.startsWith("video/")
        when {
            attached && uri?.scheme == "content" -> viewModel.selectClip(uri, shared = true)
            link != null && this is ShareActivity -> acceptMusicLink(link.url.toString())
            link != null -> viewModel.selectLink(link, shared = true)
            media -> viewModel.selectClip(null, shared = true)
            !sharedText.isNullOrBlank() -> acceptMusicLink(sharedText)
            else -> closePrompt()
        }
    }

    protected fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
