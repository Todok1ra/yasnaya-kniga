package ru.yasnayakniga.reader

import android.app.Application
import ru.yasnayakniga.reader.data.db.AppDatabase
import ru.yasnayakniga.reader.data.online.OnlineCatalogRepository
import ru.yasnayakniga.reader.data.preferences.SettingsRepository
import ru.yasnayakniga.reader.data.repository.LibraryRepository

class YasnayaKnigaApp : Application() {

    lateinit var database: AppDatabase
        private set

    lateinit var libraryRepository: LibraryRepository
        private set

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var onlineCatalogRepository: OnlineCatalogRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getInstance(this)
        libraryRepository = LibraryRepository(
            context = this,
            bookDao = database.bookDao(),
            bookmarkDao = database.bookmarkDao()
        )
        settingsRepository = SettingsRepository(this)
        onlineCatalogRepository = OnlineCatalogRepository(
            libraryRepository = libraryRepository,
            opdsCatalogDao = database.opdsCatalogDao()
        )
    }
}
