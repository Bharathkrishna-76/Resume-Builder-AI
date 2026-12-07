package com.example.resumecraft.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.resumecraft.ads.AdLoadStatus
import com.example.resumecraft.ads.AdMobManager
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Non-intrusive adaptive AdMob Banner slot strictly for non-editing screens (Dashboard / Templates).
 * Hides silently if ad loading fails, releases native AdView resources on dispose, and stays
 * clearly separated from resume content.
 */
@Composable
fun AdMobBannerSlot(
    adMobManager: AdMobManager,
    personalizedConsentGranted: Boolean,
    isPremiumUser: Boolean,
    modifier: Modifier = Modifier
) {
    if (isPremiumUser || !adMobManager.config.adsEnabled) return
    var loadFailed by remember { mutableStateOf(false) }
    if (loadFailed) return

    val context = LocalContext.current

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admob_banner_slot"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 8.dp)
        ) {
            val bannerWidthDp = maxWidth.value.toInt().coerceAtLeast(320)
            val adView = remember(context, bannerWidthDp, adMobManager.config.bannerUnitId) {
                AdView(context).apply {
                    setAdSize(adMobManager.resolveAdaptiveBannerSize(context, bannerWidthDp))
                    adUnitId = adMobManager.config.bannerUnitId
                    adListener = object : AdListener() {
                        override fun onAdLoaded() {
                            adMobManager.onBannerStatusChanged(AdLoadStatus.Ready)
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            loadFailed = true
                            adMobManager.onBannerStatusChanged(AdLoadStatus.Failed(error.message))
                        }
                    }
                    adMobManager.onBannerStatusChanged(AdLoadStatus.Loading)
                    runCatching {
                        loadAd(adMobManager.buildAdRequest(personalizedConsentGranted))
                    }.onFailure { err ->
                        loadFailed = true
                        adMobManager.onBannerStatusChanged(
                            AdLoadStatus.Failed(err.localizedMessage ?: "Ad load error")
                        )
                    }
                }
            }

            DisposableEffect(adView) {
                onDispose {
                    runCatching { adView.destroy() }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (adMobManager.config.isTestMode) "Sponsored • Test Ad" else "Sponsored",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                AndroidView(
                    modifier = Modifier.fillMaxWidth(),
                    factory = { adView }
                )
            }
        }
    }
}
