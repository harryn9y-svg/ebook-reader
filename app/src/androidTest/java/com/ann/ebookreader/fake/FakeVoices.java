package com.ann.ebookreader.fake;

import android.media.AudioFormat;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.Voice;
import android.util.Log;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * A speech engine with a Vietnamese voice that always fails and one that "speaks" silence, and logs
 * what it was given. In Java because it runs without the app, and so without Kotlin's library.
 */
public class FakeVoices extends TextToSpeechService {

    private static final String BROKEN = "vi-a-hong";
    private static final String WORKING = "vi-b-tot";
    private volatile boolean stopped;

    @Override
    protected int onIsLanguageAvailable(String lang, String country, String variant) {
        return "vie".equals(lang) || "vi".equals(lang) ? TextToSpeech.LANG_AVAILABLE : TextToSpeech.LANG_NOT_SUPPORTED;
    }

    @Override
    protected String[] onGetLanguage() {
        return new String[] {"vie", "VNM", ""};
    }

    @Override
    protected int onLoadLanguage(String lang, String country, String variant) {
        return onIsLanguageAvailable(lang, country, variant);
    }

    @Override
    public List<Voice> onGetVoices() {
        Locale vietnamese = new Locale("vie", "VNM");
        Set<String> none = new HashSet<>();
        Set<String> missing = new HashSet<>();
        missing.add(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
        return Arrays.asList(
                new Voice(BROKEN, vietnamese, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_NORMAL, false, none),
                new Voice(WORKING, vietnamese, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, none),
                new Voice("vi-chua-tai", vietnamese, Voice.QUALITY_VERY_HIGH, Voice.LATENCY_NORMAL, false, missing));
    }

    @Override
    public int onIsValidVoiceName(String name) {
        return name.startsWith("vi-") ? TextToSpeech.SUCCESS : TextToSpeech.ERROR;
    }

    @Override
    public int onLoadVoice(String name) {
        return onIsValidVoiceName(name);
    }

    @Override
    public String onGetDefaultVoiceNameFor(String lang, String country, String variant) {
        return WORKING;
    }

    @Override
    protected void onStop() {
        stopped = true;
    }

    @Override
    protected void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        stopped = false;
        Log.i("FakeVoices", request.getVoiceName() + ": " + request.getCharSequenceText());
        if (!WORKING.equals(request.getVoiceName())) {
            callback.error(TextToSpeech.ERROR_SYNTHESIS);
            return;
        }
        int rate = 16000;
        callback.start(rate, AudioFormat.ENCODING_PCM_16BIT, 1);
        byte[] silence = new byte[callback.getMaxBufferSize()];
        int left = request.getCharSequenceText().length() * rate * 2 * 40 / 1000;
        while (left > 0 && !stopped) {
            int n = Math.min(left, silence.length);
            if (callback.audioAvailable(silence, 0, n) != TextToSpeech.SUCCESS) return;
            left -= n;
        }
        callback.done();
    }
}
