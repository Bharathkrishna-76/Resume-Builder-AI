package com.example.resumecraft.ads

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.example.BuildConfig
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AdConfiguration(
    val bannerUnitId: String = BuildConfig.ADMOB_BANNER_UNIT_ID,
    val nativeUnitId: String = BuildConfig.ADMOB_NATIVE_UNIT_ID,
    val rewardedUnitId: String = BuildConfig.ADMOB_REWARDED_UNIT_ID,
    val adsEnabled: Boolean = true,
    val isTestMode: Boolean = BuildConfig.DEBUG || BuildConfig.ADMOB_BANNER_UNIT_ID.contains("3940256099942544")
)

sealed interface AdLoadStatus {
    data object Idle : AdLoadStatus
    data object Loading : AdLoadStatus
    data object Ready : AdLoadStatus
    data class Failed(val reason: String) : AdLoadStatus
}

/**
 * Configurable AdMob manager that strictly avoids interrupting resume editing,
 * form submission, PDF generation/preview, or authentication.
 *
 * Policy note: Direct APK distribution outside Google Play may restrict AdMob
 * ad serving until the app is verified in the AdMob console. Load failures are
 * always handled gracefully without degrading UX.
 */
class AdMobManager(
    val config: AdConfiguration = AdConfiguration()
) {
    private var initialized = false
    private var rewardedAd: RewardedAd? = null

    private val _rewardedStatus = MutableStateFlow<AdLoadStatus>(AdLoadStatus.Idle)
    val rewardedStatus: StateFlow<AdLoadStatus> = _rewardedStatus.asStateFlow()

    fun initialize(context: Context) {
        if (initialized || !config.adsEnabled) return
        runCatching {
            MobileAds.initialize(context.applicationContext) {
                initialized = true
                Log.d(TAG, "AdMob initialized (testMode=${config.isTestMode})")
            }
        }.onFailure { error ->
            Log.w(TAG, "AdMob initialization unavailable: ${error.message}")
        }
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
        onRewardEarned: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val ad = rewardedAd
        if (ad == null) {
            onUnavailable("Rewarded ad is not ready right now. Try again in a moment.")
            return
        }
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewardedAd = null
                _rewardedStatus.value = AdLoadStatus.Idle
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
