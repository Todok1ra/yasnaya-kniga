package ru.yasnayakniga.reader.data.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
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

    suspend fun searchBooks(
        query: String,
        selectedSource: OnlineLibrarySource? = null
    ): OnlineSearchResponse = withContext(Dispatchers.IO) {
        val customCatalogs = opdsCatalogDao.getAll()

        val builtInSources = when (selectedSource) {
            null -> listOf(
                OnlineLibrarySource.LIB_RU_MAIN,
                OnlineLibrarySource.ILIBRARY,
                OnlineLibrarySource.WIKISOURCE,
                OnlineLibrarySource.ARCHIVE_ORG,
                OnlineLibrarySource.AZ_LIB_RU,
                OnlineLibrarySource.GUTENBERG
            )
            OnlineLibrarySource.OPDS_CUSTOM -> emptyList()
            else -> listOf(selectedSource)
        }

        val targetOpds = if (selectedSource == null || selectedSource == OnlineLibrarySource.OPDS_CUSTOM) {
            customCatalogs
        } else {
            emptyList()
        }

        val perSourceLimit = if (selectedSource != null) 20 else 10

        val jobsResults = supervisorScope {
            val builtInJobs = builtInSources.map { source ->
                async {
                    try {
                        val items = when (source) {
                            OnlineLibrarySource.LIB_RU_MAIN -> LibRuMainClient.search(query, perSourceLimit)
                            OnlineLibrarySource.WIKISOURCE -> WikisourceClient.search(query, perSourceLimit)
                            OnlineLibrarySource.ILIBRARY -> ILibraryClient.search(query, perSourceLimit)
                            OnlineLibrarySource.ARCHIVE_ORG -> ArchiveOrgClient.search(query, perSourceLimit)
                            OnlineLibrarySource.AZ_LIB_RU -> AzLibRuClient.search(query, perSourceLimit)
                            OnlineLibrarySource.GUTENBERG -> GutenbergClient.search(query, perSourceLimit)
                            OnlineLibrarySource.OPDS_CUSTOM -> emptyList()
                        }
                        Triple(source.displayName, items, null as String?)
                    } catch (e: Exception) {
                        Triple(source.displayName, emptyList(), e.message ?: "Библиотека временно не отвечает")
                    }
                }
            }

            val opdsJobs = targetOpds.map { catalog ->
                async {
                    try {
                        val items = OpdsClient.searchCatalog(catalog, query, perSourceLimit)
                        Triple(catalog.name, items, null as String?)
                    } catch (e: Exception) {
                        Triple(catalog.name, emptyList(), e.message ?: "OPDS-каталог не отвечает")
                    }
                }
            }

            (opdsJobs + builtInJobs).awaitAll()
        }

        val errors = mutableMapOf<String, String>()
        val buckets = mutableListOf<List<OnlineBookItem>>()

        for ((name, items, err) in jobsResults) {
            if (err != null) errors[name] = err
            if (items.isNotEmpty()) buckets.add(items)
        }

        val merged = mutableListOf<OnlineBookItem>()
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (bucket in buckets) {
                if (i < bucket.size) merged.add(bucket[i])
            }
        }

        OnlineSearchResponse(items = merged, sourceErrors = errors)
    }

    suspend fun browseGenre(genre: FreeBookGenre): OnlineSearchResponse = withContext(Dispatchers.IO) {
        try {
            val items = LibRuMainClient.browseGenre(genre, limit = 24)
            OnlineSearchResponse(items = items)
        } catch (e: Exception) {
            OnlineSearchResponse(
                items = emptyList(),
                sourceErrors = mapOf("Lib.ru" to (e.message ?: "Не удалось загрузить жанр"))
            )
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
                runCatching { HttpHelper.getBytes(url) }.getOrNull()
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
