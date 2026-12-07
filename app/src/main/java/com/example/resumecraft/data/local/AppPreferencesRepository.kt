package com.example.resumecraft.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.resumecraft.domain.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "resumecraft_settings"
)

data class UserSettings(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val aiConsentGranted: Boolean = false,
    val personalizedAdsConsent: Boolean = false,
    val dailyAiCallsUsed: Int = 0,
    val dailyAiLimit: Int = DEFAULT_FREE_DAILY_AI_LIMIT,
    val bonusAiCredits: Int = 0,
    val customGithubOwner: String? = null,
    val customGithubRepo: String? = null
) {
    val effectiveGithubOwner: String
        get() = customGithubOwner?.takeIf { it.isNotBlank() } ?: BuildConfig.GITHUB_OWNER

    val effectiveGithubRepo: String
        get() = customGithubRepo?.takeIf { it.isNotBlank() } ?: BuildConfig.GITHUB_REPO

    val isUsingCustomGitHubRepo: Boolean
        get() = !customGithubOwner.isNullOrBlank() && !customGithubRepo.isNullOrBlank()

    companion object {
        const val DEFAULT_FREE_DAILY_AI_LIMIT = 15
        const val PREMIUM_DAILY_AI_LIMIT = 100
    }
}

class AppPreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val AI_CONSENT = booleanPreferencesKey("ai_consent_granted")
        val ADS_CONSENT = booleanPreferencesKey("personalized_ads_consent")
        val AI_USAGE_DATE = stringPreferencesKey("ai_usage_date")
        val AI_USAGE_COUNT = intPreferencesKey("ai_usage_count")
        val BONUS_AI_CREDITS = intPreferencesKey("bonus_ai_credits")
        val GITHUB_OWNER = stringPreferencesKey("github_owner_override")
        val GITHUB_REPO = stringPreferencesKey("github_repo_override")
    }

    val settingsFlow: Flow<UserSettings> = context.appDataStore.data.map { prefs ->
        val today = todayStamp()
        val storedDate = prefs[Keys.AI_USAGE_DATE]
        val usedToday = if (storedDate == today) prefs[Keys.AI_USAGE_COUNT] ?: 0 else 0
        UserSettings(
            themePreference = ThemePreference.fromRaw(prefs[Keys.THEME]),
            aiConsentGranted = prefs[Keys.AI_CONSENT] ?: false,
            personalizedAdsConsent = prefs[Keys.ADS_CONSENT] ?: false,
            dailyAiCallsUsed = usedToday,
            bonusAiCredits = prefs[Keys.BONUS_AI_CREDITS] ?: 0,
            customGithubOwner = prefs[Keys.GITHUB_OWNER],
            customGithubRepo = prefs[Keys.GITHUB_REPO]
        )
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.appDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setAiConsent(granted: Boolean) {
        context.appDataStore.edit { it[Keys.AI_CONSENT] = granted }
    }

    suspend fun setPersonalizedAdsConsent(granted: Boolean) {
        context.appDataStore.edit { it[Keys.ADS_CONSENT] = granted }
    }

    suspend fun setGitHubRepository(owner: String, repo: String) {
        context.appDataStore.edit { prefs ->
            prefs[Keys.GITHUB_OWNER] = owner.trim()
            prefs[Keys.GITHUB_REPO] = repo.trim()
        }
    }

    suspend fun resetGitHubRepository() {
        context.appDataStore.edit { prefs ->
            prefs.remove(Keys.GITHUB_OWNER)
            prefs.remove(Keys.GITHUB_REPO)
        }
    }

    suspend fun grantRewardedBonusCredits(amount: Int = 3) {
        context.appDataStore.edit { prefs ->
            val current = prefs[Keys.BONUS_AI_CREDITS] ?: 0
            prefs[Keys.BONUS_AI_CREDITS] = (current + amount).coerceAtMost(50)
        }
    }

    suspend fun tryConsumeAiQuota(isPremium: Boolean): Boolean {
        val limit = if (isPremium) {
            UserSettings.PREMIUM_DAILY_AI_LIMIT
        } else {
            UserSettings.DEFAULT_FREE_DAILY_AI_LIMIT
        }
        val today = todayStamp()
        var allowed = false
        context.appDataStore.edit { prefs ->
            val storedDate = prefs[Keys.AI_USAGE_DATE]
            val currentUsed = if (storedDate == today) prefs[Keys.AI_USAGE_COUNT] ?: 0 else 0
            val bonus = prefs[Keys.BONUS_AI_CREDITS] ?: 0
            if (currentUsed < limit) {
                prefs[Keys.AI_USAGE_DATE] = today
                prefs[Keys.AI_USAGE_COUNT] = currentUsed + 1
                allowed = true
            } else if (bonus > 0) {
                prefs[Keys.BONUS_AI_CREDITS] = bonus - 1
                allowed = true
            }
        }
        return allowed
    }

    suspend fun getSnapshot(): UserSettings = settingsFlow.first()

    suspend fun clearAll() {
        context.appDataStore.edit { it.clear() }
    }

    private fun todayStamp(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
