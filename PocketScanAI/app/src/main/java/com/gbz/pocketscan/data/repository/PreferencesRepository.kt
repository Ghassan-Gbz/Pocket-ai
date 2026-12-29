package com.gbz.pocketscan.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gbz.pocketscan.domain.export.PdfPageSize
import com.gbz.pocketscan.domain.export.PdfQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode(val label: String) { SYSTEM("System"), DARK("Dark"), LIGHT("Light") }
enum class ViewMode { GRID, LIST }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val autoOcr: Boolean = true,
    val pdfQuality: PdfQuality = PdfQuality.BALANCED,
    val pdfPageSize: PdfPageSize = PdfPageSize.A4,
    val biometricEnabled: Boolean = true,
    val pinVerifier: String? = null,
    val viewMode: ViewMode = ViewMode.GRID,
    val sortOrder: SortOrder = SortOrder.NEWEST
) {
    val hasPin: Boolean get() = pinVerifier != null
}

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "pocketscan_settings")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val AUTO_OCR = booleanPreferencesKey("auto_ocr")
        val PDF_QUALITY = stringPreferencesKey("pdf_quality")
        val PDF_PAGE_SIZE = stringPreferencesKey("pdf_page_size")
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val PIN_VERIFIER = stringPreferencesKey("pin_verifier")
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val SORT = stringPreferencesKey("sort_order")
    }

    val settings: Flow<AppSettings> = context.settingsStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { p ->
            AppSettings(
                themeMode = p[Keys.THEME].toEnum(ThemeMode.DARK),
                autoOcr = p[Keys.AUTO_OCR] ?: true,
                pdfQuality = p[Keys.PDF_QUALITY].toEnum(PdfQuality.BALANCED),
                pdfPageSize = p[Keys.PDF_PAGE_SIZE].toEnum(PdfPageSize.A4),
                biometricEnabled = p[Keys.BIOMETRIC] ?: true,
                pinVerifier = p[Keys.PIN_VERIFIER],
                viewMode = p[Keys.VIEW_MODE].toEnum(ViewMode.GRID),
                sortOrder = p[Keys.SORT].toEnum(SortOrder.NEWEST)
            )
        }

    suspend fun settingsSnapshot(): AppSettings = settings.first()

    suspend fun setThemeMode(mode: ThemeMode) = edit { it[Keys.THEME] = mode.name }
    suspend fun setAutoOcr(enabled: Boolean) = edit { it[Keys.AUTO_OCR] = enabled }
    suspend fun setPdfQuality(q: PdfQuality) = edit { it[Keys.PDF_QUALITY] = q.name }
    suspend fun setPdfPageSize(s: PdfPageSize) = edit { it[Keys.PDF_PAGE_SIZE] = s.name }
    suspend fun setBiometricEnabled(enabled: Boolean) = edit { it[Keys.BIOMETRIC] = enabled }
    suspend fun setViewMode(mode: ViewMode) = edit { it[Keys.VIEW_MODE] = mode.name }
    suspend fun setSortOrder(order: SortOrder) = edit { it[Keys.SORT] = order.name }
    suspend fun setPinVerifier(verifier: String?) = edit {
        if (verifier == null) it.remove(Keys.PIN_VERIFIER) else it[Keys.PIN_VERIFIER] = verifier
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsStore.edit { block(it) }
    }

    private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
        this?.let { value -> enumValues<T>().firstOrNull { it.name == value } } ?: default
}
