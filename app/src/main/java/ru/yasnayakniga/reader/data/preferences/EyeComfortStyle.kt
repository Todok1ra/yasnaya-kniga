package ru.yasnayakniga.reader.data.preferences

/**
 * 5 visual comfort & interface design styles tailored for senior readability and eye health.
 */
enum class EyeComfortStyle(
    val title: String,
    val subtitle: String,
    val badge: String,
    val defaultWarmFilter: Float
) {
    WARM_PAPER(
        title = "Тёплая бумага",
        subtitle = "Мягкий кремовый оттенок, как у бумажной книги — без резкого блеска",
        badge = "Рекомендуется",
        defaultWarmFilter = 0.08f
    ),
    EYE_GUARD(
        title = "Защита глаз",
        subtitle = "Тёплый янтарный дизайн со снижением синего света для вечернего чтения",
        badge = "Меньше синего",
        defaultWarmFilter = 0.22f
    ),
    CLEAR_DAY(
        title = "Ясный день",
        subtitle = "Современный свежий светлый интерфейс для чтения при ярком свете",
        badge = "Дневной",
        defaultWarmFilter = 0.0f
    ),
    HIGH_CONTRAST(
        title = "Высокий контраст",
        subtitle = "Максимально чёткие буквы, усиленные рамки кнопок и увеличенная разборчивость",
        badge = "Макс. чёткость",
        defaultWarmFilter = 0.0f
    ),
    NIGHT_CALM(
        title = "Ночной покой",
        subtitle = "Спокойный тёмный экран с мягкими буквами — не слепит перед сном",
        badge = "Для темноты",
        defaultWarmFilter = 0.05f
    );

    companion object {
        fun fromName(name: String?): EyeComfortStyle {
            return entries.firstOrNull { it.name == name } ?: WARM_PAPER
        }
    }
}

enum class UiScaleMode(
    val title: String,
    val multiplier: Float
) {
    NORMAL("Обычный", 1.0f),
    LARGE("Крупный", 1.15f),
    EXTRA_LARGE("Очень крупный", 1.32f);

    companion object {
        fun fromName(name: String?): UiScaleMode {
            return entries.firstOrNull { it.name == name } ?: LARGE
        }
    }
}

enum class ReaderFontStyle(
    val title: String,
    val description: String
) {
    SANS_CLEAR("Чёткий без засечек", "Ровные буквы — легче читать с экрана"),
    SERIF_BOOK("Книжный классический", "Привычный шрифт, как в бумажных книгах"),
    BOLD_EASY("Полужирный крупный", "Утолщённые линии для ослабленного зрения");

    companion object {
        fun fromName(name: String?): ReaderFontStyle {
            return entries.firstOrNull { it.name == name } ?: SANS_CLEAR
        }
    }
}

data class ReaderSettings(
    val comfortStyle: EyeComfortStyle = EyeComfortStyle.WARM_PAPER,
    val uiScaleMode: UiScaleMode = UiScaleMode.LARGE,
    val fontStyle: ReaderFontStyle = ReaderFontStyle.SANS_CLEAR,
    val fontSizeSp: Float = 24f,
    val lineHeightMultiplier: Float = 1.6f,
    val horizontalPaddingDp: Int = 20,
    val warmEyeFilterStrength: Float = 0.08f,
    val alwaysShowPageButtons: Boolean = true,
    val keepScreenOn: Boolean = true,
    val volumeKeysPaging: Boolean = true,
    val ttsSpeed: Float = 0.9f
)
