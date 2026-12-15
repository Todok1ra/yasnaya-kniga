package ru.yasnayakniga.reader.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yasnayakniga.reader.data.model.BookEntity
import ru.yasnayakniga.reader.data.model.OpdsCatalogEntity
import ru.yasnayakniga.reader.data.online.FreeBookGenre
import ru.yasnayakniga.reader.data.online.OnlineBookItem
import ru.yasnayakniga.reader.data.online.OnlineCatalogRepository
import ru.yasnayakniga.reader.data.online.OnlineLibrarySource
import ru.yasnayakniga.reader.data.preferences.EyeComfortStyle
import ru.yasnayakniga.reader.data.preferences.ReaderFontStyle
import ru.yasnayakniga.reader.data.preferences.ReaderSettings
import ru.yasnayakniga.reader.data.preferences.SettingsRepository
import ru.yasnayakniga.reader.data.preferences.UiScaleMode
import ru.yasnayakniga.reader.data.repository.LibraryRepository

data class OnlineSearchUiState(
    val query: String = "",
    val selectedSource: OnlineLibrarySource? = null,
    val selectedGenre: FreeBookGenre? = null,
    val isSearching: Boolean = false,
    val hasSearchedOnce: Boolean = false,
    val results: List<OnlineBookItem> = emptyList(),
    val sourceErrors: Map<String, String> = emptyMap(),
    val downloadingItemId: String? = null,
    val isDownloadingUrl: Boolean = false,
    val downloadedBookIds: Map<String, Long> = emptyMap(),
    val message: String? = null,
    val lastDownloadedBookId: Long? = null
)

class MainViewModel(
    val libraryRepository: LibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val onlineCatalogRepository: OnlineCatalogRepository
) : ViewModel() {

    val books: StateFlow<List<BookEntity>> = libraryRepository.observeLibrary()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<ReaderSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReaderSettings())

    val opdsCatalogs: StateFlow<List<OpdsCatalogEntity>> = onlineCatalogRepository.observeOpdsCatalogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _onlineState = MutableStateFlow(OnlineSearchUiState())
    val onlineState: StateFlow<OnlineSearchUiState> = _onlineState.asStateFlow()

    private var searchJob: Job? = null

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

    // --- Online Library Search & Download ---

    fun updateOnlineQuery(newQuery: String) {
        _onlineState.update { it.copy(query = newQuery) }
    }

    fun selectOnlineSource(source: OnlineLibrarySource?) {
        _onlineState.update { it.copy(selectedSource = source, selectedGenre = null) }
        searchOnline()
    }

    fun quickSearchAuthor(author: String) {
        _onlineState.update { it.copy(query = author, selectedGenre = null) }
        searchOnline()
    }

    fun selectFreeGenre(genre: FreeBookGenre) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _onlineState.update {
                it.copy(
                    selectedGenre = genre,
                    query = "",
                    isSearching = true,
                    results = emptyList(),
                    sourceErrors = emptyMap(),
                    message = null,
                    lastDownloadedBookId = null
                )
            }
            try {
                val response = onlineCatalogRepository.browseGenre(genre)
                _onlineState.update {
                    it.copy(
                        results = response.items,
                        sourceErrors = response.sourceErrors
                    )
                }
            } finally {
                _onlineState.update {
                    it.copy(isSearching = false, hasSearchedOnce = true)
                }
            }
        }
    }

    fun searchOnline() {
        searchJob?.cancel()
        val snapshot = _onlineState.value
        searchJob = viewModelScope.launch {
            _onlineState.update {
                it.copy(
                    selectedGenre = null,
                    isSearching = true,
                    results = emptyList(),
                    sourceErrors = emptyMap(),
                    message = null,
                    lastDownloadedBookId = null
                )
            }
            try {
                onlineCatalogRepository.searchBooksStream(
                    query = snapshot.query,
                    selectedSource = snapshot.selectedSource
                ).collect { partial ->
                    _onlineState.update {
                        it.copy(
                            hasSearchedOnce = true,
                            results = partial.items,
                            sourceErrors = partial.sourceErrors
                        )
                    }
                }
            } finally {
                _onlineState.update {
                    it.copy(isSearching = false, hasSearchedOnce = true)
                }
            }
        }
    }

    fun cancelOnlineSearch() {
        searchJob?.cancel()
        _onlineState.update { it.copy(isSearching = false, hasSearchedOnce = true) }
    }

    fun downloadOnlineBook(item: OnlineBookItem) {
        if (_onlineState.value.downloadingItemId != null) return
        viewModelScope.launch {
            _onlineState.update {
                it.copy(
                    downloadingItemId = item.id,
                    message = null,
                    lastDownloadedBookId = null
                )
            }
            onlineCatalogRepository.downloadAndAddToLibrary(item)
                .onSuccess { savedBook ->
                    _onlineState.update { state ->
                        state.copy(
                            downloadingItemId = null,
                            downloadedBookIds = state.downloadedBookIds + (item.id to savedBook.id),
                            message = "Книга «${savedBook.title}» сохранена в вашу библиотеку! Теперь её можно читать без интернета.",
                            lastDownloadedBookId = savedBook.id
                        )
                    }
                }
                .onFailure { err ->
                    _onlineState.update { state ->
                        state.copy(
                            downloadingItemId = null,
                            message = "Не удалось скачать книгу: ${err.message ?: "проверьте подключение к интернету."}",
                            lastDownloadedBookId = null
                        )
                    }
                }
        }
    }

    fun clearOnlineMessage() {
        _onlineState.update { it.copy(message = null, lastDownloadedBookId = null) }
    }

    fun addOpdsCatalog(name: String, url: String) {
        viewModelScope.launch {
            onlineCatalogRepository.addOpdsCatalog(name, url)
                .onSuccess {
                    _onlineState.update {
                        it.copy(message = "Библиотека «${name.trim()}» добавлена! Теперь поиск идёт и по ней.")
                    }
                    searchOnline()
                }
                .onFailure { err ->
                    _onlineState.update {
                        it.copy(message = err.message ?: "Не удалось добавить OPDS-библиотеку.")
                    }
                }
        }
    }

    fun deleteOpdsCatalog(id: Long) {
        viewModelScope.launch {
            onlineCatalogRepository.deleteOpdsCatalog(id)
        }
    }

    fun downloadBookByDirectUrl(url: String) {
        viewModelScope.launch {
            _onlineState.update {
                it.copy(
                    isDownloadingUrl = true,
                    message = "Скачиваем книгу по ссылке…",
                    lastDownloadedBookId = null
                )
            }
            onlineCatalogRepository.downloadFromDirectUrl(url)
                .onSuccess { saved ->
                    _onlineState.update {
                        it.copy(
                            isDownloadingUrl = false,
                            message = "Книга «${saved.title}» загружена по ссылке и добавлена в библиотеку!",
                            lastDownloadedBookId = saved.id
                        )
                    }
                }
                .onFailure { err ->
                    _onlineState.update {
                        it.copy(
                            isDownloadingUrl = false,
                            message = "Не удалось скачать по ссылке: ${err.message ?: "проверьте адрес файла."}",
                            lastDownloadedBookId = null
                        )
                    }
                }
        }
    }

    fun importBooksFromFolder(treeUri: Uri) {
        viewModelScope.launch {
            _statusMessage.value = "Ищем книги в выбранной папке…"
            _onlineState.update { it.copy(message = "Ищем книги в выбранной папке…") }
            libraryRepository.importBooksFromFolder(treeUri)
                .onSuccess { count ->
                    val msg = if (count > 0) {
                        "Найдено и добавлено книг из папки: $count!"
                    } else {
                        "В выбранной папке не найдено файлов FB2, EPUB, TXT или PDF."
                    }
                    _statusMessage.value = msg
                    _onlineState.update { it.copy(message = msg) }
                }
                .onFailure { err ->
                    val msg = "Не удалось прочитать папку: ${err.message ?: "попробуйте выбрать другую."}"
                    _statusMessage.value = msg
                    _onlineState.update { it.copy(message = msg) }
                }
        }
    }

    // --- Comfort & Reader Settings ---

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
        private val settingsRepository: SettingsRepository,
        private val onlineCatalogRepository: OnlineCatalogRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(libraryRepository, settingsRepository, onlineCatalogRepository) as T
        }
    }
}
