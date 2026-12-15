package ru.yasnayakniga.reader.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.SharedFlow
import ru.yasnayakniga.reader.ui.screens.appearance.AppearanceScreen
import ru.yasnayakniga.reader.ui.screens.help.HelpScreen
import ru.yasnayakniga.reader.ui.screens.library.LibraryScreen
import ru.yasnayakniga.reader.ui.screens.online.OnlineLibraryScreen
import ru.yasnayakniga.reader.ui.screens.reader.ReaderScreen
import ru.yasnayakniga.reader.ui.screens.reader.VolumePageDirection

private enum class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    LIBRARY("library", "Книги", Icons.Rounded.AutoStories),
    ONLINE("online", "Интернет", Icons.Rounded.CloudDownload),
    APPEARANCE("appearance", "Вид", Icons.Rounded.Palette),
    HELP("help", "Помощь", Icons.AutoMirrored.Rounded.HelpOutline)
}

@Composable
fun YasnayaKnigaRoot(
    viewModel: MainViewModel,
    incomingUri: Uri?,
    onIncomingUriHandled: () -> Unit,
    volumeKeyEvents: SharedFlow<VolumePageDirection>,
    onReaderActiveChanged: (Boolean) -> Unit
) {
    val navController = rememberNavController()
    val books by viewModel.books.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val onlineState by viewModel.onlineState.collectAsState()
    val opdsCatalogs by viewModel.opdsCatalogs.collectAsState()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: MainTab.LIBRARY.route
    val isReaderRoute = currentRoute.startsWith("reader/")

    LaunchedEffect(isReaderRoute) {
        onReaderActiveChanged(isReaderRoute)
    }

    // Handle files opened from external file manager / messengers
    LaunchedEffect(incomingUri) {
        val uri = incomingUri ?: return@LaunchedEffect
        onIncomingUriHandled()
        viewModel.importBook(uri) { bookId ->
            navController.navigate("reader/$bookId")
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importBook(uri)
        }
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            viewModel.importBooksFromFolder(treeUri)
        }
    }

    fun navigateToTab(tab: MainTab) {
        if (currentRoute != tab.route) {
            navController.navigate(tab.route) {
                popUpTo(MainTab.LIBRARY.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val showBottomBar = !isReaderRoute

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    modifier = Modifier.size(26.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (showBottomBar) innerPadding else PaddingValues(0.dp))
        ) {
            NavHost(
                navController = navController,
                startDestination = MainTab.LIBRARY.route
            ) {
                composable(MainTab.LIBRARY.route) {
                    LibraryScreen(
                        books = books,
                        currentComfortStyle = settings.comfortStyle,
                        statusMessage = statusMessage,
                        onDismissStatus = { viewModel.clearStatusMessage() },
                        onOpenBook = { bookId -> navController.navigate("reader/$bookId") },
                        onImportBookClick = {
                            documentPicker.launch(arrayOf("*/*"))
                        },
                        onOpenOnlineSearchClick = { navigateToTab(MainTab.ONLINE) },
                        onDeleteBook = { book -> viewModel.deleteBook(book) },
                        onOpenAppearanceClick = { navigateToTab(MainTab.APPEARANCE) }
                    )
                }

                composable(MainTab.ONLINE.route) {
                    OnlineLibraryScreen(
                        state = onlineState,
                        opdsCatalogs = opdsCatalogs,
                        onQueryChange = viewModel::updateOnlineQuery,
                        onSelectSource = viewModel::selectOnlineSource,
                        onSearchSubmit = viewModel::searchOnline,
                        onCancelSearch = viewModel::cancelOnlineSearch,
                        onQuickAuthorClick = viewModel::quickSearchAuthor,
                        onSelectGenre = viewModel::selectFreeGenre,
                        onDownloadBook = viewModel::downloadOnlineBook,
                        onOpenDownloadedBook = { bookId -> navController.navigate("reader/$bookId") },
                        onDismissMessage = viewModel::clearOnlineMessage,
                        onAddOpdsCatalog = viewModel::addOpdsCatalog,
                        onDeleteOpdsCatalog = viewModel::deleteOpdsCatalog,
                        onDownloadByUrl = viewModel::downloadBookByDirectUrl,
                        onScanFolderClick = { folderPicker.launch(null) }
                    )
                }

                composable(MainTab.APPEARANCE.route) {
                    AppearanceScreen(
                        settings = settings,
                        onSelectComfortStyle = viewModel::setComfortStyle,
                        onSelectUiScale = viewModel::setUiScaleMode,
                        onSelectFontStyle = viewModel::setFontStyle,
                        onChangeFontSize = viewModel::setFontSizeSp,
                        onChangeLineHeight = viewModel::setLineHeight,
                        onChangeWarmFilter = viewModel::setWarmEyeFilter,
                        onToggleAlwaysShowPageButtons = viewModel::setAlwaysShowPageButtons,
                        onToggleKeepScreenOn = viewModel::setKeepScreenOn,
                        onToggleVolumeKeysPaging = viewModel::setVolumeKeysPaging
                    )
                }

                composable(MainTab.HELP.route) {
                    val guideBook = books.firstOrNull { it.title.contains("Добро пожаловать", ignoreCase = true) }
                        ?: books.firstOrNull()
                    HelpScreen(
                        guideBookId = guideBook?.id,
                        onOpenGuideBook = { bookId -> navController.navigate("reader/$bookId") },
                        onOpenOnlineSearch = { navigateToTab(MainTab.ONLINE) },
                        onOpenAppearance = { navigateToTab(MainTab.APPEARANCE) }
                    )
                }

                composable(
                    route = "reader/{bookId}",
                    arguments = listOf(navArgument("bookId") { type = NavType.LongType })
                ) { entry ->
                    val bookId = entry.arguments?.getLong("bookId") ?: return@composable
                    ReaderScreen(
                        bookId = bookId,
                        repository = viewModel.libraryRepository,
                        settings = settings,
                        volumeKeyEvents = volumeKeyEvents,
                        onBackToLibrary = { navController.popBackStack() },
                        onSelectComfortStyle = viewModel::setComfortStyle,
                        onChangeFontSize = viewModel::setFontSizeSp,
                        onChangeLineHeight = viewModel::setLineHeight,
                        onSelectFontStyle = viewModel::setFontStyle,
                        onChangeWarmFilter = viewModel::setWarmEyeFilter,
                        onChangeTtsSpeed = viewModel::setTtsSpeed
                    )
                }
            }
        }
    }
}
