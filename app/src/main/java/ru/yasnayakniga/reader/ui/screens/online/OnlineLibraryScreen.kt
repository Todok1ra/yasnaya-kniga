package ru.yasnayakniga.reader.ui.screens.online

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.yasnayakniga.reader.data.model.OpdsCatalogEntity
import ru.yasnayakniga.reader.data.online.FreeBookGenre
import ru.yasnayakniga.reader.data.online.OnlineBookItem
import ru.yasnayakniga.reader.data.online.OnlineLibrarySource
import ru.yasnayakniga.reader.ui.OnlineSearchUiState
import ru.yasnayakniga.reader.ui.components.FormatBadge
import ru.yasnayakniga.reader.ui.theme.LocalComfortTokens
import java.net.URLEncoder

private val quickClassicAuthors = listOf(
    "Шукшин",
    "Булгаков",
    "Стругацкие",
    "Чехов",
    "Пушкин",
    "Толстой",
    "Паустовский",
    "Агата Кристи",
    "Джек Лондон",
    "Ремарк",
    "Сказки"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlineLibraryScreen(
    state: OnlineSearchUiState,
    opdsCatalogs: List<OpdsCatalogEntity>,
    onQueryChange: (String) -> Unit,
    onSelectSource: (OnlineLibrarySource?) -> Unit,
    onSearchSubmit: () -> Unit,
    onCancelSearch: () -> Unit,
    onQuickAuthorClick: (String) -> Unit,
    onSelectGenre: (FreeBookGenre) -> Unit,
    onDownloadBook: (OnlineBookItem) -> Unit,
    onOpenDownloadedBook: (Long) -> Unit,
    onDismissMessage: () -> Unit,
    onAddOpdsCatalog: (String, String) -> Unit,
    onDeleteOpdsCatalog: (Long) -> Unit,
    onDownloadByUrl: (String) -> Unit,
    onScanFolderClick: () -> Unit
) {
    val tokens = LocalComfortTokens.current
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current

    var showOpdsDialog by remember { mutableStateOf(false) }
    var showDirectUrlDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!state.hasSearchedOnce && !state.isSearching) {
            onSearchSubmit()
        }
    }

    fun openExternalUrl(url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            context.startActivity(intent)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Title & VPN-free reassurance
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Поиск книг в интернете",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "6 бесплатных библиотек без VPN — книги скачиваются и читаются прямо здесь, без покупок",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Large search bar + big "Найти" button
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                    leadingIcon = {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Очистить")
                            }
                        }
                    },
                    placeholder = {
                        Text("Введите автора или название книги…")
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboard?.hide()
                            onSearchSubmit()
                        }
                    )
                )

                Button(
                    onClick = {
                        keyboard?.hide()
                        if (state.isSearching) onCancelSearch() else onSearchSubmit()
                    },
                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                ) {
                    Icon(
                        imageVector = if (state.isSearching) Icons.Rounded.Clear else Icons.Rounded.Search,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.isSearching) "Остановить поиск" else "Найти книги",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }

        // Extra tools: OPDS catalogs, Direct URL download, Scan Downloads folder
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Дополнительные способы добавить любую книгу",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showOpdsDialog = true },
                        shape = RoundedCornerShape(tokens.buttonCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (opdsCatalogs.isEmpty()) "Свои библиотеки (OPDS)"
                            else "Мои OPDS (${opdsCatalogs.size})"
                        )
                    }
                    FilledTonalButton(
                        onClick = { showDirectUrlDialog = true },
                        enabled = !state.isDownloadingUrl,
                        shape = RoundedCornerShape(tokens.buttonCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Скачать по ссылке")
                    }
                    FilledTonalButton(
                        onClick = onScanFolderClick,
                        shape = RoundedCornerShape(tokens.buttonCornerRadius),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Сканировать Загрузки")
                    }
                }
            }
        }

        // One-tap Free Genres (instant 20+ downloadable books per genre)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Бесплатные жанры (нажмите, чтобы открыть подборку)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FreeBookGenre.entries.forEach { genre ->
                        val selected = state.selectedGenre == genre
                        if (selected) {
                            Button(
                                onClick = {
                                    keyboard?.hide()
                                    onSelectGenre(genre)
                                },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 46.dp)
                            ) {
                                Text(genre.title, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = {
                                    keyboard?.hide()
                                    onSelectGenre(genre)
                                },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 46.dp)
                            ) {
                                Text(genre.title)
                            }
                        }
                    }
                }
            }
        }

        // Quick 1-tap classic authors
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Популярные авторы (нажмите для поиска)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickClassicAuthors.forEach { author ->
                        val isCurrent = state.query.trim().equals(author, ignoreCase = true)
                        if (isCurrent) {
                            FilledTonalButton(
                                onClick = {
                                    keyboard?.hide()
                                    onQuickAuthorClick(author)
                                },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text(author, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    keyboard?.hide()
                                    onQuickAuthorClick(author)
                                },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.heightIn(min = 44.dp)
                            ) {
                                Text(author)
                            }
                        }
                    }
                }
            }
        }

        // Library source selector
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Где искать (библиотеки без VPN)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val visibleSources = remember(opdsCatalogs.size) {
                    OnlineLibrarySource.entries.filter {
                        it != OnlineLibrarySource.OPDS_CUSTOM || opdsCatalogs.isNotEmpty()
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        SourceSelectorChip(
                            label = "Все библиотеки",
                            selected = state.selectedSource == null,
                            onClick = { onSelectSource(null) }
                        )
                    }
                    items(visibleSources) { source ->
                        SourceSelectorChip(
                            label = if (source == OnlineLibrarySource.OPDS_CUSTOM) {
                                "Мои OPDS (${opdsCatalogs.size})"
                            } else {
                                source.shortName
                            },
                            selected = state.selectedSource == source,
                            onClick = { onSelectSource(source) }
                        )
                    }
                }

                val sourceHint = state.selectedSource?.let {
                    "${it.displayName} — ${it.description}"
                } ?: buildString {
                    append("Поиск сразу по 6 бесплатным библиотекам: Lib.ru (проза, детективы, фантастика), iLibrary, Русская Викитека, Интернет-Архив, Az.Lib.ru и Гутенберг")
                    if (opdsCatalogs.isNotEmpty()) {
                        append(" + ваши OPDS (${opdsCatalogs.size})")
                    }
                    append(".")
                }
                Text(
                    text = sourceHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Status / Download success banner
        if (!state.message.isNullOrBlank()) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(tokens.cardCornerRadius),
                    border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (state.lastDownloadedBookId != null) {
                                Button(
                                    onClick = { onOpenDownloadedBook(state.lastDownloadedBookId) },
                                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text("Читать сейчас")
                                }
                            }
                            TextButton(
                                onClick = onDismissMessage,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Скрыть")
                            }
                        }
                    }
                }
            }
        }

        // Compact loading indicator (shown while first results arrive OR while remaining libraries finish)
        if (state.isSearching) {
            item {
                Card(
                    shape = RoundedCornerShape(tokens.cardCornerRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 3.dp)
                        Text(
                            text = if (state.results.isEmpty()) "Ищем бесплатные книги…"
                            else "Догружаем книги из остальных библиотек…",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        if (!state.isSearching && state.results.isEmpty() && state.hasSearchedOnce) {
            item {
                Card(
                    shape = RoundedCornerShape(tokens.cardCornerRadius),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "В 6 встроенных библиотеках эта книга не нашлась",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Попробуйте ввести только фамилию автора или одно главное слово из названия — либо нажмите одну из кнопок бесплатного поиска ниже.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (state.results.isNotEmpty()) {
            item {
                Text(
                    text = when {
                        state.selectedGenre != null -> "${state.selectedGenre.title} (${state.results.size} бесплатно)"
                        state.query.isBlank() -> "Бесплатная подборка (${state.results.size})"
                        else -> "Найденные бесплатные книги (${state.results.size})"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            items(state.results, key = { it.id }) { item ->
                val isDownloading = state.downloadingItemId == item.id
                val downloadedLocalId = state.downloadedBookIds[item.id]
                OnlineBookCard(
                    item = item,
                    isDownloading = isDownloading,
                    downloadedBookId = downloadedLocalId,
                    onDownload = { onDownloadBook(item) },
                    onOpenBook = onOpenDownloadedBook
                )
            }
        }

        // Always-available "Find ANY book across Russian web catalogs (no VPN)" card
        item {
            ExternalWebSearchCard(
                query = state.query,
                onOpenUrl = ::openExternalUrl,
                onScanFolderClick = onScanFolderClick
            )
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showOpdsDialog) {
        OpdsCatalogsDialog(
            catalogs = opdsCatalogs,
            onAdd = { name, url -> onAddOpdsCatalog(name, url) },
            onDelete = onDeleteOpdsCatalog,
            onDismiss = { showOpdsDialog = false }
        )
    }

    if (showDirectUrlDialog) {
        DirectUrlDownloadDialog(
            onDownload = { url ->
                showDirectUrlDialog = false
                onDownloadByUrl(url)
            },
            onDismiss = { showDirectUrlDialog = false }
        )
    }
}

@Composable
private fun ExternalWebSearchCard(
    query: String,
    onOpenUrl: (String) -> Unit,
    onScanFolderClick: () -> Unit
) {
    val tokens = LocalComfortTokens.current
    val trimmed = query.trim()
    val encoded = remember(trimmed) {
        URLEncoder.encode(trimmed.ifBlank { "бесплатные книги" }, "UTF-8")
    }
    val yandexEncoded = remember(trimmed) {
        URLEncoder.encode(
            if (trimmed.isBlank()) "читать книги бесплатно скачать fb2 epub"
            else "$trimmed читать бесплатно скачать fb2 epub",
            "UTF-8"
        )
    }

    Card(
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = if (trimmed.isBlank()) "Ещё бесплатные книги (если не нашлось выше)"
                else "Искать «$trimmed» только БЕСПЛАТНО",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Кнопки ниже открывают только бесплатные разделы (без покупки) и работают в России без VPN. Скачанный файл FB2/EPUB/TXT/PDF откроется прямо в «Ясной Книге».",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f)
            )

            Button(
                onClick = { onOpenUrl("https://author.today/search?category=works&q=$encoded&eg=free") },
                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Author.Today — только бесплатные", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = { onOpenUrl("https://litmarket.ru/search?q=$encoded&price=free") },
                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Литмаркет — только бесплатные")
            }

            OutlinedButton(
                onClick = { onOpenUrl("https://www.litres.ru/search/?q=$encoded&price=free") },
                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Литрес — только бесплатный раздел")
            }

            OutlinedButton(
                onClick = { onOpenUrl("https://ya.ru/search/?text=$yandexEncoded") },
                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Яндекс — найти бесплатный FB2 / EPUB")
            }

            TextButton(
                onClick = onScanFolderClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Уже скачали? Добавить из папки Загрузки", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun OpdsCatalogsDialog(
    catalogs: List<OpdsCatalogEntity>,
    onAdd: (String, String) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalComfortTokens.current
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Свои OPDS-библиотеки",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Вы можете подключить любой OPDS-каталог (например, домашнюю библиотеку Calibre или внешний каталог по адресу). После добавления поиск в приложении будет идти и по нему.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название (например: Моя библиотека)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Адрес OPDS (например: http://.../opds)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (name.isNotBlank() && url.isNotBlank()) {
                            onAdd(name, url)
                            name = ""
                            url = ""
                        }
                    },
                    enabled = name.isNotBlank() && url.isNotBlank(),
                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Добавить библиотеку")
                }

                if (catalogs.isNotEmpty()) {
                    Text(
                        text = "Подключённые каталоги:",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    catalogs.forEach { cat ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cat.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = cat.url,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(onClick = { onDelete(cat.id) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить каталог")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Закрыть")
            }
        }
    )
}

@Composable
private fun DirectUrlDownloadDialog(
    onDownload: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalComfortTokens.current
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Скачать книгу по ссылке",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Вставьте прямую ссылку на файл FB2, EPUB, TXT или PDF (или ссылку на книгу с ilibrary.ru / az.lib.ru):",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onDownload(url) },
                enabled = url.trim().length >= 8,
                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Скачать")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Отмена")
            }
        }
    )
}

@Composable
private fun SourceSelectorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val tokens = LocalComfortTokens.current
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(tokens.buttonCornerRadius),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(label, fontWeight = FontWeight.Bold)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(tokens.buttonCornerRadius),
            border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(label)
        }
    }
}

@Composable
private fun OnlineBookCard(
    item: OnlineBookItem,
    isDownloading: Boolean,
    downloadedBookId: Long?,
    onDownload: () -> Unit,
    onOpenBook: (Long) -> Unit
) {
    val tokens = LocalComfortTokens.current
    Card(
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FormatBadge(formatName = item.sourceBadge)
                FormatBadge(formatName = item.formatLabel)
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = item.author,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium
            )

            if (item.description.isNotBlank()) {
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (downloadedBookId != null) {
                Button(
                    onClick = { onOpenBook(downloadedBookId) },
                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Скачано — Открыть книгу", fontWeight = FontWeight.Bold)
                }
            } else {
                FilledTonalButton(
                    onClick = onDownload,
                    enabled = !isDownloading,
                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    if (isDownloading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Скачиваем в библиотеку…", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Скачать в библиотеку", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
