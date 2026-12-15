package ru.yasnayakniga.reader.ui.screens.appearance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.yasnayakniga.reader.data.preferences.EyeComfortStyle
import ru.yasnayakniga.reader.data.preferences.ReaderFontStyle
import ru.yasnayakniga.reader.data.preferences.ReaderSettings
import ru.yasnayakniga.reader.data.preferences.UiScaleMode
import ru.yasnayakniga.reader.ui.theme.LocalComfortTokens
import ru.yasnayakniga.reader.ui.theme.comfortTokensFor
import kotlin.math.roundToInt

@Composable
fun AppearanceScreen(
    settings: ReaderSettings,
    onSelectComfortStyle: (EyeComfortStyle) -> Unit,
    onSelectUiScale: (UiScaleMode) -> Unit,
    onSelectFontStyle: (ReaderFontStyle) -> Unit,
    onChangeFontSize: (Float) -> Unit,
    onChangeLineHeight: (Float) -> Unit,
    onChangeWarmFilter: (Float) -> Unit,
    onToggleAlwaysShowPageButtons: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleVolumeKeysPaging: (Boolean) -> Unit
) {
    val tokens = LocalComfortTokens.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Комфорт для глаз",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Выберите оформление интерфейса и размер текста, в котором глазам спокойнее всего.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live preview card
        item {
            LiveReadingPreviewCard(settings = settings)
        }

        // 5 Visual Comfort Interface Styles
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Стиль оформления интерфейса",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                EyeComfortStyle.entries.forEach { style ->
                    ComfortStyleOptionCard(
                        style = style,
                        isSelected = settings.comfortStyle == style,
                        onClick = { onSelectComfortStyle(style) }
                    )
                }
            }
        }

        // Warm eye filter (blue-light protection)
        item {
            SectionCard(title = "Тёплый фильтр (меньше синего света)") {
                val percent = (settings.warmEyeFilterStrength / 0.45f * 100f).roundToInt()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RemoveRedEye,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = if (percent == 0) "Фильтр выключен"
                        else "Мягкий янтарный оттенок: $percent%",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                Slider(
                    value = settings.warmEyeFilterStrength,
                    onValueChange = onChangeWarmFilter,
                    valueRange = 0f..0.45f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickFilterChip("Выкл", settings.warmEyeFilterStrength < 0.02f, Modifier.weight(1f)) {
                        onChangeWarmFilter(0f)
                    }
                    QuickFilterChip("Мягкий", settings.warmEyeFilterStrength in 0.05f..0.15f, Modifier.weight(1f)) {
                        onChangeWarmFilter(0.10f)
                    }
                    QuickFilterChip("Тёплый", settings.warmEyeFilterStrength in 0.16f..0.30f, Modifier.weight(1f)) {
                        onChangeWarmFilter(0.24f)
                    }
                    QuickFilterChip("Вечер", settings.warmEyeFilterStrength > 0.30f, Modifier.weight(1f)) {
                        onChangeWarmFilter(0.38f)
                    }
                }
            }
        }

        // Interface scale (buttons & menus size)
        item {
            SectionCard(title = "Размер кнопок и меню") {
                Text(
                    text = "Увеличивает надписи на всех кнопках и в библиотеке.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UiScaleMode.entries.forEach { mode ->
                        val selected = settings.uiScaleMode == mode
                        if (selected) {
                            Button(
                                onClick = { onSelectUiScale(mode) },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text(mode.title, maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onSelectUiScale(mode) },
                                shape = RoundedCornerShape(tokens.buttonCornerRadius),
                                border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                            ) {
                                Text(mode.title, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Book text size & line spacing
        item {
            SectionCard(title = "Размер букв и отступы в книге") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(
                        onClick = { onChangeFontSize(settings.fontSizeSp - 2f) },
                        shape = RoundedCornerShape(tokens.buttonCornerRadius),
                        modifier = Modifier.heightIn(min = 52.dp)
                    ) {
                        Text("А− Меньше", fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "${settings.fontSizeSp.roundToInt()} пт",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Button(
                        onClick = { onChangeFontSize(settings.fontSizeSp + 2f) },
                        shape = RoundedCornerShape(tokens.buttonCornerRadius),
                        modifier = Modifier.heightIn(min = 52.dp)
                    ) {
                        Text("А+ Крупнее", fontWeight = FontWeight.Bold)
                    }
                }
                Slider(
                    value = settings.fontSizeSp,
                    onValueChange = onChangeFontSize,
                    valueRange = 16f..40f
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Расстояние между строками",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickFilterChip("Обычное", settings.lineHeightMultiplier < 1.45f, Modifier.weight(1f)) {
                        onChangeLineHeight(1.35f)
                    }
                    QuickFilterChip("Свободное", settings.lineHeightMultiplier in 1.45f..1.75f, Modifier.weight(1f)) {
                        onChangeLineHeight(1.6f)
                    }
                    QuickFilterChip("Широкое", settings.lineHeightMultiplier > 1.75f, Modifier.weight(1f)) {
                        onChangeLineHeight(1.9f)
                    }
                }
            }
        }

        // Font style selector
        item {
            SectionCard(title = "Шрифт текста книги") {
                ReaderFontStyle.entries.forEach { font ->
                    val selected = settings.fontStyle == font
                    Surface(
                        onClick = { onSelectFontStyle(font) },
                        shape = RoundedCornerShape(tokens.buttonCornerRadius),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            width = if (selected) 2.dp else tokens.cardBorderWidth,
                            color = if (selected) MaterialTheme.colorScheme.primary else tokens.cardBorderColor
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = font.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontFamily = font.toComposeFontFamily(),
                                    fontWeight = if (font == ReaderFontStyle.BOLD_EASY) FontWeight.Bold else FontWeight.SemiBold
                                )
                                Text(
                                    text = font.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Выбрано",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Ergonomics & senior usability toggles
        item {
            SectionCard(title = "Удобство при чтении") {
                SettingToggleRow(
                    title = "Всегда показывать кнопки «Назад / Вперёд»",
                    subtitle = "Крупные кнопки перелистывания не будут прятаться во время чтения",
                    checked = settings.alwaysShowPageButtons,
                    onCheckedChange = onToggleAlwaysShowPageButtons
                )
                SettingToggleRow(
                    title = "Не гасить экран во время чтения",
                    subtitle = "Экран останется включённым, пока открыта книга",
                    checked = settings.keepScreenOn,
                    onCheckedChange = onToggleKeepScreenOn
                )
                SettingToggleRow(
                    title = "Листать кнопками громкости",
                    subtitle = "Удобно перелистывать страницы боковыми клавишами телефона",
                    checked = settings.volumeKeysPaging,
                    onCheckedChange = onToggleVolumeKeysPaging
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun LiveReadingPreviewCard(settings: ReaderSettings) {
    val tokens = LocalComfortTokens.current
    Card(
        shape = RoundedCornerShape(tokens.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = tokens.readerBackground),
        border = BorderStroke(
            width = if (tokens.cardBorderWidth > 1.dp) tokens.cardBorderWidth else 1.5.dp,
            color = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "ПРИМЕР ТЕКСТА КНИГИ",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Мороз и солнце; день чудесный! Ещё ты дремлешь, друг прелестный — пора, красавица, проснись…",
                color = tokens.readerText,
                fontSize = settings.fontSizeSp.sp,
                lineHeight = (settings.fontSizeSp * settings.lineHeightMultiplier).sp,
                fontFamily = settings.fontStyle.toComposeFontFamily(),
                fontWeight = settings.fontStyle.toComposeFontWeight()
            )
        }
    }
}

@Composable
private fun ComfortStyleOptionCard(
    style: EyeComfortStyle,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val activeTokens = LocalComfortTokens.current
    val preview = comfortTokensFor(style)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(activeTokens.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else activeTokens.cardBorderWidth,
            color = if (isSelected) MaterialTheme.colorScheme.primary else activeTokens.cardBorderColor
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Color swatch miniature showing real page colors
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = preview.previewSwatchBg,
                border = BorderStroke(1.5.dp, preview.previewSwatchAccent),
                modifier = Modifier.size(58.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Аа",
                            color = preview.previewSwatchText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .padding(top = 3.dp)
                                .width(26.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(preview.previewSwatchAccent)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = style.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = style.badge,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = style.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Выбрано",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Composable
private fun QuickFilterChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalComfortTokens.current
    if (selected) {
        FilledTonalButton(
            onClick = onClick,
            shape = RoundedCornerShape(tokens.buttonCornerRadius),
            modifier = modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
        ) {
            Text(label, maxLines = 1, fontWeight = FontWeight.Bold)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(tokens.buttonCornerRadius),
            border = BorderStroke(tokens.cardBorderWidth, tokens.cardBorderColor),
            modifier = modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
        ) {
            Text(label, maxLines = 1)
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

fun ReaderFontStyle.toComposeFontFamily(): FontFamily = when (this) {
    ReaderFontStyle.SANS_CLEAR -> FontFamily.SansSerif
    ReaderFontStyle.SERIF_BOOK -> FontFamily.Serif
    ReaderFontStyle.BOLD_EASY -> FontFamily.SansSerif
}

fun ReaderFontStyle.toComposeFontWeight(): FontWeight = when (this) {
    ReaderFontStyle.SANS_CLEAR -> FontWeight.Normal
    ReaderFontStyle.SERIF_BOOK -> FontWeight.Normal
    ReaderFontStyle.BOLD_EASY -> FontWeight.Medium
}
