package com.example.resumecraft.ads

import android.app.Activity
import android.content.Context
import android.os.Bundle
import android.util.Log
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.BuildConfig
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val TAG = "AdMobManager"

data class AdMobConfig(
    val enabled: Boolean = BuildConfig.ADMOB_ENABLED,
    val appId: String = BuildConfig.ADMOB_APP_ID,
    val bannerUnitId: String = BuildConfig.ADMOB_BANNER_UNIT_ID,
    val nativeUnitId: String = BuildConfig.ADMOB_NATIVE_UNIT_ID,
    val interstitialUnitId: String = BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID,
    val rewardedUnitId: String = BuildConfig.ADMOB_REWARDED_UNIT_ID
) {
    val isTestMode: Boolean
        get() = appId.contains(TEST_PUBLISHER_PREFIX) ||
            bannerUnitId.contains(TEST_PUBLISHER_PREFIX) ||
            interstitialUnitId.contains(TEST_PUBLISHER_PREFIX) ||
            rewardedUnitId.contains(TEST_PUBLISHER_PREFIX)

    companion object {
        const val TEST_PUBLISHER_PREFIX = "ca-app-pub-3940256099942544"
        private val APP_ID_REGEX = Regex("""^ca-app-pub-\d{16}~\d{10}$""")
        private val AD_UNIT_REGEX = Regex("""^ca-app-pub-\d{16}/\d{10}$""")

        fun isValidAppId(value: String): Boolean = APP_ID_REGEX.matches(value.trim())
        fun isValidAdUnitId(value: String): Boolean = AD_UNIT_REGEX.matches(value.trim())
    }
}

data class AdMobRuntimeState(
    val sdkInitialized: Boolean = false,
    val interstitialStatus: String = "Idle",
    val rewardedStatus: String = "Idle",
    val isLoadingAd: Boolean = false,
    val lastError: String? = null
)

class AdMobManager(
    val config: AdMobConfig = AdMobConfig()
) {
    private var interstitialAd: InterstitialAd? = null
    private var isInterstitialLoading: Boolean = false
    private var rewardedAd: RewardedAd? = null
    private var isRewardedLoading: Boolean = false

    private val _runtimeState = MutableStateFlow(AdMobRuntimeState())
    val runtimeState: StateFlow<AdMobRuntimeState> = _runtimeState.asStateFlow()

    val isEnabled: Boolean
        get() = config.enabled

    fun initialize(context: Context, personalizedConsentGranted: Boolean = false) {
        if (!config.enabled) {
            _runtimeState.update {
                it.copy(
                    interstitialStatus = "Disabled",
                    rewardedStatus = "Disabled"
                )
            }
            return
        }
        runCatching {
            MobileAds.initialize(context.applicationContext) {
                _runtimeState.update { it.copy(sdkInitialized = true) }
                preloadInterstitialAd(context.applicationContext, personalizedConsentGranted)
                preloadRewardedAd(context.applicationContext, personalizedConsentGranted)
            }
        }.onFailure { e ->
            Log.w(TAG, "AdMob SDK initialization failed: ${e.message}")
            _runtimeState.update { it.copy(lastError = e.localizedMessage) }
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

    fun preloadInterstitialAd(
        context: Context,
        personalizedConsentGranted: Boolean,
        onLoaded: (() -> Unit)? = null,
        onFailed: ((String) -> Unit)? = null
    ) {
        if (!config.enabled) {
            onFailed?.invoke("Ads are disabled in this build.")
            return
        }
        if (interstitialAd != null) {
            onLoaded?.invoke()
            return
        }
        if (isInterstitialLoading) return
        isInterstitialLoading = true
        _runtimeState.update { it.copy(interstitialStatus = "Loading...") }

        InterstitialAd.load(
            context.applicationContext,
            config.interstitialUnitId,
            buildAdRequest(personalizedConsentGranted),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    isInterstitialLoading = false
                    interstitialAd = ad
                    _runtimeState.update {
                        it.copy(interstitialStatus = "Ready", lastError = null)
                    }
                    onLoaded?.invoke()
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    isInterstitialLoading = false
                    interstitialAd = null
                    Log.w(TAG, "Interstitial ad failed to load: ${error.message}")
                    _runtimeState.update {
                        it.copy(interstitialStatus = "Unavailable", lastError = error.message)
                    }
                    onFailed?.invoke(error.message)
                }
            }
        )
    }

    fun preloadRewardedAd(
        context: Context,
        personalizedConsentGranted: Boolean,
        onLoaded: (() -> Unit)? = null,
        onFailed: ((String) -> Unit)? = null
    ) {
        if (!config.enabled) {
            onFailed?.invoke("Ads are disabled in this build.")
            return
        }
        if (rewardedAd != null) {
            onLoaded?.invoke()
            return
        }
        if (isRewardedLoading) return
        isRewardedLoading = true
        _runtimeState.update { it.copy(rewardedStatus = "Loading...") }

        RewardedAd.load(
            context.applicationContext,
            config.rewardedUnitId,
            buildAdRequest(personalizedConsentGranted),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    isRewardedLoading = false
                    rewardedAd = ad
                    _runtimeState.update {
                        it.copy(rewardedStatus = "Ready", lastError = null)
                    }
                    onLoaded?.invoke()
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    isRewardedLoading = false
                    rewardedAd = null
                    Log.w(TAG, "Rewarded ad failed to load: ${error.message}")
                    _runtimeState.update {
                        it.copy(rewardedStatus = "Unavailable", lastError = error.message)
                    }
                    onFailed?.invoke(error.message)
                }
            }
        )
    }

    /**
     * Plays a full-screen Interstitial Ad every time the user opens/views a resume preview.
     * Preloads the next ad immediately on close so repeat views always show an ad.
     */
    fun showResumeViewAd(
        activity: Activity?,
        personalizedConsentGranted: Boolean,
        onProceed: (adShown: Boolean) -> Unit,
        onStatusMessage: (String) -> Unit = {}
    ) {
        if (!config.enabled || activity == null) {
            onProceed(false)
            return
        }

        val readyInterstitial = interstitialAd
        if (readyInterstitial != null) {
            presentInterstitial(
                activity = activity,
                ad = readyInterstitial,
                personalizedConsentGranted = personalizedConsentGranted,
                onComplete = { onProceed(true) },
                onFailure = {
                    onStatusMessage("Ad unavailable right now — opening resume preview.")
                    onProceed(false)
                }
            )
            return
        }

        _runtimeState.update { it.copy(isLoadingAd = true) }
        onStatusMessage("Loading ad before opening resume preview...")
        InterstitialAd.load(
            activity.applicationContext,
            config.interstitialUnitId,
            buildAdRequest(personalizedConsentGranted),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(loadedAd: InterstitialAd) {
                    _runtimeState.update { it.copy(isLoadingAd = false, interstitialStatus = "Ready") }
                    presentInterstitial(
                        activity = activity,
                        ad = loadedAd,
                        personalizedConsentGranted = personalizedConsentGranted,
                        onComplete = { onProceed(true) },
                        onFailure = {
                            onProceed(false)
                        }
                    )
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    _runtimeState.update {
                        it.copy(
                            isLoadingAd = false,
                            interstitialStatus = "Unavailable",
                            lastError = error.message
                        )
                    }
                    // Fallback to preloaded rewarded ad if available, else continue gracefully offline
                    val fallbackRewarded = rewardedAd
                    if (fallbackRewarded != null) {
                        presentRewarded(
                            activity = activity,
                            ad = fallbackRewarded,
                            personalizedConsentGranted = personalizedConsentGranted,
                            requireRewardCompletion = false,
                            onCompleted = { onProceed(true) },
                            onUnavailable = { onProceed(false) }
                        )
                    } else {
                        onStatusMessage("Ad unavailable offline — opening resume preview.")
                        onProceed(false)
                    }
                }
            }
        )
    }

    /**
     * Plays a full-screen ad every time the user downloads, saves, shares, or prints a resume PDF.
     * Uses Interstitial/Rewarded Ad and immediately preloads the next ad on close.
     */
    fun showResumeDownloadAd(
        activity: Activity?,
        personalizedConsentGranted: Boolean,
        onProceed: (adShown: Boolean) -> Unit,
        onStatusMessage: (String) -> Unit = {}
    ) {
        if (!config.enabled || activity == null) {
            onProceed(false)
            return
        }

        val readyRewarded = rewardedAd
        if (readyRewarded != null) {
            presentRewarded(
                activity = activity,
                ad = readyRewarded,
                personalizedConsentGranted = personalizedConsentGranted,
                requireRewardCompletion = false,
                onCompleted = { onProceed(true) },
                onUnavailable = {
                    onStatusMessage("Ad unavailable — continuing PDF export.")
                    onProceed(false)
                }
            )
            return
        }

        val readyInterstitial = interstitialAd
        if (readyInterstitial != null) {
            presentInterstitial(
                activity = activity,
                ad = readyInterstitial,
                personalizedConsentGranted = personalizedConsentGranted,
                onComplete = { onProceed(true) },
                onFailure = { onProceed(false) }
            )
            return
        }

        _runtimeState.update { it.copy(isLoadingAd = true) }
        onStatusMessage("Loading short ad before PDF download...")
        RewardedAd.load(
            activity.applicationContext,
            config.rewardedUnitId,
            buildAdRequest(personalizedConsentGranted),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(loadedAd: RewardedAd) {
                    _runtimeState.update { it.copy(isLoadingAd = false, rewardedStatus = "Ready") }
                    presentRewarded(
                        activity = activity,
                        ad = loadedAd,
                        personalizedConsentGranted = personalizedConsentGranted,
                        requireRewardCompletion = false,
                        onCompleted = { onProceed(true) },
                        onUnavailable = { onProceed(false) }
                    )
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    // Fallback to on-demand interstitial load
                    InterstitialAd.load(
                        activity.applicationContext,
                        config.interstitialUnitId,
                        buildAdRequest(personalizedConsentGranted),
                        object : InterstitialAdLoadCallback() {
                            override fun onAdLoaded(ad: InterstitialAd) {
                                _runtimeState.update { it.copy(isLoadingAd = false, interstitialStatus = "Ready") }
                                presentInterstitial(
                                    activity = activity,
                                    ad = ad,
                                    personalizedConsentGranted = personalizedConsentGranted,
                                    onComplete = { onProceed(true) },
                                    onFailure = { onProceed(false) }
                                )
                            }

                            override fun onAdFailedToLoad(interstitialError: LoadAdError) {
                                _runtimeState.update {
                                    it.copy(
                                        isLoadingAd = false,
                                        rewardedStatus = "Unavailable",
                                        interstitialStatus = "Unavailable",
                                        lastError = interstitialError.message
                                    )
                                }
                                onStatusMessage("Ad unavailable offline — continuing PDF export.")
                                onProceed(false)
                            }
                        }
                    )
                }
            }
        )
    }

    /**
     * Plays a Rewarded Ad to unlock a Pro template for immediate use.
     * Requires reward completion before unlocking.
     */
    fun showRewardedAd(
        activity: Activity?,
        personalizedConsentGranted: Boolean,
        onRewardEarned: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        if (!config.enabled) {
            onUnavailable("Ads are disabled in this build.")
            return
        }
        if (activity == null) {
            onUnavailable("Unable to display ad right now. Please try again.")
            return
        }

        val readyAd = rewardedAd
        if (readyAd != null) {
            presentRewarded(
                activity = activity,
                ad = readyAd,
                personalizedConsentGranted = personalizedConsentGranted,
                requireRewardCompletion = true,
                onCompleted = onRewardEarned,
                onUnavailable = onUnavailable
            )
            return
        }

        _runtimeState.update { it.copy(isLoadingAd = true) }
        onUnavailable("Loading short ad — your Pro template will unlock as soon as it finishes...")
        RewardedAd.load(
            activity.applicationContext,
            config.rewardedUnitId,
            buildAdRequest(personalizedConsentGranted),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(loadedAd: RewardedAd) {
                    _runtimeState.update { it.copy(isLoadingAd = false, rewardedStatus = "Ready", lastError = null) }
                    presentRewarded(
                        activity = activity,
                        ad = loadedAd,
                        personalizedConsentGranted = personalizedConsentGranted,
                        requireRewardCompletion = true,
                        onCompleted = onRewardEarned,
                        onUnavailable = onUnavailable
                    )
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    _runtimeState.update {
                        it.copy(isLoadingAd = false, rewardedStatus = "Unavailable", lastError = error.message)
                    }
                    onUnavailable("Ad could not load right now (${error.message}). Check your connection and try again.")
                }
            }
        )
    }

    private fun presentInterstitial(
        activity: Activity,
        ad: InterstitialAd,
        personalizedConsentGranted: Boolean,
        onComplete: () -> Unit,
        onFailure: (String) -> Unit
    ) {
        interstitialAd = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                _runtimeState.update { it.copy(interstitialStatus = "Loading next...") }
                preloadInterstitialAd(activity.applicationContext, personalizedConsentGranted)
                onComplete()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                _runtimeState.update {
                    it.copy(interstitialStatus = "Unavailable", lastError = adError.message)
                }
                preloadInterstitialAd(activity.applicationContext, personalizedConsentGranted)
                onFailure(adError.message)
            }
        }
        ad.show(activity)
    }

    private fun presentRewarded(
        activity: Activity,
        ad: RewardedAd,
        personalizedConsentGranted: Boolean,
        requireRewardCompletion: Boolean,
        onCompleted: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        rewardedAd = null
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                _runtimeState.update { it.copy(rewardedStatus = "Loading next...") }
                preloadRewardedAd(activity.applicationContext, personalizedConsentGranted)
                if (earned || !requireRewardCompletion) {
                    onCompleted()
                } else {
                    onUnavailable("Watch the full ad to unlock this Pro template.")
                }
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                _runtimeState.update {
                    it.copy(rewardedStatus = "Unavailable", lastError = adError.message)
                }
                preloadRewardedAd(activity.applicationContext, personalizedConsentGranted)
                onUnavailable("Ad could not be displayed (${adError.message}).")
            }
        }
        ad.show(activity) {
            earned = true
        }
    }
}

@Composable
fun ResumeCraftBannerAd(
    adMobManager: AdMobManager,
    personalizedConsentGranted: Boolean,
    modifier: Modifier = Modifier
) {
    if (!adMobManager.isEnabled) return
    val unitId = adMobManager.config.bannerUnitId
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { context ->
            AdView(context).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = unitId
                loadAd(adMobManager.buildAdRequest(personalizedConsentGranted))
            }
        }
    )
}
