package com.example.resumecraft.premium

import com.example.resumecraft.domain.model.ResumeTemplate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AdAccessAction(val label: String) {
    RESUME_VIEW("Resume Preview"),
    RESUME_DOWNLOAD("PDF Export"),
    PRO_TEMPLATE("Pro Template")
}

data class AdUnlockEvent(
    val action: AdAccessAction,
    val itemLabel: String,
    val unlockedAtMillis: Long = System.currentTimeMillis()
)

data class RewardedAccessUiState(
    val totalAdsCompletedThisSession: Int = 0,
    val resumeViewsWithAd: Int = 0,
    val resumeDownloadsWithAd: Int = 0,
    val proTemplatesUnlocked: Int = 0,
    val lastEvent: AdUnlockEvent? = null
)

/**
 * Manages 100% ad-supported access across My Resume.
 *
 * There are zero payments, subscriptions, or paid plans anywhere in My Resume:
 * - Every Resume View / Preview plays an AdMob ad.
 * - Every Resume Download / Save / Share / Print plays an AdMob ad.
 * - Every Pro template unlocks per-use after watching a short rewarded ad.
 */
class RewardedAccessManager {

    private val _accessState = MutableStateFlow(RewardedAccessUiState())
    val accessState: StateFlow<RewardedAccessUiState> = _accessState.asStateFlow()

    fun requiresAdForTemplate(template: ResumeTemplate): Boolean = template.isPremium

    fun recordAdAccess(action: AdAccessAction, itemLabel: String): AdUnlockEvent {
        val event = AdUnlockEvent(action = action, itemLabel = itemLabel)
        _accessState.update { current ->
            current.copy(
                totalAdsCompletedThisSession = current.totalAdsCompletedThisSession + 1,
                resumeViewsWithAd = current.resumeViewsWithAd + if (action == AdAccessAction.RESUME_VIEW) 1 else 0,
                resumeDownloadsWithAd = current.resumeDownloadsWithAd + if (action == AdAccessAction.RESUME_DOWNLOAD) 1 else 0,
                proTemplatesUnlocked = current.proTemplatesUnlocked + if (action == AdAccessAction.PRO_TEMPLATE) 1 else 0,
                lastEvent = event
            )
        }
        return event
    }

    fun resetOnSignOut() {
        _accessState.value = RewardedAccessUiState()
    }
}
