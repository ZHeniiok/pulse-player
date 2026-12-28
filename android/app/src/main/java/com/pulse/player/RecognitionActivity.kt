package com.pulse.player

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.pulse.player.recognition.PlaybackRecognitionService
import com.pulse.player.recognition.PlaybackSession
import com.pulse.player.recognition.Recognition
import com.pulse.player.recognition.TikTokLink
import com.pulse.player.recognition.isAccessError
import com.pulse.player.ui.components.RecognitionDialog
import com.pulse.player.ui.i18n.AppLanguage

abstract class RecognitionActivity : ComponentActivity() {
    protected abstract val viewModel: RecognitionViewModel
    protected abstract fun acceptMusicLink(text: String)
    protected open fun closePrompt() = Unit
    protected open fun returnToVideo() { moveTaskToBack(true) }

    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.selectClip(uri, shared = false) else closePrompt()
    }

    private var permissionSession = -1L

    private val projectionRequest = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (permissionSession != PlaybackSession.id) return@registerForActivityResult
        val data = result.data
        val link = PlaybackSession.link
        if (Build.VERSION.SDK_INT >= 29 && data != null && result.resultCode == RESULT_OK && link != null) {
            val installed = PlaybackSession.installed(this)
            val target = installed.keys.firstOrNull { name ->
                Intent(Intent.ACTION_VIEW, link).setPackage(name).resolveActivity(packageManager) != null
            } ?: installed.keys.firstOrNull()
            if (target != null) {
                val service = Intent(this, PlaybackRecognitionService::class.java)
                    .putExtra("session", permissionSession)
                    .putExtra("grant", data).putExtra("uid", installed.getValue(target))
                PlaybackSession.state.value = Recognition.Listening
                try {
                    ContextCompat.startForegroundService(this, service)
                    // Sharing already left the clip open. Reloading the short URL can restart the feed.
                    if (PlaybackSession.shared) {
                        returnToVideo()
                    } else {
                        runCatching {
                            startActivity(Intent(Intent.ACTION_VIEW, link).setPackage(target)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                } catch (_: RuntimeException) {
                    PlaybackSession.state.value = Recognition.CaptureFailed
                }
            } else PlaybackSession.state.value = Recognition.CaptureFailed
        } else PlaybackSession.state.value = Recognition.CaptureFailed
    }

    private val audioPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (permissionSession != PlaybackSession.id) return@registerForActivityResult
        if (granted) requestPlaybackAccess() else PlaybackSession.state.value = Recognition.CaptureFailed
    }

    private fun requestPlaybackAccess() {
        if (Build.VERSION.SDK_INT < 29 || PlaybackSession.installed(this).isEmpty()) {
            PlaybackSession.state.value = Recognition.CaptureFailed
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            val manager = getSystemService(MediaProjectionManager::class.java)
            projectionRequest.launch(manager.createScreenCaptureIntent())
        }
    }

    private val captureNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (permissionSession == PlaybackSession.id) requestPlaybackAccess()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or declined */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        permissionSession = savedInstanceState?.getLong("permissionSession", -1L) ?: -1L
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("permissionSession", permissionSession)
        super.onSaveInstanceState(outState)
    }

    @Composable
    protected fun RecognitionPrompt(language: AppLanguage) {
        val recognition by viewModel.recognition.collectAsState()

        val live by PlaybackSession.state.collectAsState()
        val link = if (live != null) PlaybackSession.link else viewModel.playbackLink()
        val shared = if (live != null) PlaybackSession.shared else viewModel.fromShareSheet()
        (live ?: recognition)?.let { state ->
            RecognitionDialog(
                state, language,
                onIdentify = { key ->
                    PlaybackSession.clear(this@RecognitionActivity)
                    viewModel.identifyClip(key)
                },
                onListen = if (Build.VERSION.SDK_INT >= 29 && link != null) {
                    { key, doubleCheck ->
                        val retry = if (live != null && state.isAccessError() && !key.isNullOrBlank()) {
                            PlaybackSession.takeRetry()
                        } else null
                        PlaybackSession.clear(this@RecognitionActivity)
                        permissionSession = PlaybackSession.id
                        PlaybackSession.link = link
                        PlaybackSession.shared = shared
                        PlaybackSession.doubleCheck = doubleCheck
                        val token = viewModel.playbackToken(key)
                        if (retry != null) viewModel.retryAudio(token, retry) else {
                            PlaybackSession.token = token
                            if (Build.VERSION.SDK_INT >= 33 &&
                                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) captureNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else requestPlaybackAccess()
                        }
                    }
                } else null,
                liveResult = live != null,
                onPickFile = {
                    PlaybackSession.clear(this@RecognitionActivity)
                    viewModel.dismissRecognition()
                    pickAudioOrVideo()
                },
                onDismiss = {
                    PlaybackSession.clear(this@RecognitionActivity)
                    viewModel.dismissRecognition()
                    closePrompt()
                }
            )
        }
    }

    protected fun pickAudioOrVideo() {
        filePicker.launch(arrayOf("audio/*", "video/*", "application/ogg"))
    }

    protected fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND ||
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        PlaybackSession.clear(this)
        viewModel.dismissRecognition()
        val type = intent.type.orEmpty().substringBefore(';').lowercase()
        val item = intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val sharedText = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?.takeIf { it.isNotBlank() } ?: item?.text?.toString() ?: item?.uri?.toString()
        val media = type.startsWith("audio/") || type.startsWith("video/") || type == "application/ogg"
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: item?.uri
        val link = sharedText?.let(TikTokLink::fromText)
        val streamType = if (!media && uri?.scheme == "content" && intent.hasExtra(Intent.EXTRA_STREAM)) {
            runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
        } else ""
        val attached = media || streamType.startsWith("audio/") || streamType.startsWith("video/")
        when {
            attached && uri?.scheme == "content" -> viewModel.selectClip(uri, shared = true)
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
