package com.pulse.player.recognition

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import com.pulse.player.MainActivity
import com.pulse.player.R
import com.pulse.player.ShareActivity
import com.pulse.player.ui.i18n.AppLanguage
import com.pulse.player.ui.i18n.captureStrings
import com.pulse.player.ui.i18n.recognitionStrings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow

internal object PlaybackSession {
    val state = MutableStateFlow<Recognition?>(null)
    var id = 0L
        private set
    var token = ""
    var shared = false
    var link: Uri? = null
    var doubleCheck = false
    private var retryClips: List<ByteArray>? = null
    private var expires = 0L

    fun retainForRetry(clips: List<ByteArray>) {
        retryClips = clips
        expires = SystemClock.elapsedRealtime() + 180_000
        val current = id
        Handler(Looper.getMainLooper()).postDelayed({
            if (id == current) retryClips = null
        }, 180_000)
    }

    fun takeRetry() = retryClips?.takeIf { SystemClock.elapsedRealtime() < expires }.also { retryClips = null }

    val packages = listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.zhiliaoapp.musically.go")

    fun installed(context: Context): Map<String, Int> = packages.mapNotNull { name ->
        try {
            name to context.packageManager.getApplicationInfo(name, 0).uid
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }.toMap()

    fun clear(context: Context) {
        id++
        retryClips = null
        shared = false
        link = null
        doubleCheck = false
        state.value = null
        token = ""
        context.stopService(Intent(context, PlaybackRecognitionService::class.java))
        context.getSystemService(NotificationManager::class.java).cancel(RESULT)
    }

    const val RESULT = 9143
}

@RequiresApi(29)
class PlaybackRecognitionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var running: Job? = null
    private var session = -1L
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val lang by lazy {
        AppLanguage.fromCode(getSharedPreferences("pulse_app_prefs", MODE_PRIVATE).getString("app_lang", "en"))
    }
    private val labels by lazy { captureStrings(lang) }
    private val strings by lazy { recognitionStrings(lang) }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val request = intent?.getLongExtra("session", -1L)
        if (request == null || request != PlaybackSession.id) {
            if (running?.isActive != true) stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent.action == "stop") {
            PlaybackSession.clear(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (running?.isActive == true && session == request) return START_NOT_STICKY
        running?.cancel()
        session = request
        val grant = IntentCompat.getParcelableExtra(intent, "grant", Intent::class.java)
        val uid = intent.getIntExtra("uid", -1)
        if (grant == null || uid !in PlaybackSession.installed(this).values) {
            PlaybackSession.state.value = Recognition.CaptureFailed
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            notifications.createNotificationChannel(
                NotificationChannel("identify", "Pulse · TikTok", NotificationManager.IMPORTANCE_DEFAULT)
            )
            startForeground(9142, notification(labels.listening, true),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            val manager = getSystemService(MediaProjectionManager::class.java)
            val projection = checkNotNull(manager.getMediaProjection(Activity.RESULT_OK, grant))
            running = scope.launch { runSession(projection, uid, request) }
        } catch (_: Exception) {
            PlaybackSession.state.value = Recognition.CaptureFailed
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private suspend fun runSession(projection: MediaProjection, uid: Int, request: Long) {
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                if (request == PlaybackSession.id && PlaybackSession.state.value == Recognition.Listening) {
                    PlaybackSession.state.value = Recognition.CaptureFailed
                    running?.cancel()
                    stopSelf()
                }
            }
        }
        try {
            val clips = try {
                projection.registerCallback(callback, Handler(Looper.getMainLooper()))
                val doubleCheck = PlaybackSession.doubleCheck
                withContext(Dispatchers.IO) { sample(projection, uid, doubleCheck) }
            } finally {
                projection.unregisterCallback(callback)
                projection.stop()
            }
            currentCoroutineContext().ensureActive()
            if (request != PlaybackSession.id || PlaybackSession.state.value != Recognition.Listening) return
            if (clips.isEmpty()) {
                finish(request, Recognition.Silent)
                return
            }
            PlaybackSession.state.value = Recognition.Working
            notifications.notify(9142, notification(strings.working, true))
            val api = AudD()
            val token = PlaybackSession.token
            val result = recognizePlayback(clips) { wav ->
                if (request != PlaybackSession.id) throw CancellationException()
                api.recognize(wav, token)
            }
            if (request == PlaybackSession.id && result.isAccessError()) PlaybackSession.retainForRetry(clips)
            finish(request, result)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            finish(request, Recognition.CaptureFailed)
        } finally {
            if (request == PlaybackSession.id) PlaybackSession.token = ""
            if (session == request) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private suspend fun sample(projection: MediaProjection, uid: Int, doubleCheck: Boolean): List<ByteArray> {
        check(checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        val config = AudioPlaybackCaptureConfiguration.Builder(projection).addMatchingUid(uid).build()
        val min = AudioRecord.getMinBufferSize(PlaybackSample.RATE, AudioFormat.CHANNEL_IN_STEREO,
            AudioFormat.ENCODING_PCM_16BIT)
        check(min > 0)
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_IN_STEREO).setSampleRate(PlaybackSample.RATE).build()
        val recorder = AudioRecord.Builder().setAudioPlaybackCaptureConfig(config)
            .setAudioFormat(format).setBufferSizeInBytes(maxOf(min * 2, PlaybackSample.BLOCK * 10)).build()
        try {
            recorder.startRecording()
            check(recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING)
            val sample = PlaybackSample()
            val block = ShortArray(PlaybackSample.BLOCK)
            val deadline = SystemClock.elapsedRealtime() + 25_000
            while (!sample.full && SystemClock.elapsedRealtime() < deadline) {
                currentCoroutineContext().ensureActive()
                val count = recorder.read(block, 0, block.size, AudioRecord.READ_NON_BLOCKING)
                check(count >= 0)
                if (count == 0) delay(10) else sample.append(block, count)
            }
            return sample.clips(doubleCheck)
        } finally {
            recorder.release()
        }
    }

    private fun finish(request: Long, result: Recognition) {
        if (request != PlaybackSession.id || PlaybackSession.state.value == null) return
        PlaybackSession.state.value = result
        val message = when (result) {
            is Recognition.Match -> {
                val song = listOf(result.artist, result.title).filter { it.isNotBlank() }.joinToString(" — ")
                if (result.tentative) "${strings.possible} · $song" else song
            }
            Recognition.Conflict -> labels.conflict
            Recognition.Silent -> labels.silent
            Recognition.NoMatch -> strings.noMatch
            Recognition.CaptureFailed -> labels.failed
            Recognition.KeyRequired -> strings.keyRequired
            Recognition.Quota -> labels.quota
            Recognition.AccessDenied -> labels.denied
            Recognition.TokenError -> strings.tokenError
            else -> strings.unavailable
        }
        if (notifications.areNotificationsEnabled()) {
            notifications.notify(PlaybackSession.RESULT, notification(message, false))
        }
    }

    private fun notification(text: String, active: Boolean): android.app.Notification {
        val open = if (PlaybackSession.shared) Intent(this, ShareActivity::class.java)
            else Intent(this, MainActivity::class.java)
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val builder = NotificationCompat.Builder(this, "identify")
            .setSmallIcon(R.drawable.ic_pulse_notification)
            .setContentTitle("Pulse · TikTok").setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true).setOngoing(active).setAutoCancel(!active)
            .setSilent(active)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
        if (active) {
            val stop = Intent(this, PlaybackRecognitionService::class.java).setAction("stop")
                .putExtra("session", session)
            builder.addAction(0, strings.cancel, PendingIntent.getService(this, session.toInt(), stop, PendingIntent.FLAG_IMMUTABLE))
        }
        return builder.build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
