package ru.yasnayakniga.reader.data.online

enum class OnlineLibrarySource(
    val displayName: String,
    val shortName: String,
    val description: String,
    val host: String
) {
    WIKISOURCE(
        displayName = "Русская Викитека",
        shortName = "Викитека",
        description = "Десятки тысяч произведений русской и мировой классики (общественное достояние)",
        host = "ru.wikisource.org"
    ),
    ILIBRARY(
        displayName = "Библиотека А. Комарова",
        shortName = "iLibrary",
        description = "Проверенная русская классика: Пушкин, Чехов, Толстой, Достоевский, Гоголь и др.",
        host = "ilibrary.ru"
    ),
    AZ_LIB_RU(
        displayName = "Библиотека Мошкова",
        shortName = "Lib.ru",
        description = "Крупнейшее собрание русской и зарубежной классики (az.lib.ru)",
        host = "az.lib.ru"
    ),
    GUTENBERG(
        displayName = "Проект «Гутенберг»",
        shortName = "Гутенберг",
        description = "Мировая открытая библиотека в форматах EPUB и TXT",
        host = "gutenberg.org"
    ),
    OPDS_CUSTOM(
        displayName = "Мои OPDS-библиотеки",
        shortName = "OPDS",
        description = "Ваши добавленные OPDS-каталоги (Calibre и любые внешние библиотеки)",
        host = "opds"
    )
}

data class OnlineBookItem(
    val id: String,
    val title: String,
    val author: String,
    val source: OnlineLibrarySource,
    val formatLabel: String,
    val description: String = "",
    val downloadUrl: String,
    val coverUrl: String? = null,
    val pageId: Long? = null,
    val customSourceName: String? = null
) {
    val sourceBadge: String
        get() = customSourceName ?: source.shortName
}

data class OnlineSearchResponse(
    val items: List<OnlineBookItem>,
    val sourceErrors: Map<String, String> = emptyMap()
)
