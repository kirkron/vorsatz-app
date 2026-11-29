package de.kronhardt.vorsatz.debug

import android.media.AudioFormat
import android.speech.tts.SynthesisCallback
import android.speech.tts.SynthesisRequest
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeechService
import android.util.Log

/**
 * Debug builds only (D-90): a text-to-speech engine that logs every sentence instead of speaking it. Set as the
 * system's default engine on the emulator, it captures exactly what TalkBack says (tools/e2e/talkback_flow.py reads
 * the `VorsatzSpeech` log), independent of TalkBack's own log settings.
 */
class SpeechLogEngine : TextToSpeechService() {
    override fun onIsLanguageAvailable(lang: String?, country: String?, variant: String?) = TextToSpeech.LANG_COUNTRY_AVAILABLE
    override fun onGetLanguage(): Array<String> = arrayOf("eng", "USA", "")
    override fun onLoadLanguage(lang: String?, country: String?, variant: String?) = TextToSpeech.LANG_COUNTRY_AVAILABLE
    override fun onStop() {}

    override fun onSynthesizeText(request: SynthesisRequest, callback: SynthesisCallback) {
        Log.i("VorsatzSpeech", request.charSequenceText?.toString() ?: request.text.orEmpty())
        // a few ms of silence, so the caller sees a normal, finished utterance
        callback.start(16000, AudioFormat.ENCODING_PCM_16BIT, 1)
        val silence = ByteArray(320)
        callback.audioAvailable(silence, 0, silence.size)
        callback.done()
    }
}
