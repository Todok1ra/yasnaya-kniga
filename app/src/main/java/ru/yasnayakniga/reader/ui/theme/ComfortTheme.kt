package ru.yasnayakniga.reader.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.yasnayakniga.reader.data.preferences.EyeComfortStyle
import ru.yasnayakniga.reader.data.preferences.ReaderSettings
import ru.yasnayakniga.reader.data.preferences.UiScaleMode

data class ComfortTokens(
    val style: EyeComfortStyle,
    val isDark: Boolean,
    val readerBackground: Color,
    val readerText: Color,
    val readerSecondaryText: Color,
    val ttsHighlight: Color,
    val cardBorderColor: Color,
    val cardBorderWidth: Dp,
    val cardCornerRadius: Dp,
    val buttonCornerRadius: Dp,
    val previewSwatchBg: Color,
    val previewSwatchText: Color,
    val previewSwatchAccent: Color
)

val LocalComfortTokens = staticCompositionLocalOf {
    comfortTokensFor(EyeComfortStyle.WARM_PAPER)
}

fun comfortTokensFor(style: EyeComfortStyle): ComfortTokens = when (style) {
    EyeComfortStyle.WARM_PAPER -> ComfortTokens(
        style = style,
        isDark = false,
        readerBackground = Color(0xFFF7F1E3),
        readerText = Color(0xFF2B2118),
        readerSecondaryText = Color(0xFF635344),
        ttsHighlight = Color(0xFFE7D7B4),
        cardBorderColor = Color(0xFFD9CCB3),
        cardBorderWidth = 1.dp,
        cardCornerRadius = 20.dp,
        buttonCornerRadius = 16.dp,
        previewSwatchBg = Color(0xFFF7F1E3),
        previewSwatchText = Color(0xFF2B2118),
        previewSwatchAccent = Color(0xFF2E6B5E)
    )
    EyeComfortStyle.EYE_GUARD -> ComfortTokens(
        style = style,
        isDark = false,
        readerBackground = Color(0xFFF3E2BE),
        readerText = Color(0xFF332515),
        readerSecondaryText = Color(0xFF6B5438),
        ttsHighlight = Color(0xFFE2C38B),
        cardBorderColor = Color(0xFFD4B98A),
        cardBorderWidth = 1.dp,
        cardCornerRadius = 22.dp,
        buttonCornerRadius = 18.dp,
        previewSwatchBg = Color(0xFFF3E2BE),
        previewSwatchText = Color(0xFF332515),
        previewSwatchAccent = Color(0xFF8C5319)
    )
    EyeComfortStyle.CLEAR_DAY -> ComfortTokens(
        style = style,
        isDark = false,
        readerBackground = Color(0xFFFAFCFF),
        readerText = Color(0xFF1A222E),
        readerSecondaryText = Color(0xFF526074),
        ttsHighlight = Color(0xFFD5E6FA),
        cardBorderColor = Color(0xFFD5DFEC),
        cardBorderWidth = 1.dp,
        cardCornerRadius = 18.dp,
        buttonCornerRadius = 16.dp,
        previewSwatchBg = Color(0xFFFAFCFF),
        previewSwatchText = Color(0xFF1A222E),
        previewSwatchAccent = Color(0xFF1E5AA8)
    )
    EyeComfortStyle.HIGH_CONTRAST -> ComfortTokens(
        style = style,
        isDark = false,
        readerBackground = Color(0xFFFFFFFF),
        readerText = Color(0xFF000000),
        readerSecondaryText = Color(0xFF222222),
        ttsHighlight = Color(0xFFFFEB7A),
        cardBorderColor = Color(0xFF111111),
        cardBorderWidth = 2.5.dp,
        cardCornerRadius = 14.dp,
        buttonCornerRadius = 12.dp,
        previewSwatchBg = Color(0xFFFFFFFF),
        previewSwatchText = Color(0xFF000000),
        previewSwatchAccent = Color(0xFF003A8C)
    )
    EyeComfortStyle.NIGHT_CALM -> ComfortTokens(
        style = style,
        isDark = true,
        readerBackground = Color(0xFF121417),
        readerText = Color(0xFFE9E2D4),
        readerSecondaryText = Color(0xFFAFA696),
        ttsHighlight = Color(0xFF2A3B36),
        cardBorderColor = Color(0xFF2E333B),
        cardBorderWidth = 1.dp,
        cardCornerRadius = 20.dp,
        buttonCornerRadius = 16.dp,
        previewSwatchBg = Color(0xFF121417),
        previewSwatchText = Color(0xFFE9E2D4),
        previewSwatchAccent = Color(0xFF7BC4B1)
    )
}

fun colorSchemeFor(style: EyeComfortStyle): ColorScheme = when (style) {
    EyeComfortStyle.WARM_PAPER -> lightColorScheme(
        primary = Color(0xFF2E6B5E),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD5EBE4),
        onPrimaryContainer = Color(0xFF10352D),
        secondary = Color(0xFF9E5A36),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFF5DFD2),
        onSecondaryContainer = Color(0xFF43200E),
        background = Color(0xFFF7F1E3),
        onBackground = Color(0xFF2B2118),
        surface = Color(0xFFFBF7EE),
        onSurface = Color(0xFF2B2118),
        surfaceVariant = Color(0xFFEDE4D0),
        onSurfaceVariant = Color(0xFF5A4B3C),
        outline = Color(0xFFCBBCA2),
        error = Color(0xFFB3382E),
        onError = Color(0xFFFFFFFF)
    )
    EyeComfortStyle.EYE_GUARD -> lightColorScheme(
        primary = Color(0xFF8C5319),
        onPrimary = Color(0xFFFFFAF0),
        primaryContainer = Color(0xFFEED3A8),
        onPrimaryContainer = Color(0xFF3A2006),
        secondary = Color(0xFF5E6E3B),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE3E8C8),
        onSecondaryContainer = Color(0xFF283113),
        background = Color(0xFFF3E2BE),
        onBackground = Color(0xFF332515),
        surface = Color(0xFFF7E9CC),
        onSurface = Color(0xFF332515),
        surfaceVariant = Color(0xFFE7D1A4),
        onSurfaceVariant = Color(0xFF5F492E),
        outline = Color(0xFFC5A875),
        error = Color(0xFFA83823),
        onError = Color(0xFFFFFFFF)
    )
    EyeComfortStyle.CLEAR_DAY -> lightColorScheme(
        primary = Color(0xFF1E5AA8),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD8E7FB),
        onPrimaryContainer = Color(0xFF0A2A56),
        secondary = Color(0xFF2D766B),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD6EFEA),
        onSecondaryContainer = Color(0xFF0F3530),
        background = Color(0xFFF3F6FA),
        onBackground = Color(0xFF18202C),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF18202C),
        surfaceVariant = Color(0xFFE6ECF4),
        onSurfaceVariant = Color(0xFF4A576A),
        outline = Color(0xFFBFCBD9),
        error = Color(0xFFC62828),
        onError = Color(0xFFFFFFFF)
    )
    EyeComfortStyle.HIGH_CONTRAST -> lightColorScheme(
        primary = Color(0xFF003A8C),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD6E4FF),
        onPrimaryContainer = Color(0xFF000000),
        secondary = Color(0xFF000000),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFFF099),
        onSecondaryContainer = Color(0xFF000000),
        background = Color(0xFFFFFFFF),
        onBackground = Color(0xFF000000),
        surface = Color(0xFFFFFFFF),
        onSurface = Color(0xFF000000),
        surfaceVariant = Color(0xFFF2F2F2),
        onSurfaceVariant = Color(0xFF111111),
        outline = Color(0xFF000000),
        error = Color(0xFFA60000),
        onError = Color(0xFFFFFFFF)
    )
    EyeComfortStyle.NIGHT_CALM -> darkColorScheme(
        primary = Color(0xFF7BC4B1),
        onPrimary = Color(0xFF0B2922),
        primaryContainer = Color(0xFF20453C),
        onPrimaryContainer = Color(0xFFD6F3EB),
        secondary = Color(0xFFD9AE76),
        onSecondary = Color(0xFF2F1E09),
        secondaryContainer = Color(0xFF42321E),
        onSecondaryContainer = Color(0xFFF6DFC0),
        background = Color(0xFF121417),
        onBackground = Color(0xFFE9E2D4),
        surface = Color(0xFF1B1E23),
        onSurface = Color(0xFFE9E2D4),
        surfaceVariant = Color(0xFF262A31),
        onSurfaceVariant = Color(0xFFC2B9A8),
        outline = Color(0xFF454B56),
        error = Color(0xFFEF8B82),
        onError = Color(0xFF3E0A07)
    )
}

fun scaledTypography(scaleMode: UiScaleMode, highContrast: Boolean): Typography {
    val m = scaleMode.multiplier
    val bodyWeight = if (highContrast) FontWeight.Medium else FontWeight.Normal
    val titleWeight = if (highContrast) FontWeight.Bold else FontWeight.SemiBold

    return Typography(
        headlineMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = (26f * m).sp,
            lineHeight = (33f * m).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Bold,
            fontSize = (22f * m).sp,
            lineHeight = (29f * m).sp
        ),
        titleLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = titleWeight,
            fontSize = (20f * m).sp,
            lineHeight = (27f * m).sp
        ),
        titleMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = titleWeight,
            fontSize = (18f * m).sp,
            lineHeight = (24f * m).sp
        ),
        titleSmall = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = titleWeight,
            fontSize = (16f * m).sp,
            lineHeight = (22f * m).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = bodyWeight,
            fontSize = (17f * m).sp,
            lineHeight = (24f * m).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = bodyWeight,
            fontSize = (15f * m).sp,
            lineHeight = (22f * m).sp
        ),
        labelLarge = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.SemiBold,
            fontSize = (16f * m).sp,
            lineHeight = (21f * m).sp
        ),
        labelMedium = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontWeight = FontWeight.Medium,
            fontSize = (14f * m).sp,
            lineHeight = (19f * m).sp
        )
    )
}

@Composable
fun YasnayaKnigaTheme(
    settings: ReaderSettings,
    content: @Composable () -> Unit
) {
    val tokens = comfortTokensFor(settings.comfortStyle)
    val colorScheme = colorSchemeFor(settings.comfortStyle)
    val typography = scaledTypography(
        scaleMode = settings.uiScaleMode,
        highContrast = settings.comfortStyle == EyeComfortStyle.HIGH_CONTRAST
    )

    CompositionLocalProvider(LocalComfortTokens provides tokens) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
                // Gentle warm amber blue-light filter overlay across the whole app (including PDFs)
                if (settings.warmEyeFilterStrength > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFFFF9800).copy(alpha = settings.warmEyeFilterStrength * 0.42f))
                    )
                }
            }
        }
    }
}
