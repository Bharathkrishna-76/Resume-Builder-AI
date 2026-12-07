package com.example.resumecraft.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.resumecraft.ads.AdMobManager
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

/**
 * Non-intrusive AdMob Banner slot strictly for non-editing screens (Dashboard / Templates).
 * Hides silently if ad loading fails and keeps clear separation from resume content.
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

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admob_banner_slot"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 8.dp),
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
                factory = { ctx ->
                    AdView(ctx).apply {
                        setAdSize(AdSize.BANNER)
                        adUnitId = adMobManager.config.bannerUnitId
                        adListener = object : AdListener() {
                            override fun onAdFailedToLoad(error: LoadAdError) {
                                loadFailed = true
                            }
                        }
                        runCatching {
                            loadAd(adMobManager.buildAdRequest(personalizedConsentGranted))
                        }.onFailure {
                            loadFailed = true
                        }
                    }
                }
            )
        }
    }
}
