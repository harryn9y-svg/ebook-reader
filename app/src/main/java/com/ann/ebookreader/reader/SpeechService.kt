package com.ann.ebookreader.reader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import com.ann.ebookreader.MainActivity
import com.ann.ebookreader.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Works the book that is being read aloud. */
interface SpeechControl {
    fun play()
    fun pause()
    fun skip(by: Int)
    fun stop()
}

data class Speech(val title: String, val playing: Boolean, val control: SpeechControl)

/** The book being read aloud, null when none is. Set it from the main thread. */
object NowSpeaking {
    private val _speech = MutableStateFlow<Speech?>(null)
    val speech: StateFlow<Speech?> = _speech.asStateFlow()

    fun set(context: Context, speech: Speech?) {
        val starts = _speech.value == null && speech != null
        _speech.value = speech
        if (!starts) return
        try {
            context.startForegroundService(Intent(context, SpeechService::class.java))
        } catch (e: IllegalStateException) {
            // Not allowed from the background. The voice still works while the app is open.
            Log.w("SpeechService", e)
        }
    }
}

/**
 * Keeps the app alive while it reads aloud with the screen off, and shows Android's own media controls
 * for it. The voice itself belongs to the open book; this only passes on what is pressed.
 */
class SpeechService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var session: MediaSession
    private lateinit var audio: AudioManager
    private lateinit var wakeLock: PowerManager.WakeLock
    private var awake: Job? = null
    private var lastStart = 0
    private var hasFocus = false
    /** Silenced by a call or another app, not by the reader. */
    private var interrupted = false

    private val control get() = NowSpeaking.speech.value?.control

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(AudioManager::class.java)
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ebookreader:speech")
        wakeLock.setReferenceCounted(false)
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.speak), NotificationManager.IMPORTANCE_LOW))
        session = MediaSession(this, "speech").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() { control?.play() }
                override fun onPause() { control?.pause() }
                override fun onSkipToNext() { control?.skip(1) }
                override fun onSkipToPrevious() { control?.skip(-1) }
                override fun onStop() { control?.stop() }
            })
            isActive = true
        }
        // Headphones were pulled out: never go on through the loudspeaker.
        registerReceiver(unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStart = startId
        when (intent?.action) {
            PLAY -> control?.play()
            PAUSE -> control?.pause()
            NEXT -> control?.skip(1)
            PREVIOUS -> control?.skip(-1)
            STOP -> control?.stop()
        }
        // Android expects this after every start, even when there is nothing left to say.
        showNotification(NowSpeaking.speech.value)
        if (following == null) following = scope.launch { NowSpeaking.speech.collect(::show) } else show(NowSpeaking.speech.value)
        return START_NOT_STICKY
    }

    private var following: Job? = null

    /** Also replaces the one already shown. */
    private fun showNotification(speech: Speech?) {
        val notification = notification(speech)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(ID, notification)
        }
    }

    private fun show(speech: Speech?) {
        if (speech == null) {
            rest()
            leaveFocus()
            stopForeground(STOP_FOREGROUND_REMOVE)
            // A newer start that is still on its way keeps the service.
            stopSelf(lastStart)
            return
        }
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, speech.title).build())
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP,
                )
                .setState(
                    if (speech.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    1f,
                )
                .build(),
        )
        showNotification(speech)
        if (!speech.playing) {
            rest()
            return
        }
        interrupted = false
        stayAwake()
        // Refused during a call.
        if (!hasFocus && !takeFocus()) speech.control.pause()
    }

    /** The processor must not sleep between two sentences. Renewed, so that a mistake can never drain the battery. */
    private fun stayAwake() {
        if (awake?.isActive == true) return
        awake = scope.launch {
            while (true) {
                wakeLock.acquire(AWAKE * 2)
                delay(AWAKE)
            }
        }
    }

    private fun rest() {
        awake?.cancel()
        awake = null
        if (wakeLock.isHeld) wakeLock.release()
    }

    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
        .setOnAudioFocusChangeListener(::onFocus)
        .build()

    private fun takeFocus(): Boolean {
        hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasFocus
    }

    private fun leaveFocus() {
        audio.abandonAudioFocusRequest(focus)
        hasFocus = false
    }

    private fun onFocus(change: Int) {
        val playing = NowSpeaking.speech.value?.playing == true
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                if (interrupted) control?.play()
                interrupted = false
            }
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                control?.pause()
                interrupted = false
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                control?.pause()
                interrupted = playing
            }
        }
    }

    private val unplugged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            control?.pause()
        }
    }

    private fun notification(speech: Speech?): Notification {
        val playing = speech?.playing == true
        fun action(icon: Int, label: Int, name: String) =
            Notification.Action.Builder(Icon.createWithResource(this, icon), getString(label), command(name)).build()
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_listen)
            .setContentTitle(speech?.title ?: getString(R.string.app_name))
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setDeleteIntent(command(STOP))
            .setOngoing(playing)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(action(android.R.drawable.ic_media_previous, R.string.sentence_before, PREVIOUS))
            .addAction(
                if (playing) action(android.R.drawable.ic_media_pause, R.string.pause, PAUSE)
                else action(android.R.drawable.ic_media_play, R.string.resume, PLAY),
            )
            .addAction(action(android.R.drawable.ic_media_next, R.string.sentence_after, NEXT))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()
    }

    private fun command(name: String): PendingIntent =
        PendingIntent.getService(this, 0, Intent(this, SpeechService::class.java).setAction(name), PendingIntent.FLAG_IMMUTABLE)

    /** The app was swiped away. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        control?.stop()
        stopSelf()
    }

    override fun onDestroy() {
        unregisterReceiver(unplugged)
        rest()
        leaveFocus()
        session.release()
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = "speech"
        const val ID = 1
        const val AWAKE = 5 * 60_000L
        const val PLAY = "play"
        const val PAUSE = "pause"
        const val NEXT = "next"
        const val PREVIOUS = "previous"
        const val STOP = "stop"
    }
}
