package ru.yasnayakniga.reader.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "yasnaya_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val COMFORT_STYLE = stringPreferencesKey("comfort_style")
        val UI_SCALE = stringPreferencesKey("ui_scale")
        val FONT_STYLE = stringPreferencesKey("font_style")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val LINE_HEIGHT = floatPreferencesKey("line_height")
        val HORIZONTAL_PADDING = intPreferencesKey("horizontal_padding")
        val WARM_FILTER = floatPreferencesKey("warm_filter")
        val ALWAYS_SHOW_PAGE_BUTTONS = booleanPreferencesKey("always_show_page_buttons")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val VOLUME_KEYS_PAGING = booleanPreferencesKey("volume_keys_paging")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
    }

    val settingsFlow: Flow<ReaderSettings> = context.settingsDataStore.data.map { prefs ->
        val style = EyeComfortStyle.fromName(prefs[Keys.COMFORT_STYLE])
        ReaderSettings(
            comfortStyle = style,
            uiScaleMode = UiScaleMode.fromName(prefs[Keys.UI_SCALE]),
            fontStyle = ReaderFontStyle.fromName(prefs[Keys.FONT_STYLE]),
            fontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 24f).coerceIn(16f, 40f),
            lineHeightMultiplier = (prefs[Keys.LINE_HEIGHT] ?: 1.6f).coerceIn(1.25f, 2.2f),
            horizontalPaddingDp = (prefs[Keys.HORIZONTAL_PADDING] ?: 20).coerceIn(12, 36),
            warmEyeFilterStrength = (prefs[Keys.WARM_FILTER] ?: style.defaultWarmFilter).coerceIn(0f, 0.45f),
            alwaysShowPageButtons = prefs[Keys.ALWAYS_SHOW_PAGE_BUTTONS] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            volumeKeysPaging = prefs[Keys.VOLUME_KEYS_PAGING] ?: true,
            ttsSpeed = (prefs[Keys.TTS_SPEED] ?: 0.9f).coerceIn(0.6f, 1.4f)
        )
    }

    suspend fun setComfortStyle(style: EyeComfortStyle) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.COMFORT_STYLE] = style.name
            prefs[Keys.WARM_FILTER] = style.defaultWarmFilter
        }
    }

    suspend fun setUiScaleMode(mode: UiScaleMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.UI_SCALE] = mode.name
        }
    }

    suspend fun setFontStyle(fontStyle: ReaderFontStyle) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.FONT_STYLE] = fontStyle.name
        }
    }

    suspend fun setFontSizeSp(size: Float) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.FONT_SIZE_SP] = size.coerceIn(16f, 40f)
        }
    }

    suspend fun setLineHeightMultiplier(multiplier: Float) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LINE_HEIGHT] = multiplier.coerceIn(1.25f, 2.2f)
        }
    }

    suspend fun setWarmEyeFilterStrength(strength: Float) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WARM_FILTER] = strength.coerceIn(0f, 0.45f)
        }
    }

    suspend fun setAlwaysShowPageButtons(alwaysShow: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ALWAYS_SHOW_PAGE_BUTTONS] = alwaysShow
        }
    }

    suspend fun setKeepScreenOn(keepOn: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.KEEP_SCREEN_ON] = keepOn
        }
    }

    suspend fun setVolumeKeysPaging(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.VOLUME_KEYS_PAGING] = enabled
        }
    }

    suspend fun setTtsSpeed(speed: Float) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TTS_SPEED] = speed.coerceIn(0.6f, 1.4f)
        }
    }
}
