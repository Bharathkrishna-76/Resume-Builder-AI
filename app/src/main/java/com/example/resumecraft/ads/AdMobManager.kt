package com.example.resumecraft.ads

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.example.BuildConfig
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object AdMobConfigValidator {
    const val GOOGLE_TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val GOOGLE_TEST_BANNER_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val GOOGLE_TEST_NATIVE_UNIT_ID = "ca-app-pub-3940256099942544/2247696110"
    const val GOOGLE_TEST_REWARDED_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    private val APP_ID_REGEX = Regex("""^ca-app-pub-\d{16}~\d{10}$""")
    private val UNIT_ID_REGEX = Regex("""^ca-app-pub-\d{16}/\d{10}$""")

    fun isValidAppId(id: String): Boolean = APP_ID_REGEX.matches(id.trim())
    fun isValidAdUnitId(id: String): Boolean = UNIT_ID_REGEX.matches(id.trim())
    fun isGoogleTestId(id: String): Boolean = id.contains("3940256099942544")

    fun sanitizeAppId(raw: String): String =
        raw.trim().takeIf { isValidAppId(it) } ?: GOOGLE_TEST_APP_ID

    fun sanitizeUnitId(raw: String, fallbackTestId: String): String =
        raw.trim().takeIf { isValidAdUnitId(it) } ?: fallbackTestId
}

data class AdConfiguration(
    val appId: String = AdMobConfigValidator.sanitizeAppId(BuildConfig.ADMOB_APP_ID),
    val bannerUnitId: String = AdMobConfigValidator.sanitizeUnitId(
        BuildConfig.ADMOB_BANNER_UNIT_ID,
        AdMobConfigValidator.GOOGLE_TEST_BANNER_UNIT_ID
    ),
    val nativeUnitId: String = AdMobConfigValidator.sanitizeUnitId(
        BuildConfig.ADMOB_NATIVE_UNIT_ID,
        AdMobConfigValidator.GOOGLE_TEST_NATIVE_UNIT_ID
    ),
    val rewardedUnitId: String = AdMobConfigValidator.sanitizeUnitId(
        BuildConfig.ADMOB_REWARDED_UNIT_ID,
        AdMobConfigValidator.GOOGLE_TEST_REWARDED_UNIT_ID
    ),
    val adsEnabled: Boolean = BuildConfig.ADMOB_ENABLED,
    val isTestMode: Boolean = BuildConfig.DEBUG ||
        AdMobConfigValidator.isGoogleTestId(BuildConfig.ADMOB_APP_ID) ||
        AdMobConfigValidator.isGoogleTestId(BuildConfig.ADMOB_BANNER_UNIT_ID)
) {
    val modeLabel: String
        get() = when {
            !adsEnabled -> "Disabled"
            isTestMode -> "Active • Test Mode"
            else -> "Active • Production"
        }

    fun maskedAppId(): String {
        val clean = appId.trim()
        return if (clean.length > 20) {
            "${clean.take(18)}••••${clean.takeLast(4)}"
        } else {
            clean
        }
    }
}

sealed interface AdLoadStatus {
    data object Idle : AdLoadStatus
    data object Loading : AdLoadStatus
    data object Ready : AdLoadStatus
    data class Failed(val reason: String) : AdLoadStatus
}

/**
 * Auto-configured AdMob manager that strictly avoids interrupting resume editing,
 * form submission, PDF generation/preview, or authentication.
 *
 * - Debug builds always force Google's official test App ID & Ad Unit IDs.
 * - Release builds automatically pick up production AdMob IDs injected via GitHub Actions / Gradle.
 * - Malformed IDs automatically fall back to test IDs to prevent startup crashes.
 * - Load failures are handled gracefully without degrading UX.
 */
class AdMobManager(
    val config: AdConfiguration = AdConfiguration()
) {
    private var rewardedAd: RewardedAd? = null

    private val _isInitialized = MutableStateFlow(false)
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    private val _bannerStatus = MutableStateFlow<AdLoadStatus>(AdLoadStatus.Idle)
    val bannerStatus: StateFlow<AdLoadStatus> = _bannerStatus.asStateFlow()

    private val _rewardedStatus = MutableStateFlow<AdLoadStatus>(AdLoadStatus.Idle)
    val rewardedStatus: StateFlow<AdLoadStatus> = _rewardedStatus.asStateFlow()

    fun initialize(context: Context, preloadRewarded: Boolean = true, personalizedConsentGranted: Boolean = false) {
        if (_isInitialized.value || !config.adsEnabled) return
        runCatching {
            val requestConfig = RequestConfiguration.Builder()
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_PG)
                .build()
            MobileAds.setRequestConfiguration(requestConfig)
            MobileAds.initialize(context.applicationContext) {
                _isInitialized.value = true
                Log.d(TAG, "AdMob initialized (${config.modeLabel}, appId=${config.maskedAppId()})")
                if (preloadRewarded) {
                    preloadRewardedAd(context.applicationContext, personalizedConsentGranted)
                }
            }
        }.onFailure { error ->
            Log.w(TAG, "AdMob initialization unavailable: ${error.message}")
        }
    }

    fun resolveAdaptiveBannerSize(context: Context, availableWidthDp: Int): AdSize {
        val safeWidth = availableWidthDp.coerceIn(320, 728)
        return runCatching {
            AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, safeWidth)
        }.getOrDefault(AdSize.BANNER)
    }

    fun onBannerStatusChanged(status: AdLoadStatus) {
        _bannerStatus.value = status
    }

    fun buildAdRequest(personalizedConsentGranted: Boolean): AdRequest {
        val builder = AdRequest.Builder()
        if (!personalizedConsentGranted) {
            val extras = Bundle().apply { putString("npa", "1") }
            builder.addNetworkExtrasBundle(AdMobAdapter::class.java, extras)
        }
        return builder.build()
    }

    fun preloadRewardedAd(context: Context, personalizedConsentGranted: Boolean) {
        if (!config.adsEnabled) return
        _rewardedStatus.value = AdLoadStatus.Loading
        runCatching {
            RewardedAd.load(
                context,
                config.rewardedUnitId,
                buildAdRequest(personalizedConsentGranted),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        _rewardedStatus.value = AdLoadStatus.Ready
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        rewardedAd = null
                        _rewardedStatus.value = AdLoadStatus.Failed(error.message)
                        Log.w(TAG, "Rewarded ad failed to load: ${error.message}")
                    }
                }
            )
        }.onFailure { error ->
            _rewardedStatus.value = AdLoadStatus.Failed(error.localizedMessage ?: "Ad SDK unavailable")
        }
    }

    fun showRewardedAd(
        activity: Activity,
        personalizedConsentGranted: Boolean = false,
        onRewardEarned: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            preloadRewardedAd(activity.applicationContext, personalizedConsentGranted)
            onUnavailable("Rewarded ad is loading right now. Please try again in a moment.")
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                _rewardedStatus.value = AdLoadStatus.Idle
                preloadRewardedAd(activity.applicationContext, personalizedConsentGranted)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                rewardedAd = null
                _rewardedStatus.value = AdLoadStatus.Failed(adError.message)
                onUnavailable("Unable to display ad: ${adError.message}")
            }
        }
        ad.show(activity) {
            onRewardEarned()
        }
    }

    companion object {
        private const val TAG = "AdMobManager"
    }
}
