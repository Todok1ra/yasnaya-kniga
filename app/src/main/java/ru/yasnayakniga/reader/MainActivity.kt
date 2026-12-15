package ru.yasnayakniga.reader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableSharedFlow
import ru.yasnayakniga.reader.ui.MainViewModel
import ru.yasnayakniga.reader.ui.YasnayaKnigaRoot
import ru.yasnayakniga.reader.ui.screens.reader.VolumePageDirection
import ru.yasnayakniga.reader.ui.theme.YasnayaKnigaTheme
import ru.yasnayakniga.reader.ui.theme.comfortTokensFor

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as YasnayaKnigaApp
        MainViewModel.Factory(
            app.libraryRepository,
            app.settingsRepository,
            app.onlineCatalogRepository
        )
    }

    private var pendingIncomingUri by mutableStateOf<Uri?>(null)
    private var isReaderActive: Boolean = false
    private val volumeKeyEvents = MutableSharedFlow<VolumePageDirection>(extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractIncomingUri(intent)

        setContent {
            val settings by viewModel.settings.collectAsState()
            val tokens = comfortTokensFor(settings.comfortStyle)

            LaunchedEffect(tokens.isDark) {
                val style = if (tokens.isDark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            YasnayaKnigaTheme(settings = settings) {
                YasnayaKnigaRoot(
                    viewModel = viewModel,
                    incomingUri = pendingIncomingUri,
                    onIncomingUriHandled = { pendingIncomingUri = null },
                    volumeKeyEvents = volumeKeyEvents,
                    onReaderActiveChanged = { active -> isReaderActive = active }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractIncomingUri(intent)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (isReaderActive && viewModel.settings.value.volumeKeysPaging) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    volumeKeyEvents.tryEmit(VolumePageDirection.NEXT)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    volumeKeyEvents.tryEmit(VolumePageDirection.PREVIOUS)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun extractIncomingUri(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            pendingIncomingUri = intent.data
        }
    }
}
