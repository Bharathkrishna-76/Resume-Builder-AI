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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.ads.ResumeCraftBannerAd

@Composable
fun AdMobBannerSlot(
    adMobManager: AdMobManager,
    personalizedConsentGranted: Boolean,
    modifier: Modifier = Modifier
) {
    if (!adMobManager.isEnabled) return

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
            ResumeCraftBannerAd(
                adMobManager = adMobManager,
                personalizedConsentGranted = personalizedConsentGranted
            )
        }
    }
}
