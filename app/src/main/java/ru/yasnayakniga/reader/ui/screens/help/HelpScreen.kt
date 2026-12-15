package ru.yasnayakniga.reader.ui.screens.help

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ru.yasnayakniga.reader.ui.theme.LocalComfortTokens

@Composable
fun HelpScreen(
    guideBookId: Long?,
    onOpenGuideBook: (Long) -> Unit,
    onOpenOnlineSearch: () -> Unit,
    onOpenAppearance: () -> Unit
) {
    val tokens = LocalComfortTokens.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Памятка читателя",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Всё самое важное — простыми словами.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (guideBookId != null) {
            item {
                Button(
                    onClick = { onOpenGuideBook(guideBookId) },
                    shape = RoundedCornerShape(tokens.buttonCornerRadius),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Открыть книгу-путеводитель")
                }
            }
        }

        item {
            HelpTipCard(
                icon = Icons.Rounded.CloudDownload,
                title = "Как искать книги в интернете без VPN",
                body = "Откройте вкладку «Интернет» внизу экрана. Вы можете нажать на имя популярного автора (Чехов, Пушкин, Толстой и др.) или ввести своё название. Доступны 4 бесплатные библиотеки: Русская Викитека, iLibrary, Библиотека Мошкова (az.lib.ru) и Проект «Гутенберг». После скачивания книга останется на телефоне и будет открываться без интернета."
            )
        }

        item {
            HelpTipCard(
                icon = Icons.Rounded.AddCircleOutline,
                title = "Как добавить свою книгу",
                body = "На вкладке «Библиотека» нажмите большую кнопку «Добавить книгу с телефона» и выберите нужный файл в формате FB2, EPUB, TXT или PDF. Книга сохранится в библиотеке."
            )
        }

        item {
            HelpTipCard(
                icon = Icons.Rounded.Palette,
                title = "Как беречь глаза и менять оформление",
                body = "Откройте вкладку «Оформление» внизу экрана или нажмите «Вид и шрифт» прямо во время чтения. Там можно выбрать один из 5 стилей интерфейса (например, «Тёплая бумага», «Защита глаз» или «Ночной покой»), включить тёплый фильтр и увеличить размер букв."
            )
        }

        item {
            HelpTipCard(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                title = "Как слушать книгу вслух",
                body = "В открытой книге нажмите кнопку «Слушать» на нижней панели. Приложение прочитает текст голосом и будет выделять текущий абзац. Вы всегда можете поставить на паузу или замедлить речь."
            )
        }

        item {
            HelpTipCard(
                icon = Icons.Rounded.BookmarkBorder,
                title = "Закладки и сохранение места",
                body = "Приложение само запоминает, где вы остановились. А если хочется отметить любимое место, нажмите «Закладка» в верхней части экрана — потом к нему легко вернуться через список «Закладки»."
            )
        }

        item {
            Button(
                onClick = onOpenOnlineSearch,
                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
            ) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Открыть поиск книг в интернете")
            }
        }

        item {
            Button(
                onClick = onOpenAppearance,
                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
            ) {
                Icon(Icons.Rounded.Palette, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Перейти к настройкам комфорта глаз")
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun HelpTipCard(
    icon: ImageVector,
    title: String,
    body: String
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
