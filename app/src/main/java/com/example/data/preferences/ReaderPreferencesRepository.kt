package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.readerDataStore: DataStore<Preferences> by preferencesDataStore(name = "reader_settings")

enum class ReaderPaperStyle(val label: String) {
    SYSTEM("Theo giao diện"),
    PAPER("Giấy kem"),
    SEPIA("Sepia dịu mắt"),
    DARK("Nền tối")
}

data class ReaderSettings(
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.0f,
    val preferredLocaleTag: String = "vi-VN",
    val autoAdvancePage: Boolean = true,
    val keepScreenOn: Boolean = true,
    val autoOcrWhenEmpty: Boolean = true,
    val readerPaperStyle: ReaderPaperStyle = ReaderPaperStyle.SYSTEM,
    val readerFontSizeSp: Float = 18f
)

class ReaderPreferencesRepository(private val context: Context) {

    private object Keys {
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val LOCALE_TAG = stringPreferencesKey("locale_tag")
        val AUTO_ADVANCE = booleanPreferencesKey("auto_advance")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val AUTO_OCR = booleanPreferencesKey("auto_ocr")
        val PAPER_STYLE = stringPreferencesKey("paper_style")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
    }

    val settingsFlow: Flow<ReaderSettings> = context.readerDataStore.data.map { prefs ->
        val styleName = prefs[Keys.PAPER_STYLE] ?: ReaderPaperStyle.SYSTEM.name
        val paperStyle = runCatching { ReaderPaperStyle.valueOf(styleName) }
            .getOrDefault(ReaderPaperStyle.SYSTEM)

        ReaderSettings(
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 2.0f),
            speechPitch = (prefs[Keys.SPEECH_PITCH] ?: 1.0f).coerceIn(0.7f, 1.4f),
            preferredLocaleTag = prefs[Keys.LOCALE_TAG] ?: "vi-VN",
            autoAdvancePage = prefs[Keys.AUTO_ADVANCE] ?: true,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            autoOcrWhenEmpty = prefs[Keys.AUTO_OCR] ?: true,
            readerPaperStyle = paperStyle,
            readerFontSizeSp = (prefs[Keys.FONT_SIZE_SP] ?: 18f).coerceIn(14f, 28f)
        )
    }

    suspend fun setSpeechRate(rate: Float) {
        context.readerDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 2.0f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        context.readerDataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    }

    suspend fun setLocaleTag(tag: String) {
        context.readerDataStore.edit { it[Keys.LOCALE_TAG] = tag }
    }

    suspend fun setAutoAdvancePage(enabled: Boolean) {
        context.readerDataStore.edit { it[Keys.AUTO_ADVANCE] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.readerDataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setAutoOcrWhenEmpty(enabled: Boolean) {
        context.readerDataStore.edit { it[Keys.AUTO_OCR] = enabled }
    }

    suspend fun setReaderPaperStyle(style: ReaderPaperStyle) {
        context.readerDataStore.edit { it[Keys.PAPER_STYLE] = style.name }
    }

    suspend fun setReaderFontSizeSp(sizeSp: Float) {
        context.readerDataStore.edit { it[Keys.FONT_SIZE_SP] = sizeSp.coerceIn(14f, 28f) }
    }
}
