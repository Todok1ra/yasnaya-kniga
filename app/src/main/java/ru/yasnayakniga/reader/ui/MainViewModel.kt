package ru.yasnayakniga.reader.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.yasnayakniga.reader.data.model.BookEntity
import ru.yasnayakniga.reader.data.preferences.EyeComfortStyle
import ru.yasnayakniga.reader.data.preferences.ReaderFontStyle
import ru.yasnayakniga.reader.data.preferences.ReaderSettings
import ru.yasnayakniga.reader.data.preferences.SettingsRepository
import ru.yasnayakniga.reader.data.preferences.UiScaleMode
import ru.yasnayakniga.reader.data.repository.LibraryRepository

class MainViewModel(
    val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val books: StateFlow<List<BookEntity>> = libraryRepository.observeLibrary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<ReaderSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            libraryRepository.ensureSampleBooksInstalled()
        }
    }

    fun importBook(uri: Uri, onImported: (Long) -> Unit = {}) {
        viewModelScope.launch {
            _statusMessage.value = "Добавляем книгу в библиотеку…"
            libraryRepository.importBookFromUri(uri)
                .onSuccess { book ->
                    _statusMessage.value = "Книга «${book.title}» добавлена!"
                    onImported(book.id)
                }
                .onFailure { err ->
                    _statusMessage.value = err.message
                        ?: "Не удалось добавить книгу. Проверьте, что выбран файл FB2, EPUB, TXT или PDF."
                }
        }
    }

    fun deleteBook(book: BookEntity) {
        viewModelScope.launch {
            libraryRepository.deleteBook(book)
            _statusMessage.value = "Книга «${book.title}» удалена."
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setComfortStyle(style: EyeComfortStyle) {
        viewModelScope.launch { settingsRepository.setComfortStyle(style) }
    }

    fun setUiScaleMode(mode: UiScaleMode) {
        viewModelScope.launch { settingsRepository.setUiScaleMode(mode) }
    }

    fun setFontStyle(style: ReaderFontStyle) {
        viewModelScope.launch { settingsRepository.setFontStyle(style) }
    }

    fun setFontSizeSp(size: Float) {
        viewModelScope.launch { settingsRepository.setFontSizeSp(size) }
    }

    fun setLineHeight(multiplier: Float) {
        viewModelScope.launch { settingsRepository.setLineHeightMultiplier(multiplier) }
    }

    fun setWarmEyeFilter(strength: Float) {
        viewModelScope.launch { settingsRepository.setWarmEyeFilterStrength(strength) }
    }

    fun setAlwaysShowPageButtons(alwaysShow: Boolean) {
        viewModelScope.launch { settingsRepository.setAlwaysShowPageButtons(alwaysShow) }
    }

    fun setKeepScreenOn(keepOn: Boolean) {
        viewModelScope.launch { settingsRepository.setKeepScreenOn(keepOn) }
    }

    fun setVolumeKeysPaging(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setVolumeKeysPaging(enabled) }
    }

    fun setTtsSpeed(speed: Float) {
        viewModelScope.launch { settingsRepository.setTtsSpeed(speed) }
    }

    class Factory(
        private val libraryRepository: LibraryRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(libraryRepository, settingsRepository) as T
        }
    }
}
