package com.example.media

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Lifecycle-aware wrapper around Android TextToSpeech that reads SMS and WhatsApp/app
 * messages aloud in Arabic or French based on message script and selected app language.
 */
class MessageSpeechController(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pendingSpeak: Triple<String, String, String>? = null

    private val _speakingId = MutableStateFlow<String?>(null)
    val speakingId: StateFlow<String?> = _speakingId.asStateFlow()

    private val _isAvailable = MutableStateFlow(true)
    val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    init {
        tts = TextToSpeech(appContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            _isAvailable.value = ready
            if (ready) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _speakingId.value = utteranceId
                    }

                    override fun onDone(utteranceId: String?) {
                        if (_speakingId.value == utteranceId) {
                            _speakingId.value = null
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (_speakingId.value == utteranceId) {
                            _speakingId.value = null
                        }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        if (_speakingId.value == utteranceId) {
                            _speakingId.value = null
                        }
                    }
                })
                pendingSpeak?.let { (id, text, lang) ->
                    pendingSpeak = null
                    speakInternal(id, text, lang)
                }
            }
        }
    }

    fun toggleSpeak(id: String, text: String, preferredLangCode: String) {
        if (_speakingId.value == id) {
            stop()
            return
        }
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        if (!ready) {
            pendingSpeak = Triple(id, cleaned, preferredLangCode)
            _speakingId.value = id
            return
        }
        speakInternal(id, cleaned, preferredLangCode)
    }

    private fun speakInternal(id: String, text: String, preferredLangCode: String) {
        val engine = tts ?: return
        val hasArabic = text.any { ch -> ch in '\u0600'..'\u06FF' }
        val targetLocale = if (hasArabic) {
            Locale.forLanguageTag("ar")
        } else if (preferredLangCode == "fr") {
            Locale.FRENCH
        } else {
            Locale.forLanguageTag("ar")
        }
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fall back to default device locale so speech still works if voice pack is missing
            engine.setLanguage(Locale.getDefault())
        }
        _speakingId.value = id
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stop() {
        pendingSpeak = null
        _speakingId.value = null
        try {
            tts?.stop()
        } catch (_: Exception) {
            // Engine already released
        }
    }

    fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
            // Safe cleanup
        } finally {
            tts = null
            ready = false
        }
    }
}

@Composable
fun rememberMessageSpeechController(): MessageSpeechController {
    val context = LocalContext.current
    val controller = remember(context) { MessageSpeechController(context) }
    DisposableEffect(controller) {
        onDispose { controller.release() }
    }
    return controller
}
