package ru.yasnayakniga.reader.data.online

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import ru.yasnayakniga.reader.data.db.OpdsCatalogDao
import ru.yasnayakniga.reader.data.model.BookEntity
import ru.yasnayakniga.reader.data.model.BookFormat
import ru.yasnayakniga.reader.data.model.OpdsCatalogEntity
import ru.yasnayakniga.reader.data.repository.LibraryRepository
import java.net.URL
import java.net.URLDecoder

class OnlineCatalogRepository(
    private val libraryRepository: LibraryRepository,
    private val opdsCatalogDao: OpdsCatalogDao
) {
    // Dedicated scope for blocking HttpURLConnection calls so outer timeouts & user cancel return immediately
    private val networkScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun observeOpdsCatalogs(): Flow<List<OpdsCatalogEntity>> = opdsCatalogDao.observeAll()

    suspend fun addOpdsCatalog(name: String, url: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanName = name.trim()
            val cleanUrl = url.trim().let {
                if (it.startsWith("http://", ignoreCase = true) ||
                    it.startsWith("https://", ignoreCase = true)
                ) it else "https://$it"
            }
            if (cleanName.isBlank()) throw IllegalArgumentException("Введите название библиотеки")
            if (cleanUrl.length < 10) throw IllegalArgumentException("Введите корректный адрес OPDS-каталога")
            opdsCatalogDao.insert(OpdsCatalogEntity(name = cleanName, url = cleanUrl))
            Unit
        }
    }

    suspend fun deleteOpdsCatalog(id: Long) = withContext(Dispatchers.IO) {
        opdsCatalogDao.deleteById(id)
    }

    /**
     * Streams search results incrementally as each library responds.
     * Strictly bounded by a hard timeout so search can NEVER hang infinitely.
     */
    fun searchBooksStream(
        query: String,
        selectedSource: OnlineLibrarySource? = null
    ): Flow<OnlineSearchResponse> = flow {
        val customCatalogs = withContext(Dispatchers.IO) { opdsCatalogDao.getAll() }
        val trimmed = query.trim()

        val builtInSources = when {
            selectedSource == OnlineLibrarySource.OPDS_CUSTOM -> emptyList()
            selectedSource != null -> listOf(selectedSource)
            trimmed.isBlank() -> listOf(
                // Fast starter selection on first tab open (~1s)
                OnlineLibrarySource.LIB_RU_MAIN,
                OnlineLibrarySource.ILIBRARY
            )
            else -> listOf(
                OnlineLibrarySource.LIB_RU_MAIN,
                OnlineLibrarySource.WIKISOURCE,
                OnlineLibrarySource.ILIBRARY,
                OnlineLibrarySource.AZ_LIB_RU,
                OnlineLibrarySource.ARCHIVE_ORG,
                OnlineLibrarySource.GUTENBERG
            )
        }

        val targetOpds = if (selectedSource == null || selectedSource == OnlineLibrarySource.OPDS_CUSTOM) {
            customCatalogs
        } else {
            emptyList()
        }

        val totalTasks = builtInSources.size + targetOpds.size
        if (totalTasks == 0) {
            emit(OnlineSearchResponse(emptyList()))
            return@flow
        }

        val perSourceLimit = if (selectedSource != null) 20 else 8
        val resultChannel = Channel<Triple<String, List<OnlineBookItem>, String?>>(Channel.UNLIMITED)

        for (source in builtInSources) {
            networkScope.launch {
                val res = try {
                    val items = when (source) {
                        OnlineLibrarySource.LIB_RU_MAIN -> LibRuMainClient.search(trimmed, perSourceLimit)
                        OnlineLibrarySource.WIKISOURCE -> WikisourceClient.search(trimmed, perSourceLimit)
                        OnlineLibrarySource.ILIBRARY -> ILibraryClient.search(trimmed, perSourceLimit)
                        OnlineLibrarySource.ARCHIVE_ORG -> ArchiveOrgClient.search(trimmed, perSourceLimit)
                        OnlineLibrarySource.AZ_LIB_RU -> AzLibRuClient.search(trimmed, perSourceLimit)
                        OnlineLibrarySource.GUTENBERG -> GutenbergClient.search(trimmed, perSourceLimit)
                        OnlineLibrarySource.OPDS_CUSTOM -> emptyList()
                    }
                    Triple(source.displayName, items, null as String?)
                } catch (e: Exception) {
                    Triple(source.displayName, emptyList(), e.message ?: "Библиотека не ответила")
                }
                resultChannel.trySend(res)
            }
        }

        for (catalog in targetOpds) {
            networkScope.launch {
                val res = try {
                    val items = OpdsClient.searchCatalog(catalog, trimmed, perSourceLimit)
                    Triple(catalog.name, items, null as String?)
                } catch (e: Exception) {
                    Triple(catalog.name, emptyList(), e.message ?: "OPDS-каталог не ответил")
                }
                resultChannel.trySend(res)
            }
        }

        val accumulatedItems = mutableListOf<OnlineBookItem>()
        val seenIds = mutableSetOf<String>()
        val errors = mutableMapOf<String, String>()

        try {
            // Hard outer deadline: search ALWAYS completes within 8.5 seconds even if a server stalls on DNS/socket
            withTimeoutOrNull(8_500L) {
                repeat(totalTasks) {
                    val (sourceName, items, err) = resultChannel.receive()
                    if (err != null) errors[sourceName] = err
                    for (item in items) {
                        if (seenIds.add(item.id)) {
                            accumulatedItems.add(item)
                        }
                    }
                    emit(
                        OnlineSearchResponse(
                            items = accumulatedItems.toList(),
                            sourceErrors = errors.toMap()
                        )
                    )
                }
            }
        } finally {
            resultChannel.close()
        }
    }

    suspend fun browseGenre(genre: FreeBookGenre): OnlineSearchResponse {
        val ch = Channel<OnlineSearchResponse>(1)
        networkScope.launch {
            val res = try {
                OnlineSearchResponse(items = LibRuMainClient.browseGenre(genre, limit = 20))
            } catch (e: Exception) {
                OnlineSearchResponse(
                    items = emptyList(),
                    sourceErrors = mapOf("Lib.ru" to (e.message ?: "Не удалось загрузить жанр"))
                )
            }
            ch.trySend(res)
        }
        return try {
            withTimeoutOrNull(8_500L) { ch.receive() }
                ?: OnlineSearchResponse(
                    items = emptyList(),
                    sourceErrors = mapOf("Lib.ru" to "Превышено время ожидания ответа сервера")
                )
        } finally {
            ch.close()
        }
    }

    suspend fun downloadAndAddToLibrary(item: OnlineBookItem): Result<BookEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val (bytes, format) = when (item.source) {
                OnlineLibrarySource.LIB_RU_MAIN -> LibRuMainClient.downloadAsFb2(item) to BookFormat.FB2
                OnlineLibrarySource.WIKISOURCE -> WikisourceClient.downloadAsFb2(item) to BookFormat.FB2
                OnlineLibrarySource.ILIBRARY -> ILibraryClient.downloadAsFb2(item) to BookFormat.FB2
                OnlineLibrarySource.ARCHIVE_ORG -> ArchiveOrgClient.downloadBook(item)
                OnlineLibrarySource.AZ_LIB_RU -> AzLibRuClient.downloadAsFb2(item) to BookFormat.FB2
                OnlineLibrarySource.GUTENBERG -> GutenbergClient.downloadBytes(item)
                OnlineLibrarySource.OPDS_CUSTOM -> {
                    val raw = HttpHelper.getBytes(item.downloadUrl)
                    val detected = OpdsClient.detectFormatFromLinkOrBytes(item.downloadUrl, raw)
                    raw to detected
                }
            }

            val coverBytes = item.coverUrl?.let { url ->
                runCatching { HttpHelper.getBytes(url, connectTimeoutMs = 5_000, readTimeoutMs = 6_000) }.getOrNull()
            }

            libraryRepository.importDownloadedBook(
                bytes = bytes,
                format = format,
                fallbackTitle = item.title,
                fallbackAuthor = item.author,
                coverBytesOverride = coverBytes
            ).getOrThrow()
        }
    }

    suspend fun downloadFromDirectUrl(rawUrl: String): Result<BookEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val url = rawUrl.trim().let {
                if (it.startsWith("http://", ignoreCase = true) ||
                    it.startsWith("https://", ignoreCase = true)
                ) it else "https://$it"
            }
            if (url.length < 10) {
                throw IllegalArgumentException("Введите полную ссылку на файл книги (FB2, EPUB, TXT или PDF).")
            }

            if (url.contains("ilibrary.ru/text/", ignoreCase = true)) {
                val item = OnlineBookItem(
                    id = "direct_ilib_${url.hashCode()}",
                    title = "Книга с iLibrary",
                    author = "Классика",
                    source = OnlineLibrarySource.ILIBRARY,
                    formatLabel = "FB2",
                    downloadUrl = url
                )
                return@runCatching downloadAndAddToLibrary(item).getOrThrow()
            }
            if (url.contains("az.lib.ru/", ignoreCase = true) && url.endsWith(".shtml", ignoreCase = true)) {
                val item = OnlineBookItem(
                    id = "direct_az_${url.hashCode()}",
                    title = "Книга с Az.Lib.ru",
                    author = "Библиотека Мошкова",
                    source = OnlineLibrarySource.AZ_LIB_RU,
                    formatLabel = "FB2",
                    downloadUrl = url
                )
                return@runCatching downloadAndAddToLibrary(item).getOrThrow()
            }
            if (url.contains("lib.ru/", ignoreCase = true) && url.endsWith(".txt", ignoreCase = true)) {
                val item = OnlineBookItem(
                    id = "direct_libru_${url.hashCode()}",
                    title = "Книга с Lib.ru",
                    author = "Библиотека Мошкова",
                    source = OnlineLibrarySource.LIB_RU_MAIN,
                    formatLabel = "FB2",
                    downloadUrl = url
                )
                return@runCatching downloadAndAddToLibrary(item).getOrThrow()
            }

            val bytes = HttpHelper.getBytes(url)
            if (bytes.isEmpty()) throw IllegalStateException("Файл по ссылке пустой.")

            val format = OpdsClient.detectFormatFromLinkOrBytes(url, bytes)
            val pathName = runCatching {
                URLDecoder.decode(URL(url).path.substringAfterLast('/'), "UTF-8")
            }.getOrDefault("Загруженная книга")
                .removeSuffix(".zip")
                .substringBeforeLast('.')
                .ifBlank { "Загруженная книга" }

            libraryRepository.importDownloadedBook(
                bytes = bytes,
                format = format,
                fallbackTitle = pathName,
                fallbackAuthor = "Загружено по ссылке"
            ).getOrThrow()
        }
    }
}
