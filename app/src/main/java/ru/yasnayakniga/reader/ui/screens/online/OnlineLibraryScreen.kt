package ru.yasnayakniga.reader.ui.screens.online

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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.yasnayakniga.reader.data.online.OnlineBookItem
import ru.yasnayakniga.reader.data.online.OnlineLibrarySource
import ru.yasnayakniga.reader.ui.OnlineSearchUiState
import ru.yasnayakniga.reader.ui.components.FormatBadge
import ru.yasnayakniga.reader.ui.theme.LocalComfortTokens

private val quickClassicAuthors = listOf(
    "Чехов",
    "Пушкин",
    "Толстой",
    "Достоевский",
    "Гоголь",
    "Тургенев",
    "Бунин",
    "Куприн",
    "Бажов"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnlineLibraryScreen(
    state: OnlineSearchUiState,
    onQueryChange: (String) -> Unit,
    onSelectSource: (OnlineLibrarySource?) -> Unit,
    onSearchSubmit: () -> Unit,
    onQuickAuthorClick: (String) -> Unit,
    onDownloadBook: (OnlineBookItem) -> Unit,
    onOpenDownloadedBook: (Long) -> Unit,
    onDismissMessage: () -> Unit
) {
    val tokens = LocalComfortTokens.current
    val keyboard = LocalSoftwareKeyboardController.current

    // Automatically load starter classic recommendations on first visit
    LaunchedEffect(Unit) {
        if (!state.hasSearchedOnce && !state.isSearching) {
            onSearchSubmit()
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
                        text = "Бесплатные открытые библиотеки — работают в России без VPN",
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
                        Text("Автор или название: Чехов, Каштанка…")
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
                        onSearchSubmit()
                    },
                    enabled = !state.isSearching,
                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (state.isSearching) "Ищем книги…" else "Найти книги",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }

        // Quick 1-tap classic authors (so seniors don't have to type!)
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
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        SourceSelectorChip(
                            label = "Все библиотеки",
                            selected = state.selectedSource == null,
                            onClick = { onSelectSource(null) }
                        )
                    }
                    items(OnlineLibrarySource.entries) { source ->
                        SourceSelectorChip(
                            label = source.shortName,
                            selected = state.selectedSource == source,
                            onClick = { onSelectSource(source) }
                        )
                    }
                }

                // Helpful short description of selected library
                val sourceHint = state.selectedSource?.let {
                    "${it.displayName} (${it.host}) — ${it.description}"
                } ?: "Поиск сразу по 4 открытым библиотекам: iLibrary, Русская Викитека, Библиотека Мошкова (az.lib.ru) и Проект «Гутенберг»."
                Text(
                    text = sourceHint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Download success or error banner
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

        // Loading / Empty / Results
        if (state.isSearching) {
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
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Ищем книги в открытых библиотеках…",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        } else if (state.results.isEmpty() && state.hasSearchedOnce) {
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
                            .padding(22.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Книги не найдены",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (state.sourceErrors.isNotEmpty()) {
                                "Проверьте подключение к интернету или попробуйте выбрать другую библиотеку или более короткий запрос (например, фамилию автора)."
                            } else {
                                "Попробуйте ввести фамилию автора (например: Чехов, Пушкин, Толстой) или выберите «Все библиотеки»."
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else if (state.results.isNotEmpty()) {
            item {
                Text(
                    text = if (state.query.isBlank()) "Рекомендуемая классика (${state.results.size})"
                    else "Найденные книги (${state.results.size})",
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

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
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
                FormatBadge(formatName = item.source.shortName)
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
