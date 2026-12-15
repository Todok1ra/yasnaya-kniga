package ru.yasnayakniga.reader.data.online

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import ru.yasnayakniga.reader.data.model.BookEntity
import ru.yasnayakniga.reader.data.model.BookFormat
import ru.yasnayakniga.reader.data.repository.LibraryRepository

class OnlineCatalogRepository(
    private val libraryRepository: LibraryRepository
) {

    suspend fun searchBooks(
        query: String,
        selectedSource: OnlineLibrarySource? = null
    ): OnlineSearchResponse = withContext(Dispatchers.IO) {
        val sources = if (selectedSource != null) {
            listOf(selectedSource)
        } else {
            listOf(
                OnlineLibrarySource.ILIBRARY,
                OnlineLibrarySource.WIKISOURCE,
                OnlineLibrarySource.AZ_LIB_RU,
                OnlineLibrarySource.GUTENBERG
            )
        }

        val perSourceLimit = if (selectedSource != null) 16 else 6

        val perSourceResults = supervisorScope {
            sources.map { source ->
                async {
                    try {
                        val items = when (source) {
                            OnlineLibrarySource.WIKISOURCE -> WikisourceClient.search(query, perSourceLimit)
                            OnlineLibrarySource.ILIBRARY -> ILibraryClient.search(query, perSourceLimit)
                            OnlineLibrarySource.AZ_LIB_RU -> AzLibRuClient.search(query, perSourceLimit)
                            OnlineLibrarySource.GUTENBERG -> GutenbergClient.search(query, perSourceLimit)
                        }
                        Triple(source, items, null as String?)
                    } catch (e: Exception) {
                        Triple(source, emptyList(), e.message ?: "Библиотека временно не отвечает")
                    }
                }
            }.awaitAll()
        }

        val errors = mutableMapOf<OnlineLibrarySource, String>()
        val buckets = mutableListOf<List<OnlineBookItem>>()

        for ((source, items, err) in perSourceResults) {
            if (err != null) {
                errors[source] = err
            }
            if (items.isNotEmpty()) {
                buckets.add(items)
            }
        }

        // Interleave results across libraries so user immediately sees variety from all sources
        val merged = mutableListOf<OnlineBookItem>()
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        for (i in 0 until maxLen) {
            for (bucket in buckets) {
                if (i < bucket.size) {
                    merged.add(bucket[i])
                }
            }
        }

        OnlineSearchResponse(
            items = merged,
            sourceErrors = errors
        )
    }

    suspend fun downloadAndAddToLibrary(item: OnlineBookItem): Result<BookEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val (bytes, format) = when (item.source) {
                OnlineLibrarySource.WIKISOURCE -> WikisourceClient.downloadAsFb2(item) to BookFormat.FB2
                OnlineLibrarySource.ILIBRARY -> ILibraryClient.downloadAsFb2(item) to BookFormat.FB2
                OnlineLibrarySource.AZ_LIB_RU -> AzLibRuClient.downloadAsFb2(item) to BookFormat.FB2
                OnlineLibrarySource.GUTENBERG -> GutenbergClient.downloadBytes(item)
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
}
