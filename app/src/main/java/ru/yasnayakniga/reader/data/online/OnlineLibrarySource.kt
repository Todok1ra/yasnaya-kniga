package ru.yasnayakniga.reader.data.online

enum class OnlineLibrarySource(
    val displayName: String,
    val shortName: String,
    val description: String,
    val host: String
) {
    LIB_RU_MAIN(
        displayName = "Библиотека Мошкова (вся)",
        shortName = "Lib.ru",
        description = "Десятки тысяч бесплатных книг: проза XX века, детективы, фантастика, зарубежные авторы, мемуары, сказки",
        host = "lib.ru"
    ),
    WIKISOURCE(
        displayName = "Русская Викитека",
        shortName = "Викитека",
        description = "Бесплатная русская и мировая классика в общественном достоянии",
        host = "ru.wikisource.org"
    ),
    ILIBRARY(
        displayName = "Классика iLibrary",
        shortName = "iLibrary",
        description = "Проверенная русская классика: Пушкин, Чехов, Толстой, Достоевский, Гоголь и др.",
        host = "ilibrary.ru"
    ),
    ARCHIVE_ORG(
        displayName = "Интернет-Архив",
        shortName = "Архив",
        description = "Свободные бесплатные книги на русском и других языках в EPUB, TXT и PDF",
        host = "archive.org"
    ),
    AZ_LIB_RU(
        displayName = "Классика Мошкова",
        shortName = "Az.Lib.ru",
        description = "Собрание русской и зарубежной классики (az.lib.ru)",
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
    val customSourceName: String? = null,
    val rawSourceTitle: String? = null
) {
    val sourceBadge: String
        get() = customSourceName ?: source.shortName
}

data class OnlineSearchResponse(
    val items: List<OnlineBookItem>,
    val sourceErrors: Map<String, String> = emptyMap()
)
