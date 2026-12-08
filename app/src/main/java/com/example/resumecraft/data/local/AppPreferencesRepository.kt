package com.example.resumecraft.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.resumecraft.domain.model.PdfFontScale
import com.example.resumecraft.domain.model.ResumeStyleOptions
import com.example.resumecraft.domain.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "my_resume_settings"
)

data class UserSettings(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val personalizedAdsConsent: Boolean = false,
    val githubOwnerOverride: String = "",
    val githubRepoOverride: String = "",
    val pdfAccentHexOverride: String = "",
    val pdfFontScale: PdfFontScale = PdfFontScale.STANDARD,
    val pdfShowSectionDividers: Boolean = true,
    val pdfUseSkillChips: Boolean = true
) {
    val effectiveGithubOwner: String
        get() = githubOwnerOverride.trim().ifBlank { BuildConfig.GITHUB_OWNER }

    val effectiveGithubRepo: String
        get() = githubRepoOverride.trim().ifBlank { BuildConfig.GITHUB_REPO }

    val hasCustomGithubRepo: Boolean
        get() = githubOwnerOverride.isNotBlank() && githubRepoOverride.isNotBlank()

    val styleOptions: ResumeStyleOptions
        get() = ResumeStyleOptions(
            accentHexOverride = pdfAccentHexOverride.trim().ifBlank { null },
            fontScale = pdfFontScale,
            showDividers = pdfShowSectionDividers,
            useSkillChips = pdfUseSkillChips
        )
}

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PERSONALIZED_ADS = booleanPreferencesKey("personalized_ads_consent")
        val GITHUB_OWNER_OVERRIDE = stringPreferencesKey("github_owner_override")
        val GITHUB_REPO_OVERRIDE = stringPreferencesKey("github_repo_override")
        val PDF_ACCENT_HEX_OVERRIDE = stringPreferencesKey("pdf_accent_hex_override")
        val PDF_FONT_SCALE = stringPreferencesKey("pdf_font_scale")
        val PDF_SHOW_DIVIDERS = booleanPreferencesKey("pdf_show_dividers")
        val PDF_USE_SKILL_CHIPS = booleanPreferencesKey("pdf_use_skill_chips")
    }

    val settingsFlow: Flow<UserSettings> = context.appSettingsDataStore.data.map { prefs ->
        UserSettings(
            themePreference = ThemePreference.fromRaw(prefs[Keys.THEME_MODE]),
            personalizedAdsConsent = prefs[Keys.PERSONALIZED_ADS] ?: false,
            githubOwnerOverride = prefs[Keys.GITHUB_OWNER_OVERRIDE] ?: "",
            githubRepoOverride = prefs[Keys.GITHUB_REPO_OVERRIDE] ?: "",
            pdfAccentHexOverride = prefs[Keys.PDF_ACCENT_HEX_OVERRIDE] ?: "",
            pdfFontScale = PdfFontScale.fromRaw(prefs[Keys.PDF_FONT_SCALE]),
            pdfShowSectionDividers = prefs[Keys.PDF_SHOW_DIVIDERS] ?: true,
            pdfUseSkillChips = prefs[Keys.PDF_USE_SKILL_CHIPS] ?: true
        )
    }

    suspend fun setThemePreference(mode: ThemePreference) {
        context.appSettingsDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setPersonalizedAdsConsent(granted: Boolean) {
        context.appSettingsDataStore.edit { it[Keys.PERSONALIZED_ADS] = granted }
    }

    suspend fun setGitHubRepoOverride(owner: String, repo: String) {
        context.appSettingsDataStore.edit {
            it[Keys.GITHUB_OWNER_OVERRIDE] = owner.trim()
            it[Keys.GITHUB_REPO_OVERRIDE] = repo.trim()
        }
    }

    suspend fun clearGitHubRepoOverride() {
        context.appSettingsDataStore.edit {
            it.remove(Keys.GITHUB_OWNER_OVERRIDE)
            it.remove(Keys.GITHUB_REPO_OVERRIDE)
        }
    }

    suspend fun setPdfAccentOverride(hex: String) {
        context.appSettingsDataStore.edit {
            if (hex.isBlank()) {
                it.remove(Keys.PDF_ACCENT_HEX_OVERRIDE)
            } else {
                it[Keys.PDF_ACCENT_HEX_OVERRIDE] = hex.trim()
            }
        }
    }

    suspend fun setPdfFontScale(scale: PdfFontScale) {
        context.appSettingsDataStore.edit { it[Keys.PDF_FONT_SCALE] = scale.name }
    }

    suspend fun setPdfShowDividers(show: Boolean) {
        context.appSettingsDataStore.edit { it[Keys.PDF_SHOW_DIVIDERS] = show }
    }

    suspend fun setPdfUseSkillChips(useChips: Boolean) {
        context.appSettingsDataStore.edit { it[Keys.PDF_USE_SKILL_CHIPS] = useChips }
    }
}
