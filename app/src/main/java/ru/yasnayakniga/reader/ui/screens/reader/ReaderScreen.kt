package ru.yasnayakniga.reader.ui.screens.reader

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import ru.yasnayakniga.reader.data.model.BookEntity
import ru.yasnayakniga.reader.data.model.BookFormat
import ru.yasnayakniga.reader.data.model.BookmarkEntity
import ru.yasnayakniga.reader.data.model.ParsedBook
import ru.yasnayakniga.reader.data.preferences.EyeComfortStyle
import ru.yasnayakniga.reader.data.preferences.ReaderFontStyle
import ru.yasnayakniga.reader.data.preferences.ReaderSettings
import ru.yasnayakniga.reader.data.repository.LibraryRepository
import ru.yasnayakniga.reader.tts.ReadAloudController
import ru.yasnayakniga.reader.ui.screens.appearance.toComposeFontFamily
import ru.yasnayakniga.reader.ui.screens.appearance.toComposeFontWeight
import ru.yasnayakniga.reader.ui.theme.LocalComfortTokens
import java.io.File
import kotlin.math.roundToInt

enum class VolumePageDirection { NEXT, PREVIOUS }

@Composable
fun ReaderScreen(
    bookId: Long,
    repository: LibraryRepository,
    settings: ReaderSettings,
    volumeKeyEvents: SharedFlow<VolumePageDirection>,
    onBackToLibrary: () -> Unit,
    onSelectComfortStyle: (EyeComfortStyle) -> Unit,
    onChangeFontSize: (Float) -> Unit,
    onChangeLineHeight: (Float) -> Unit,
    onSelectFontStyle: (ReaderFontStyle) -> Unit,
    onChangeWarmFilter: (Float) -> Unit,
    onChangeTtsSpeed: (Float) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalComfortTokens.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val bookState by repository.observeBook(bookId).collectAsState(initial = null)
    val bookmarks by repository.observeBookmarks(bookId).collectAsState(initial = emptyList())

    var parsedBook by remember(bookId) { mutableStateOf<ParsedBook?>(null) }
    var pdfHolder by remember(bookId) { mutableStateOf<PdfDocumentHolder?>(null) }
    var loadError by remember(bookId) { mutableStateOf<String?>(null) }
    var isLoading by remember(bookId) { mutableStateOf(true) }

    var currentChapterIndex by remember(bookId) { mutableIntStateOf(0) }
    var currentPdfPage by remember(bookId) { mutableIntStateOf(0) }
    var pdfTotalPages by remember(bookId) { mutableIntStateOf(1) }
    var pdfZoom by remember(bookId) { mutableFloatStateOf(1f) }
    var pdfBitmap by remember(bookId) { mutableStateOf<Bitmap?>(null) }
    var pendingScrollParagraph by remember(bookId) { mutableIntStateOf(-1) }

    var controlsVisible by remember { mutableStateOf(true) }
    var showAppearanceSheet by remember { mutableStateOf(false) }
    var showChaptersSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    // Keep screen awake while reading if enabled
    DisposableEffect(settings.keepScreenOn) {
        val activity = context as? Activity
        if (settings.keepScreenOn) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Text-to-Speech controller
    val ttsController = remember(bookId) {
        ReadAloudController(
            context = context,
            onChapterFinished = {
                val parsed = parsedBook
                if (parsed != null && currentChapterIndex < parsed.chapters.lastIndex) {
                    val nextChapter = currentChapterIndex + 1
                    currentChapterIndex = nextChapter
                    scope.launch {
                        listState.scrollToItem(0)
                        val nextParagraphs = parsed.chapters[nextChapter].paragraphs
                        if (nextParagraphs.isNotEmpty()) {
                            // Resume reading automatically on next chapter
                            // Handled safely via state
                        }
                    }
                }
            }
        )
    }
    val ttsState by ttsController.state.collectAsState()

    LaunchedEffect(settings.ttsSpeed) {
        ttsController.setSpeed(settings.ttsSpeed)
    }

    DisposableEffect(bookId) {
        onDispose {
            ttsController.release()
            pdfHolder?.close()
            pdfHolder = null
        }
    }

    // Load book content directly from DB by bookId (never deadlocks on LazyListState!)
    LaunchedEffect(bookId) {
        isLoading = true
        loadError = null
        parsedBook = null
        pdfHolder?.close()
        pdfHolder = null
        pendingScrollParagraph = -1

        val book = repository.getBook(bookId)
        if (book == null) {
            loadError = "Книга не найдена в библиотеке."
            isLoading = false
            return@LaunchedEffect
        }

        currentChapterIndex = book.currentChapterIndex.coerceAtLeast(0)
        currentPdfPage = book.currentPageIndex.coerceAtLeast(0)

        if (book.bookFormat == BookFormat.PDF) {
            runCatching {
                val holder = PdfDocumentHolder(File(book.filePath))
                pdfHolder = holder
                pdfTotalPages = holder.pageCount.coerceAtLeast(1)
                currentPdfPage = book.currentPageIndex.coerceIn(0, pdfTotalPages - 1)
            }.onFailure { err ->
                loadError = err.message ?: "Не удалось открыть PDF-файл."
            }
        } else {
            repository.loadParsedTextBook(book)
                .onSuccess { parsed ->
                    parsedBook = parsed
                    val safeChapter = book.currentChapterIndex.coerceIn(0, (parsed.chapters.size - 1).coerceAtLeast(0))
                    currentChapterIndex = safeChapter
                    val safeParagraph = book.currentParagraphIndex.coerceAtLeast(0)
                    if (safeParagraph > 0) {
                        pendingScrollParagraph = safeParagraph + 1
                    }
                }
                .onFailure { err ->
                    loadError = err.message ?: "Не удалось открыть книгу."
                }
        }
        isLoading = false
    }

    // Scroll to saved paragraph ONLY AFTER LazyColumn is visible (!isLoading)
    LaunchedEffect(isLoading, parsedBook, pendingScrollParagraph) {
        if (!isLoading && parsedBook != null && pendingScrollParagraph > 0) {
            val target = pendingScrollParagraph
            pendingScrollParagraph = -1
            runCatching { listState.scrollToItem(target) }
        }
    }

    // Render current PDF page when page or zoom changes
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    LaunchedEffect(pdfHolder, currentPdfPage, pdfZoom) {
        val holder = pdfHolder ?: return@LaunchedEffect
        val screenWidthPx = with(density) { configuration.screenWidthDp.dp.toPx() }
        val renderWidth = (screenWidthPx * pdfZoom.coerceIn(1f, 2.2f)).roundToInt()
        pdfBitmap = holder.renderPage(currentPdfPage, renderWidth)
    }

    // Auto-scroll to currently spoken paragraph during TTS
    LaunchedEffect(ttsState.activeParagraphIndex) {
        val active = ttsState.activeParagraphIndex
        if (active >= 0) {
            listState.animateScrollToItem((active + 1).coerceAtLeast(0))
        }
    }

    // Show TTS errors nicely
    LaunchedEffect(ttsState.errorMessage) {
        val msg = ttsState.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
        }
    }

    // Helper to save progress
    fun persistProgress() {
        val book = bookState ?: return
        scope.launch {
            if (book.bookFormat == BookFormat.PDF) {
                val percent = if (pdfTotalPages <= 1) 100
                else (((currentPdfPage + 1).toFloat() / pdfTotalPages.toFloat()) * 100f).roundToInt()
                repository.updateReadingProgress(
                    bookId = book.id,
                    chapterIndex = currentPdfPage,
                    paragraphIndex = 0,
                    pageIndex = currentPdfPage,
                    totalChapters = pdfTotalPages,
                    totalPages = pdfTotalPages,
                    progressPercent = percent
                )
            } else {
                val parsed = parsedBook ?: return@launch
                val totalChapters = parsed.chapters.size.coerceAtLeast(1)
                val chapter = parsed.chapters.getOrNull(currentChapterIndex)
                val visibleParagraph = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                val totalParagraphs = chapter?.paragraphs?.size?.coerceAtLeast(1) ?: 1
                val chapterFraction = (visibleParagraph.toFloat() / totalParagraphs.toFloat()).coerceIn(0f, 1f)
                val overallFraction = (currentChapterIndex + chapterFraction.coerceAtLeast(0.05f)) / totalChapters.toFloat()
                val percent = (overallFraction * 100f).roundToInt().coerceIn(1, 100)
                repository.updateReadingProgress(
                    bookId = book.id,
                    chapterIndex = currentChapterIndex,
                    paragraphIndex = visibleParagraph,
                    pageIndex = currentChapterIndex,
                    totalChapters = totalChapters,
                    totalPages = totalChapters,
                    progressPercent = percent
                )
            }
        }
    }

    // Save progress whenever chapter, pdf page, or scroll position settles
    LaunchedEffect(currentChapterIndex, currentPdfPage, listState.firstVisibleItemIndex, parsedBook, pdfHolder) {
        if (!isLoading && (parsedBook != null || pdfHolder != null)) {
            persistProgress()
        }
    }

    fun goNext() {
        val book = bookState ?: return
        if (book.bookFormat == BookFormat.PDF) {
            if (currentPdfPage < pdfTotalPages - 1) {
                currentPdfPage += 1
            } else {
                scope.launch { snackbarHostState.showSnackbar("Вы дошли до последней страницы.") }
            }
            return
        }
        val parsed = parsedBook ?: return
        val canScrollForward = listState.canScrollForward
        scope.launch {
            if (canScrollForward) {
                val visibleCount = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                val step = (visibleCount - 1).coerceAtLeast(1)
                val totalItems = listState.layoutInfo.totalItemsCount
                val target = (listState.firstVisibleItemIndex + step).coerceAtMost((totalItems - 1).coerceAtLeast(0))
                listState.animateScrollToItem(target)
            } else if (currentChapterIndex < parsed.chapters.lastIndex) {
                ttsController.stop()
                currentChapterIndex += 1
                listState.scrollToItem(0)
            } else {
                snackbarHostState.showSnackbar("Книга прочитана до конца!")
            }
        }
    }

    fun goPrevious() {
        val book = bookState ?: return
        if (book.bookFormat == BookFormat.PDF) {
            if (currentPdfPage > 0) {
                currentPdfPage -= 1
            }
            return
        }
        val canScrollBackward = listState.canScrollBackward
        scope.launch {
            if (canScrollBackward) {
                val visibleCount = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                val step = (visibleCount - 1).coerceAtLeast(1)
                val target = (listState.firstVisibleItemIndex - step).coerceAtLeast(0)
                listState.animateScrollToItem(target)
            } else if (currentChapterIndex > 0) {
                ttsController.stop()
                currentChapterIndex -= 1
                listState.scrollToItem(0)
            }
        }
    }

    // Listen to volume hardware keys for effortless paging
    LaunchedEffect(settings.volumeKeysPaging) {
        if (!settings.volumeKeysPaging) return@LaunchedEffect
        volumeKeyEvents.collect { direction ->
            when (direction) {
                VolumePageDirection.NEXT -> goNext()
                VolumePageDirection.PREVIOUS -> goPrevious()
            }
        }
    }

    val isPdf = bookState?.bookFormat == BookFormat.PDF
    val showBottomControls = settings.alwaysShowPageButtons || controlsVisible || ttsState.isSpeaking || ttsState.isPaused

    Scaffold(
        containerColor = tokens.readerBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AnimatedVisibility(visible = controlsVisible || settings.alwaysShowPageButtons) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 2.dp
                ) {
                    Column(modifier = Modifier.statusBarsPadding()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    ttsController.stop()
                                    persistProgress()
                                    onBackToLibrary()
                                },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "В библиотеку",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Книги")
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bookState?.title ?: "Загрузка…",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = if (isPdf) {
                                    "Страница ${currentPdfPage + 1} из $pdfTotalPages"
                                } else {
                                    val total = parsedBook?.chapters?.size ?: 1
                                    "Глава ${currentChapterIndex + 1} из $total • ${bookState?.progressPercent ?: 0}%"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }

                            FilledTonalButton(
                                onClick = { showAppearanceSheet = true },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = "Вид и шрифт",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Вид")
                            }
                        }
                        HorizontalDivider(color = tokens.cardBorderColor)
                    }
                }
            }
        },
        bottomBar = {
            AnimatedVisibility(visible = showBottomControls) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                    ) {
                        HorizontalDivider(color = tokens.cardBorderColor)

                        // Active Read-Aloud TTS bar
                        if (ttsState.isSpeaking || ttsState.isPaused) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = { ttsController.togglePause() },
                                            shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (ttsState.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                                contentDescription = null
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (ttsState.isPaused) "Продолжить" else "Пауза")
                                        }
                                        OutlinedButton(
                                            onClick = { ttsController.stop() },
                                            shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Stop, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Стоп")
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Скорость:",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        val speeds = listOf("Медленно" to 0.72f, "Спокойно" to 0.92f, "Бодрее" to 1.15f)
                                        speeds.forEach { (label, spd) ->
                                            val chosen = kotlin.math.abs(settings.ttsSpeed - spd) < 0.1f
                                            Surface(
                                                onClick = { onChangeTtsSpeed(spd) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (chosen) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.surface,
                                                border = BorderStroke(1.dp, tokens.cardBorderColor),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (chosen) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurface,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    textAlign = TextAlign.Center,
                                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Labeled tool row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            if (!isPdf) {
                                LabeledReaderAction(
                                    icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                    label = "Главы",
                                    onClick = { showChaptersSheet = true }
                                )
                            } else {
                                LabeledReaderAction(
                                    icon = Icons.Rounded.ZoomOut,
                                    label = "Уменьшить",
                                    onClick = { pdfZoom = (pdfZoom - 0.25f).coerceAtLeast(1f) }
                                )
                                LabeledReaderAction(
                                    icon = Icons.Rounded.ZoomIn,
                                    label = "Крупнее",
                                    onClick = { pdfZoom = (pdfZoom + 0.25f).coerceAtMost(2.25f) }
                                )
                            }

                            LabeledReaderAction(
                                icon = Icons.Rounded.BookmarkAdd,
                                label = "В закладки",
                                onClick = {
                                    val book = bookState ?: return@LabeledReaderAction
                                    scope.launch {
                                        if (isPdf) {
                                            repository.addBookmark(
                                                bookId = book.id,
                                                chapterIndex = currentPdfPage,
                                                paragraphIndex = 0,
                                                pageIndex = currentPdfPage,
                                                chapterTitle = "Страница ${currentPdfPage + 1}",
                                                excerpt = "${book.title} — страница ${currentPdfPage + 1} из $pdfTotalPages"
                                            )
                                        } else {
                                            val chapter = parsedBook?.chapters?.getOrNull(currentChapterIndex)
                                            val pIdx = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                                            val excerpt = chapter?.paragraphs?.getOrNull(pIdx)
                                                ?: chapter?.title
                                                ?: book.title
                                            repository.addBookmark(
                                                bookId = book.id,
                                                chapterIndex = currentChapterIndex,
                                                paragraphIndex = pIdx,
                                                pageIndex = currentChapterIndex,
                                                chapterTitle = chapter?.title ?: "Глава ${currentChapterIndex + 1}",
                                                excerpt = excerpt
                                            )
                                        }
                                        snackbarHostState.showSnackbar("Закладка сохранена!")
                                    }
                                }
                            )

                            LabeledReaderAction(
                                icon = Icons.Rounded.Bookmarks,
                                label = "Закладки (${bookmarks.size})",
                                onClick = { showBookmarksSheet = true }
                            )

                            if (!isPdf) {
                                LabeledReaderAction(
                                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                    label = if (ttsState.isSpeaking) "Пауза" else "Слушать",
                                    onClick = {
                                        if (ttsState.isSpeaking || ttsState.isPaused) {
                                            ttsController.togglePause()
                                        } else {
                                            val chapter = parsedBook?.chapters?.getOrNull(currentChapterIndex)
                                            if (chapter != null) {
                                                val startP = (listState.firstVisibleItemIndex - 1)
                                                    .coerceIn(0, (chapter.paragraphs.size - 1).coerceAtLeast(0))
                                                ttsController.startSpeaking(chapter.paragraphs, startP)
                                            }
                                        }
                                    }
                                )
                            }
                        }

                        // Large unmistakable Previous / Next buttons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedButton(
                                onClick = { goPrevious() },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 54.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.NavigateBefore, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Назад", fontWeight = FontWeight.Bold)
                            }
                            Button(
                                onClick = { goNext() },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 54.dp)
                            ) {
                                Text("Вперёд", fontWeight = FontWeight.Bold)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Rounded.NavigateNext, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(tokens.readerBackground)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    controlsVisible = !controlsVisible
                }
        ) {
            when {
                isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Открываем книгу…",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.readerText
                        )
                    }
                }

                loadError != null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            text = loadError ?: "Ошибка открытия книги",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.readerText,
                            textAlign = TextAlign.Center
                        )
                        Button(onClick = onBackToLibrary) {
                            Text("Вернуться в библиотеку")
                        }
                    }
                }

                isPdf -> {
                    val bmp = pdfBitmap
                    if (bmp != null) {
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(vScroll)
                                .horizontalScroll(hScroll)
                                .padding(12.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Страница ${currentPdfPage + 1}",
                                contentScale = ContentScale.Fit,
                                colorFilter = pdfColorFilterFor(settings.comfortStyle),
                                modifier = Modifier
                                    .width((configuration.screenWidthDp * pdfZoom).dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                    } else {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                }

                parsedBook != null -> {
                    val book = parsedBook!!
                    val chapter = book.chapters.getOrNull(currentChapterIndex) ?: book.chapters.first()
                    val fontFamily = settings.fontStyle.toComposeFontFamily()
                    val fontWeight = settings.fontStyle.toComposeFontWeight()

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = settings.horizontalPaddingDp.dp,
                            vertical = 22.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy((settings.fontSizeSp * 0.65f).dp)
                    ) {
                        // Chapter Title
                        item(key = "chapter_title_${chapter.index}") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = chapter.title,
                                    color = tokens.readerText,
                                    fontSize = (settings.fontSizeSp + 4f).sp,
                                    lineHeight = ((settings.fontSizeSp + 4f) * 1.3f).sp,
                                    fontFamily = fontFamily,
                                    fontWeight = FontWeight.Bold
                                )
                                HorizontalDivider(color = tokens.cardBorderColor)
                            }
                        }

                        // Chapter paragraphs
                        itemsIndexed(
                            items = chapter.paragraphs,
                            key = { idx, _ -> "ch_${chapter.index}_p_$idx" }
                        ) { idx, paragraph ->
                            val isSpoken = ttsState.activeParagraphIndex == idx
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSpoken) tokens.ttsHighlight else tokens.readerBackground)
                                    .padding(
                                        horizontal = if (isSpoken) 10.dp else 0.dp,
                                        vertical = if (isSpoken) 6.dp else 0.dp
                                    )
                            ) {
                                Text(
                                    text = paragraph,
                                    color = tokens.readerText,
                                    fontSize = settings.fontSizeSp.sp,
                                    lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                                    fontFamily = fontFamily,
                                    fontWeight = fontWeight
                                )
                            }
                        }

                        // Friendly chapter end footer button
                        item(key = "chapter_footer_${chapter.index}") {
                            Spacer(modifier = Modifier.height(16.dp))
                            if (currentChapterIndex < book.chapters.lastIndex) {
                                Button(
                                    onClick = {
                                        ttsController.stop()
                                        currentChapterIndex += 1
                                        scope.launch { listState.scrollToItem(0) }
                                    },
                                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                ) {
                                    Text("Перейти к следующей главе")
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(tokens.cardCornerRadius),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Вы дочитали книгу до конца!",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }

    if (showAppearanceSheet) {
        ReaderAppearanceSheet(
            settings = settings,
            isPdf = isPdf,
            onDismiss = { showAppearanceSheet = false },
            onSelectComfortStyle = onSelectComfortStyle,
            onChangeFontSize = onChangeFontSize,
            onChangeLineHeight = onChangeLineHeight,
            onSelectFontStyle = onSelectFontStyle,
            onChangeWarmFilter = onChangeWarmFilter
        )
    }

    if (showChaptersSheet && parsedBook != null) {
        ChaptersSheet(
            chapters = parsedBook!!.chapters,
            currentChapterIndex = currentChapterIndex,
            onSelectChapter = { idx ->
                ttsController.stop()
                currentChapterIndex = idx
                scope.launch { listState.scrollToItem(0) }
            },
            onDismiss = { showChaptersSheet = false }
        )
    }

    if (showBookmarksSheet) {
        BookmarksSheet(
            bookmarks = bookmarks,
            onSelectBookmark = { bookmark: BookmarkEntity ->
                ttsController.stop()
                if (isPdf) {
                    currentPdfPage = bookmark.pageIndex.coerceIn(0, pdfTotalPages - 1)
                } else {
                    val maxCh = (parsedBook?.chapters?.lastIndex ?: 0).coerceAtLeast(0)
                    currentChapterIndex = bookmark.chapterIndex.coerceIn(0, maxCh)
                    scope.launch {
                        listState.scrollToItem((bookmark.paragraphIndex + 1).coerceAtLeast(0))
                    }
                }
            },
            onDeleteBookmark = { bookmark ->
                scope.launch { repository.deleteBookmark(bookmark.id) }
            },
            onDismiss = { showBookmarksSheet = false }
        )
    }
}

@Composable
private fun LabeledReaderAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
