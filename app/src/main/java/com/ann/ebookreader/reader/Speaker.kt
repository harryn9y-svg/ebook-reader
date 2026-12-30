package com.ann.ebookreader.reader

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import java.util.Locale

/**
 * Reads sentences aloud with the voices installed on the phone. Only offline voices are ever used.
 *
 * Phones list voices that then stay silent: not downloaded, or belonging to an engine that needs the
 * network. So a voice that fails is replaced by the next one, then by the next engine, and only when
 * all of them have failed does the listener hear about it, with a [report][Listener.onUnavailable].
 *
 * Everything here runs on the main thread, and so do the calls to the listener.
 */
class Speaker(context: Context, private val language: Locale, private val listener: Listener) {

    interface Listener {
        /** A voice was found and [speak] may be called. */
        fun onReady()
        fun onVoices(voices: List<Voice>, chosen: Voice)
        fun onSentence(index: Int)
        /** The voice has come to the letters from [start] until [end] of a sentence. Not every voice tells. */
        fun onWord(index: Int, start: Int, end: Int) = Unit
        fun onFinished()
        /** Asked after each sentence but the last: true to fall silent there. [onEnough] follows. */
        fun isEnough(index: Int): Boolean = false
        fun onEnough() = Unit
        /** Nothing on this phone can read [language] offline. [report] says what was tried. */
        fun onUnavailable(report: String)
    }

    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val engines = ArrayDeque(installedEngines())
    private val report = ArrayList<String>()

    private var preferred: String? = null
    private var engine = ""
    private var tts: TextToSpeech? = null
    private var untried: List<Voice> = emptyList()
    private var voice: Voice? = null
    private var rate = 1f

    private var sentences: List<String>? = null
    private var position = 0
    private var generation = 0
    /** Sentences before this one have been handed to the engine. */
    private var queued = 0
    private var startedAt = 0L
    /** The current voice has been heard, so single sentences it cannot read are skipped. */
    private var proven = false
    private var failures = 0
    private var paused = false

    /** Google's engine comes first: it has Vietnamese, the phone makers' own engines often do not. */
    private fun installedEngines(): List<String> {
        val installed = app.packageManager
            .queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), 0)
            .mapNotNull { it.serviceInfo?.packageName }
        val default = Settings.Secure.getString(app.contentResolver, Settings.Secure.TTS_DEFAULT_SYNTH)
        return (listOf(GOOGLE, default) + installed).filterNotNull().distinct().filter { it in installed }
    }

    fun start(preferredVoice: String?, rate: Float) {
        preferred = preferredVoice
        this.rate = rate
        if (engines.isEmpty()) report += "máy không có bộ đọc nào"
        nextEngine()
    }

    private fun nextEngine() {
        disconnect()
        val name = engines.removeFirstOrNull()
        if (name == null) {
            sentences = null
            listener.onUnavailable(report.joinToString("\n"))
            return
        }
        engine = name
        voice = null
        var created: TextToSpeech? = null
        // Posted, because a failed connection calls back before the constructor has returned.
        created = TextToSpeech(app, { status -> handler.post { if (created != null && tts === created) onConnected(status) } }, name)
        tts = created
        handler.postDelayed(connectTimeout, CONNECT_TIMEOUT)
    }

    private val connectTimeout = Runnable {
        report += "$engine: không trả lời"
        nextEngine()
    }

    private fun onConnected(status: Int) {
        handler.removeCallbacks(connectTimeout)
        val connected = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            report += "$engine: không khởi động được"
            nextEngine()
            return
        }
        connected.setOnUtteranceProgressListener(progress)
        connected.setSpeechRate(rate)
        // Some engines throw or return null here.
        val all = runCatching { connected.voices }.getOrNull().orEmpty().filterNotNull().filter { sameLanguage(it.locale) }
        val offline = all
            .filterNot { it.isNetworkConnectionRequired || TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED in it.features.orEmpty() }
            .sortedWith(compareByDescending<Voice> { it.name == preferred }.thenByDescending { it.quality }.thenBy { it.name })
        if (offline.isEmpty()) {
            report += "$engine: ${all.size} giọng ${language.language}, chưa tải giọng offline nào"
            nextEngine()
            return
        }
        untried = offline
        val resume = sentences != null
        nextVoice()
        if (!resume && voice != null) listener.onReady()
    }

    private fun sameLanguage(locale: Locale): Boolean =
        runCatching { locale.isO3Language == language.isO3Language }.getOrDefault(locale.language == language.language)

    private fun nextVoice() {
        val connected = tts ?: return
        while (untried.isNotEmpty()) {
            val next = untried.first()
            untried = untried.drop(1)
            if (connected.setVoice(next) == TextToSpeech.SUCCESS) {
                use(next)
                return
            }
            report += "$engine: ${next.name} không dùng được"
        }
        voice = null
        nextEngine()
    }

    private fun use(next: Voice) {
        voice = next
        proven = false
        failures = 0
        listener.onVoices((listOf(next) + untried).sortedBy { it.name }, next)
        if (sentences != null && !paused) enqueue()
    }

    fun setVoice(chosen: Voice) {
        val connected = tts ?: return
        val others = (untried + listOfNotNull(voice)).filter { it != chosen }.distinct()
        if (connected.setVoice(chosen) != TextToSpeech.SUCCESS) return
        untried = others
        use(chosen)
    }

    fun setRate(rate: Float) {
        this.rate = rate
        tts?.setSpeechRate(rate)
        if (sentences != null && !paused) enqueue()
    }

    fun speak(sentences: List<String>, from: Int) {
        this.sentences = sentences
        position = from
        if (!paused) enqueue()
    }

    /** Falls silent and keeps the place. */
    fun pause() {
        paused = true
        generation++
        handler.removeCallbacks(silence)
        tts?.stop()
    }

    /** Goes on from the start of the sentence. */
    fun resume() {
        paused = false
        if (sentences != null) enqueue()
    }

    /** Moves by [by] sentences. Past the last one the listener hears that this part is finished. */
    fun skip(by: Int) {
        val list = sentences ?: return
        position = (position + by).coerceIn(0, list.size)
        when {
            !paused -> enqueue()
            position < list.size -> listener.onSentence(position)
            else -> finish()
        }
    }

    private fun finish() {
        handler.removeCallbacks(silence)
        sentences = null
        listener.onFinished()
    }

    /** Starts over from [position]. */
    private fun enqueue() {
        val connected = tts ?: return
        val list = sentences ?: return
        // Still connecting: it starts by itself once there is a voice.
        if (voice == null) return
        generation++
        handler.removeCallbacks(silence)
        connected.stop()
        if (position >= list.size) {
            finish()
            return
        }
        queued = position
        if (fill()) expectWithin(SILENCE_TIMEOUT)
    }

    /**
     * Keeps a few sentences waiting in the engine, so there is no gap between them. Not all of a chapter:
     * each one is a call to another process, and every skip starts over.
     */
    private fun fill(): Boolean {
        val connected = tts ?: return false
        val list = sentences ?: return false
        val max = TextToSpeech.getMaxSpeechInputLength() - 1
        while (queued < minOf(list.size, position + AHEAD)) {
            if (connected.speak(list[queued].take(max), TextToSpeech.QUEUE_ADD, null, "$generation:$queued") != TextToSpeech.SUCCESS) {
                voiceFailed("từ chối đọc")
                return false
            }
            queued++
        }
        return true
    }

    private val silence = Runnable { voiceFailed("im lặng") }

    /** The engine has to be heard of again in time: Android may have killed it, and then nobody says so. */
    private fun expectWithin(millis: Long) {
        handler.removeCallbacks(silence)
        handler.postDelayed(silence, millis)
    }

    private fun voiceFailed(reason: String) {
        report += "$engine: ${voice?.name} $reason"
        generation++
        handler.removeCallbacks(silence)
        // It could be heard before, so the engine is what broke: start it again and go on with the same voice.
        if (proven) {
            proven = false
            preferred = voice?.name
            engines.addFirst(engine)
            nextEngine()
        } else {
            nextVoice()
        }
    }

    fun stop() {
        sentences = null
        paused = false
        generation++
        handler.removeCallbacks(silence)
        tts?.stop()
    }

    private fun disconnect() {
        generation++
        handler.removeCallbacks(connectTimeout)
        handler.removeCallbacks(silence)
        tts?.shutdown()
        tts = null
    }

    fun close() {
        sentences = null
        disconnect()
    }

    private fun onStart(index: Int, at: Long) {
        startedAt = at
        position = index
        expectWithin(SILENCE_TIMEOUT + (sentences?.getOrNull(index)?.length ?: 0) * SLOWEST_LETTER)
        if (fill()) listener.onSentence(index)
    }

    private fun onDone(index: Int, at: Long) {
        val length = sentences?.getOrNull(index)?.length ?: return
        val took = at - startedAt
        // Far faster than anyone can speak: the engine claims success but made no sound.
        if (length >= 15 && took < length * 6) {
            onError(index, "xong ngay mà không phát tiếng")
            return
        }
        proven = true
        failures = 0
        finished(index)
    }

    private fun onError(index: Int, reason: String) {
        failures++
        if (proven && failures < 3) finished(index) else voiceFailed(reason)
    }

    private fun finished(index: Int) {
        expectWithin(SILENCE_TIMEOUT)
        when {
            index == sentences?.lastIndex -> finish()
            listener.isEnough(index) -> {
                position = index + 1
                pause()
                listener.onEnough()
            }
        }
    }

    /** Called on the engine's threads; events of a queue that has been replaced are dropped. */
    private val progress = object : UtteranceProgressListener() {
        // The time is taken here: the main thread may be busy and hear of both at once.
        override fun onStart(id: String) = SystemClock.elapsedRealtime().let { at -> current(id) { this@Speaker.onStart(it, at) } }

        override fun onDone(id: String) = SystemClock.elapsedRealtime().let { at -> current(id) { this@Speaker.onDone(it, at) } }

        // Android calls this when the sound of the word is played, not when it is made.
        override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) = current(id) { listener.onWord(it, start, end) }

        @Deprecated("Deprecated in Java")
        override fun onError(id: String) = current(id) { this@Speaker.onError(it, "báo lỗi") }

        override fun onError(id: String, errorCode: Int) = current(id) { this@Speaker.onError(it, "báo lỗi $errorCode") }

        private fun current(id: String, block: (Int) -> Unit) {
            val (queue, index) = id.split(':').map(String::toInt)
            handler.post { if (queue == generation) block(index) }
        }
    }

    private companion object {
        const val GOOGLE = "com.google.android.tts"
        const val CONNECT_TIMEOUT = 8_000L
        const val SILENCE_TIMEOUT = 10_000L
        const val AHEAD = 12

        /** Numbers take the longest, at the lowest speed. */
        const val SLOWEST_LETTER = 800L
    }
}
