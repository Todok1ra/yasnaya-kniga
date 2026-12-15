package ru.yasnayakniga.reader.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class TtsUiState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val isPaused: Boolean = false,
    val activeParagraphIndex: Int = -1,
    val errorMessage: String? = null
)

class ReadAloudController(
    context: Context,
    private val onChapterFinished: () -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var paragraphs: List<String> = emptyList()
    private var currentIndex: Int = 0
    private var speechRate: Float = 0.9f

    private val _state = MutableStateFlow(TtsUiState())
    val state: StateFlow<TtsUiState> = _state.asStateFlow()

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val ru = Locale("ru", "RU")
            val result = tts?.setLanguage(ru)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts?.setLanguage(Locale.getDefault())
            }
            tts?.setSpeechRate(speechRate)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    val idx = utteranceId?.removePrefix("p_")?.toIntOrNull() ?: return
                    if (!_state.value.isSpeaking || _state.value.isPaused) return
                    val next = idx + 1
                    if (next < paragraphs.size) {
                        currentIndex = next
                        speakCurrentParagraph()
                    } else {
                        _state.value = _state.value.copy(
                            isSpeaking = false,
                            isPaused = false,
                            activeParagraphIndex = -1
                        )
                        onChapterFinished()
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _state.value = _state.value.copy(
                        isSpeaking = false,
                        isPaused = false,
                        errorMessage = "Не удалось озвучить этот фрагмент текста."
                    )
                }
            })
            _state.value = _state.value.copy(isReady = true, errorMessage = null)
        } else {
            _state.value = _state.value.copy(
                isReady = false,
                errorMessage = "Синтез речи недоступен на этом устройстве."
            )
        }
    }

    fun setSpeed(speed: Float) {
        speechRate = speed.coerceIn(0.6f, 1.4f)
        tts?.setSpeechRate(speechRate)
        if (_state.value.isSpeaking && !_state.value.isPaused) {
            speakCurrentParagraph()
        }
    }

    fun startSpeaking(chapterParagraphs: List<String>, startParagraphIndex: Int = 0) {
        if (!_state.value.isReady) {
            _state.value = _state.value.copy(
                errorMessage = "Голосовой движок ещё загружается или не установлен."
            )
            return
        }
        if (chapterParagraphs.isEmpty()) return

        paragraphs = chapterParagraphs
        currentIndex = startParagraphIndex.coerceIn(0, chapterParagraphs.lastIndex)
        _state.value = _state.value.copy(
            isSpeaking = true,
            isPaused = false,
            errorMessage = null
        )
        speakCurrentParagraph()
    }

    fun togglePause() {
        val current = _state.value
        if (!current.isSpeaking && !current.isPaused) return
        if (current.isPaused) {
            _state.value = current.copy(isSpeaking = true, isPaused = false)
            speakCurrentParagraph()
        } else {
            tts?.stop()
            _state.value = current.copy(isSpeaking = false, isPaused = true)
        }
    }

    fun stop() {
        tts?.stop()
        _state.value = _state.value.copy(
            isSpeaking = false,
            isPaused = false,
            activeParagraphIndex = -1
        )
    }

    private fun speakCurrentParagraph() {
        if (currentIndex !in paragraphs.indices) return
        val text = paragraphs[currentIndex].trim()
        if (text.isBlank()) {
            currentIndex++
            if (currentIndex < paragraphs.size) {
                speakCurrentParagraph()
            } else {
                stop()
                onChapterFinished()
            }
            return
        }
        _state.value = _state.value.copy(
            isSpeaking = true,
            isPaused = false,
            activeParagraphIndex = currentIndex
        )
        tts?.setSpeechRate(speechRate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "p_$currentIndex")
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
