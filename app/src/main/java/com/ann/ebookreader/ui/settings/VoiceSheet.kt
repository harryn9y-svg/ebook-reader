package com.ann.ebookreader.ui.settings

import android.content.Context
import android.speech.tts.Voice
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import com.ann.ebookreader.R
import com.ann.ebookreader.reader.Speaker
import com.ann.ebookreader.reader.TextReader
import com.ann.ebookreader.ui.common.ROW_HEIGHT
import com.ann.ebookreader.ui.common.SIDE
import com.ann.ebookreader.ui.common.Sheet
import java.util.Locale

/** The Vietnamese voices of the phone. Tapping one lets it be heard and keeps it for every Vietnamese book. */
@Composable
fun VoiceSheet(rate: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val sample = stringResource(R.string.voice_sample)
    val voices = remember { VoiceChooser(context.applicationContext, sample, rate) }
    DisposableEffect(voices) { onDispose { voices.close() } }
    Sheet(onDismiss) {
        Text(
            text = stringResource(R.string.speech_voice),
            modifier = Modifier.padding(horizontal = SIDE, vertical = 10.dp),
            style = MaterialTheme.typography.titleSmall,
        )
        Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
            val problem = voices.problem
            if (problem != null || voices.list.isEmpty()) {
                Text(
                    text = if (problem == null) stringResource(R.string.voices_loading) else stringResource(R.string.voice_missing_text) + "\n\n" + problem,
                    modifier = Modifier.padding(horizontal = SIDE, vertical = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            voices.list.forEachIndexed { i, voice ->
                val selected = voice == voices.chosen
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(ROW_HEIGHT)
                        .selectable(selected, role = Role.RadioButton) { voices.choose(voice) }
                        .padding(horizontal = SIDE),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.voice_number, i + 1), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    if (selected) Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

private class VoiceChooser(context: Context, private val sample: String, rate: Int) : Speaker.Listener {

    private val prefs = context.getSharedPreferences("reader", Context.MODE_PRIVATE)
    private val language = Locale("vi", "VN")
    private val key = TextReader.voiceKey(language)

    var list by mutableStateOf(emptyList<Voice>())
        private set
    var chosen by mutableStateOf<Voice?>(null)
        private set
    var problem by mutableStateOf<String?>(null)
        private set

    private val speaker = Speaker(context, language, this).apply { start(prefs.getString(key, null), rate / 100f) }

    fun choose(voice: Voice) {
        prefs.edit { putString(key, voice.name) }
        speaker.setVoice(voice)
        speaker.speak(listOf(sample), 0)
    }

    fun close() = speaker.close()

    override fun onVoices(voices: List<Voice>, chosen: Voice) {
        // A voice that failed drops out of what the speaker still offers, but it can be tried again here.
        list = (list + voices).distinctBy { it.name }
        this.chosen = chosen
    }

    override fun onReady() = Unit
    override fun onSentence(index: Int) = Unit
    override fun onFinished() = Unit

    override fun onUnavailable(report: String) {
        problem = report
    }
}
