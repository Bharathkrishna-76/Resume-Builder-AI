package com.example.resumecraft.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.resumecraft.ads.AdLoadStatus
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.data.local.UserSettings
import com.example.resumecraft.domain.model.StudentProfile
import com.example.resumecraft.domain.model.ThemePreference
import com.example.resumecraft.premium.PremiumEntitlementState
import com.example.resumecraft.premium.PremiumManager
import com.example.resumecraft.updater.ApkDownloadState
import com.example.resumecraft.updater.AppReleaseInfo
import com.example.resumecraft.updater.GitHubRepoConnectionResult
import com.example.resumecraft.updater.GitHubReleaseUpdater
import com.example.resumecraft.updater.UpdateCheckResult

@Composable
fun ProfileSettingsScreen(
    profile: StudentProfile,
    settings: UserSettings,
    premiumState: PremiumEntitlementState,
    premiumManager: PremiumManager,
    adMobManager: AdMobManager,
    updateCheckState: UpdateCheckResult?,
    isCheckingUpdate: Boolean,
    apkDownloadState: ApkDownloadState?,
    gitHubConnectionState: GitHubRepoConnectionResult?,
    isConnectingGitHub: Boolean,
    updater: GitHubReleaseUpdater,
    onEditName: (String) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onAiConsentChange: (Boolean) -> Unit,
    onAdsConsentChange: (Boolean) -> Unit,
    onGrantBonusAiCredits: () -> Unit,
    onRefreshPremium: () -> Unit,
    onConnectGitHubRepo: (String) -> Unit,
    onResetGitHubRepo: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: (AppReleaseInfo) -> Unit,
    onClearCache: () -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val adMobInitialized by adMobManager.isInitialized.collectAsStateWithLifecycle()
    val bannerStatus by adMobManager.bannerStatus.collectAsStateWithLifecycle()
    val rewardedStatus by adMobManager.rewardedStatus.collectAsStateWithLifecycle()
    val isPremiumUser = premiumState is PremiumEntitlementState.ActivePremium

    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showGitHubConnectDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("profile_settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Profile & Settings", style = MaterialTheme.typography.headlineMedium)
        }

        // Student Profile Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!profile.profilePhoto.isNullOrBlank()) {
                        AsyncImage(
                            model = profile.profilePhoto,
                            contentDescription = "User avatar",
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    profile.displayName.take(1).uppercase().ifBlank { "S" },
                                    style = MaterialTheme.typography.headlineSmall
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.displayName, style = MaterialTheme.typography.titleLarge)
                        Text(
                            profile.email.ifBlank { "Google Account Connected" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "UID: ${profile.uid.take(12)}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { showEditProfileDialog = true },
                        modifier = Modifier.testTag("edit_profile_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }
                }
            }
        }

        // Premium Entitlement Card (Server-verified, no Play Billing)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.WorkspacePremium, contentDescription = null, tint = Color(0xFFD97706))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Premium Entitlement", style = MaterialTheme.typography.titleMedium)
                    }
                    val statusText = when (premiumState) {
                        is PremiumEntitlementState.ActivePremium ->
                            "Status: Active Premium (${premiumState.source})"
                        is PremiumEntitlementState.Expired ->
                            "Status: Expired — Free features remain fully usable."
                        PremiumEntitlementState.Free ->
                            "Status: Free Plan (5 ATS templates, offline editor, native PDF, and daily AI credits included)."
                        is PremiumEntitlementState.VerificationFailed ->
                            "Verification issue: ${premiumState.reason}"
                    }
                    Text(statusText, style = MaterialTheme.typography.bodySmall)
                    if (!premiumManager.externalCheckoutReady) {
                        Text(
                            text = "Note: External payment gateway is not configured in this build. Entitlements are strictly verified against trusted server records and never unlocked locally.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onRefreshPremium,
                        modifier = Modifier.testTag("verify_premium_button")
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Verify Entitlement Status")
                    }
                }
            }
        }

        // Appearance / Theme
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = settings.themePreference == pref,
                                onClick = { onThemeChange(pref) },
                                label = { Text(pref.label.removeSuffix(" Mode")) },
                                modifier = Modifier.testTag("theme_${pref.name}")
                            )
                        }
                    }
                }
            }
        }

        // Privacy & Consent Controls
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Privacy & Consent", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI Processing Consent", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "Allow sending PII-stripped resume context to Gemini via Firebase AI Logic.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = settings.aiConsentGranted, onCheckedChange = onAiConsentChange)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Personalized Ads Consent", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                "When off, AdMob requests non-personalized ads (npa=1) only on non-editing screens.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = settings.personalizedAdsConsent, onCheckedChange = onAdsConsentChange)
                    }
                }
            }
        }

        // AdMob Monetization & Rewarded Credits Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AdMob Configuration", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${adMobManager.config.modeLabel} • App ID: ${adMobManager.config.maskedAppId()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val bannerLabel = when (bannerStatus) {
                        AdLoadStatus.Ready -> "Banner: Ready"
                        AdLoadStatus.Loading -> "Banner: Loading"
                        is AdLoadStatus.Failed -> "Banner: Hidden"
                        AdLoadStatus.Idle -> "Banner: Standby"
                    }
                    val rewardedLabel = when (rewardedStatus) {
                        AdLoadStatus.Ready -> "Rewarded: Ready"
                        AdLoadStatus.Loading -> "Rewarded: Loading"
                        is AdLoadStatus.Failed -> "Rewarded: Retryable"
                        AdLoadStatus.Idle -> "Rewarded: Standby"
                    }
                    Text(
                        text = if (isPremiumUser) {
                            "Ads are disabled for your Active Premium account."
                        } else {
                            "SDK: ${if (adMobInitialized) "Initialized" else "Initializing"} • $bannerLabel • $rewardedLabel"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (!isPremiumUser && adMobManager.config.adsEnabled) {
                        OutlinedButton(
                            onClick = {
                                val activity = context as? Activity
                                if (activity == null) {
                                    onMessage("Rewarded ad requires an active screen.")
                                } else {
                                    adMobManager.showRewardedAd(
                                        activity = activity,
                                        personalizedConsentGranted = settings.personalizedAdsConsent,
                                        onRewardEarned = { onGrantBonusAiCredits() },
                                        onUnavailable = { reason -> onMessage(reason) }
                                    )
                                }
                            },
                            modifier = Modifier.testTag("settings_rewarded_ad_button")
                        ) {
                            Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Watch Rewarded Ad (+3 AI Credits)")
                        }
                    }
                }
            }
        }

        // GitHub Connect & Direct APK Releases Updater
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("GitHub Connect & Updates", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Repo: ${settings.effectiveGithubOwner}/${settings.effectiveGithubRepo} (${if (settings.isUsingCustomGitHubRepo) "Connected" else "Auto-Configured"})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    when (gitHubConnectionState) {
                        is GitHubRepoConnectionResult.Connected -> {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            "Verified ${gitHubConnectionState.owner}/${gitHubConnectionState.repo} (${gitHubConnectionState.defaultBranch})",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "Pages: ${gitHubConnectionState.pagesUrl}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                        is GitHubRepoConnectionResult.Failed -> {
                            Text(
                                gitHubConnectionState.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        null -> Unit
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onCheckUpdates,
                            enabled = !isCheckingUpdate,
                            modifier = Modifier.testTag("check_updates_button")
                        ) {
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Checking...")
                            } else {
                                Text("Check Updates")
                            }
                        }
                        OutlinedButton(
                            onClick = { showGitHubConnectDialog = true },
                            enabled = !isConnectingGitHub,
                            modifier = Modifier.testTag("connect_github_button")
                        ) {
                            Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isConnectingGitHub) "Connecting..." else "Connect Repo")
                        }
                        if (settings.isUsingCustomGitHubRepo) {
                            TextButton(onClick = onResetGitHubRepo) {
                                Text("Reset")
                            }
                        }
                    }

                    when (updateCheckState) {
                        is UpdateCheckResult.UpToDate -> {
                            Text(
                                "You are on the latest release (v${updateCheckState.currentVersion}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        is UpdateCheckResult.Unavailable -> {
                            Text(
                                updateCheckState.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is UpdateCheckResult.UpdateAvailable -> {
                            val rel = updateCheckState.release
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Update Available: ${rel.tagName}", style = MaterialTheme.typography.titleSmall)
                                    Text(rel.releaseNotes, style = MaterialTheme.typography.bodySmall)
                                    Button(onClick = { onDownloadUpdate(rel) }) {
                                        Text("Download & Verify APK")
                                    }
                                }
                            }
                        }
                        null -> Unit
                    }

                    when (apkDownloadState) {
                        is ApkDownloadState.Downloading -> {
                            Column {
                                Text("Downloading APK... ${apkDownloadState.progressPercent}%", style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { apkDownloadState.progressPercent / 100f },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        ApkDownloadState.Verifying -> {
                            Text("Verifying SHA-256 checksum and signing certificate...", style = MaterialTheme.typography.bodySmall)
                        }
                        is ApkDownloadState.ReadyToInstall -> {
                            Button(
                                onClick = {
                                    runCatching {
                                        val intent = updater.buildInstallIntent(context, apkDownloadState.apkFile)
                                        context.startActivity(intent)
                                    }.onFailure {
                                        onMessage("Unable to open Android package installer: ${it.localizedMessage}")
                                    }
                                }
                            ) {
                                Text("Verified! Open Android Installer")
                            }
                        }
                        is ApkDownloadState.Failed -> {
                            Text(
                                "Update verification failed: ${apkDownloadState.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        null -> Unit
                    }
                }
            }
        }

        // Policy, Help, Cache, Logout, Delete Account
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showPrivacyDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.Policy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Privacy Policy")
                    }
                    OutlinedButton(onClick = { showHelpDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Help & Support")
                    }
                    OutlinedButton(onClick = { showClearCacheDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Clear Local Cache")
                    }
                    Button(
                        onClick = onLogout,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("logout_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Log Out")
                    }
                    OutlinedButton(
                        onClick = { showDeleteAccountDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_account_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete Account")
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showEditProfileDialog) {
        var nameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("Edit Profile") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(120) },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onEditName(nameInput)
                    showEditProfileDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showGitHubConnectDialog) {
        var repoInput by remember(settings.effectiveGithubOwner, settings.effectiveGithubRepo) {
            mutableStateOf("${settings.effectiveGithubOwner}/${settings.effectiveGithubRepo}")
        }
        AlertDialog(
            onDismissRequest = { showGitHubConnectDialog = false },
            title = { Text("Connect GitHub Repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Paste your public GitHub repository URL or owner/repo slug. No Personal Access Token is required—ResumeCraft AI verifies the repo and automatically links Releases & Pages.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it.take(200) },
                        label = { Text("GitHub URL or owner/repo") },
                        placeholder = { Text("https://github.com/username/ResumeCraftAI") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGitHubConnectDialog = false
                        onConnectGitHubRepo(repoInput)
                    },
                    modifier = Modifier.testTag("confirm_github_connect_button")
                ) { Text("Verify & Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showGitHubConnectDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "ResumeCraft AI stores your resumes locally in an account-isolated Room database and backs them up to your private Firestore space (students/{uid}/resumes). Other users cannot access your documents. When you consent to AI features, personal contact fields (email, phone, location, personal URLs, and references) are stripped before calling Gemini via Firebase AI Logic. You can clear local cache or delete your account and cloud resumes at any time."
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } }
        )
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("Help & Support") },
            text = {
                Text(
                    "• Offline Editing: Every resume edit autosaves immediately to your device and syncs automatically when connected.\n" +
                        "• PDF Export: Generates native selectable A4 PDFs using Android PdfDocument.\n" +
                        "• Direct APK Updates: Verified against SHA-256 checksums and signing certificates before Android's package installer opens.\n" +
                        "• Support: Open an issue on our GitHub repository or email support@resumecraft-ai.example."
                )
            },
            confirmButton = { TextButton(onClick = { showHelpDialog = false }) { Text("Got It") } }
        )
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            title = { Text("Clear Local Cache?") },
            text = {
                Text("This clears locally cached resumes on this device and re-downloads your synced cloud backups from Firestore. Any unsynced offline edits will be lost.")
            },
            confirmButton = {
                Button(onClick = {
                    showClearCacheDialog = false
                    onClearCache()
                }) { Text("Clear Cache") }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Permanently Delete Account?") },
            text = {
                Text(
                    "This action cannot be undone. Deleting your account will permanently erase:\n" +
                        "• All resumes stored in your Firestore cloud account\n" +
                        "• Your Firestore student profile record\n" +
                        "• All locally cached resumes and preferences on this device\n" +
                        "• Your Firebase Authentication account\n\n" +
                        "Note: Firebase may require a recent Google Sign-In session before completing deletion."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete Permanently") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) { Text("Cancel") }
            }
        )
    }
}
