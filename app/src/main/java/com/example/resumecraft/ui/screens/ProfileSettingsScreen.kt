package com.example.resumecraft.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.SystemUpdate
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.resumecraft.ads.AdMobConfig
import com.example.resumecraft.ads.AdMobRuntimeState
import com.example.resumecraft.data.local.UserSettings
import com.example.resumecraft.domain.model.StudentProfile
import com.example.resumecraft.domain.model.ThemePreference
import com.example.resumecraft.premium.RewardedAccessUiState
import com.example.resumecraft.ui.viewmodel.SyncUiState
import com.example.resumecraft.ui.viewmodel.UpdaterUiState
import com.example.resumecraft.updater.ApkDownloadState
import com.example.resumecraft.updater.AppReleaseInfo
import com.example.resumecraft.updater.GitHubRepoConnectionResult
import com.example.resumecraft.updater.UpdateCheckResult
import java.io.File

@Composable
fun ProfileSettingsScreen(
    profile: StudentProfile?,
    settings: UserSettings,
    syncState: SyncUiState,
    rewardedAccessState: RewardedAccessUiState,
    adMobConfig: AdMobConfig,
    adMobRuntimeState: AdMobRuntimeState,
    updaterState: UpdaterUiState,
    onUpdateDisplayName: (String) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onPersonalizedAdsChange: (Boolean) -> Unit,
    onSyncNow: () -> Unit,
    onClearLocalCache: () -> Unit,
    onConnectGitHubRepo: (String) -> Unit,
    onResetGitHubRepo: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: (AppReleaseInfo) -> Unit,
    onInstallApk: (File) -> Unit,
    onSignOut: (clearCache: Boolean) -> Unit,
    onDeleteAccount: () -> Unit
) {
    var editingName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showConnectGitHubDialog by remember { mutableStateOf(false) }
    var repoInput by remember(settings.effectiveGithubOwner, settings.effectiveGithubRepo) {
        mutableStateOf("${settings.effectiveGithubOwner}/${settings.effectiveGithubRepo}")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Profile & Settings", style = MaterialTheme.typography.headlineSmall)
        }

        // User Profile Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!profile?.profilePhoto.isNullOrBlank()) {
                        AsyncImage(
                            model = profile?.profilePhoto,
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = profile?.displayName?.firstOrNull()?.uppercase() ?: "M",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile?.displayName?.ifBlank { "My Resume User" } ?: "My Resume User",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = profile?.email.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Account Active • 100% Free Ad-Supported",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    TextButton(onClick = { showEditNameDialog = true }) {
                        Text("Edit")
                    }
                }
            }
        }

        // Ad-Supported Access & AdMob Status Card (Zero Payments)
        item {
            SettingsCard("Ad-Supported Access (No Payments)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayCircleOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Free Forever — Ads on View, Download & Pro Layouts",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "My Resume has zero payments or subscriptions. A short AdMob ad plays before every resume preview, PDF download/share/print, and Pro layout selection.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "AdMob SDK: ${if (adMobRuntimeState.sdkInitialized) "Ready" else "Initializing"} • " +
                        "Mode: ${if (adMobConfig.isTestMode) "Test Ads" else "Live"} • " +
                        "View Ad: ${adMobRuntimeState.interstitialStatus} • Download/Pro Ad: ${adMobRuntimeState.rewardedStatus}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (rewardedAccessState.totalAdsCompletedThisSession > 0) {
                    Text(
                        text = "Session activity: ${rewardedAccessState.resumeViewsWithAd} views • " +
                            "${rewardedAccessState.resumeDownloadsWithAd} exports • " +
                            "${rewardedAccessState.proTemplatesUnlocked} Pro layouts",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Personalized Ads Consent", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Off = non-personalized AdMob ads only",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.personalizedAdsConsent,
                        onCheckedChange = onPersonalizedAdsChange,
                        modifier = Modifier.testTag("settings_ads_consent_switch")
                    )
                }
            }
        }

        // Theme Settings
        item {
            SettingsCard("Appearance") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { pref ->
                        FilterChip(
                            selected = settings.themePreference == pref,
                            onClick = { onThemeChange(pref) },
                            label = { Text(pref.label.replace(" Mode", "").replace(" Default", "")) },
                            modifier = Modifier.testTag("theme_chip_${pref.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Cloud Sync & Storage
        item {
            SettingsCard("Cloud Sync & Storage") {
                Text(
                    text = syncState.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onSyncNow,
                        enabled = !syncState.isSyncing,
                        modifier = Modifier.testTag("settings_sync_now_button")
                    ) {
                        Icon(Icons.Filled.CloudSync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sync Now")
                    }
                    OutlinedButton(onClick = onClearLocalCache) {
                        Text("Clear Cache")
                    }
                }
            }
        }

        // GitHub Repository & Auto-Updates
        item {
            SettingsCard("GitHub Connection & App Updates") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Connected Repo: ${settings.effectiveGithubOwner}/${settings.effectiveGithubRepo}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Installed: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.Code,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                when (val conn = updaterState.repoConnectionResult) {
                    is GitHubRepoConnectionResult.Connected -> {
                        Text(
                            text = "Verified public repo • Pages: ${conn.pagesUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is GitHubRepoConnectionResult.Failed -> {
                        Text(
                            text = conn.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    null -> Unit
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showConnectGitHubDialog = true },
                        modifier = Modifier.testTag("connect_github_repo_button")
                    ) {
                        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Connect GitHub Repo")
                    }
                    Button(
                        onClick = onCheckForUpdates,
                        enabled = !updaterState.isChecking,
                        modifier = Modifier.testTag("check_updates_button")
                    ) {
                        if (updaterState.isChecking) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Check Updates")
                    }
                }

                when (val res = updaterState.checkResult) {
                    is UpdateCheckResult.UpToDate -> {
                        Text(
                            text = "You are on the latest version (v${res.currentVersion}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    is UpdateCheckResult.Unavailable -> {
                        Text(
                            text = res.reason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    is UpdateCheckResult.UpdateAvailable -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Update Available: ${res.release.tagName}", style = MaterialTheme.typography.titleSmall)
                                Text(res.release.releaseNotes.take(280), style = MaterialTheme.typography.bodySmall)
                                Button(onClick = { onDownloadUpdate(res.release) }) {
                                    Text("Download & Verify APK")
                                }
                            }
                        }
                    }
                    null -> Unit
                }

                when (val dl = updaterState.downloadState) {
                    is ApkDownloadState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { dl.progressPercent / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("Downloading APK: ${dl.progressPercent}%", style = MaterialTheme.typography.labelSmall)
                    }
                    ApkDownloadState.Verifying -> {
                        Text("Verifying SHA-256 & signing certificate...", style = MaterialTheme.typography.labelSmall)
                    }
                    is ApkDownloadState.ReadyToInstall -> {
                        Text(
                            text = "Verified SHA-256: ${dl.sha256.take(18)}...",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Button(onClick = { onInstallApk(dl.apkFile) }) {
                            Text("Install Verified Update")
                        }
                    }
                    is ApkDownloadState.Failed -> {
                        Text(dl.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    null -> Unit
                }
            }
        }

        // Legal & Help
        item {
            SettingsCard("Help & Privacy") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showPrivacyDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Policy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Privacy Policy")
                    }
                    OutlinedButton(onClick = { showHelpDialog = true }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Help & FAQ")
                    }
                }
            }
        }

        // Account Danger Zone
        item {
            SettingsCard("Account") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { showSignOutDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Log Out")
                    }
                    Button(
                        onClick = { showDeleteAccountDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("delete_account_button")
                    ) {
                        Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Account")
                    }
                }
            }
        }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Edit Display Name") },
            text = {
                OutlinedTextField(
                    value = editingName,
                    onValueChange = { editingName = it },
                    label = { Text("Display Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateDisplayName(editingName)
                    showEditNameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign Out?") },
            text = { Text("Your synced resumes remain safely backed up in your Google account.") },
            confirmButton = {
                Button(onClick = {
                    showSignOutDialog = false
                    onSignOut(false)
                }) { Text("Sign Out") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showSignOutDialog = false
                    onSignOut(true)
                }) { Text("Sign Out & Clear Cache") }
            }
        )
    }

    if (showDeleteAccountDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteAccountDialog = false },
            title = { Text("Permanently Delete Account?") },
            text = {
                Text("This permanently deletes your profile, all cloud resumes, local resumes, and your Firebase Auth account. This cannot be undone.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteAccountDialog = false
                        onDeleteAccount()
                    }
                ) { Text("Delete Forever") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteAccountDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showConnectGitHubDialog) {
        AlertDialog(
            onDismissRequest = { showConnectGitHubDialog = false },
            title = { Text("Connect GitHub Repository") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter your public GitHub repository (owner/repo or full URL) for release updates. No login token required.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        label = { Text("GitHub Repository") },
                        placeholder = { Text("username/my-resume-android") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (settings.hasCustomGithubRepo) {
                        TextButton(onClick = {
                            onResetGitHubRepo()
                            showConnectGitHubDialog = false
                        }) {
                            Text("Reset to Build Default (${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO})")
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !updaterState.isVerifyingRepo,
                    onClick = {
                        onConnectGitHubRepo(repoInput)
                        showConnectGitHubDialog = false
                    }
                ) { Text("Verify & Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showConnectGitHubDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy — My Resume") },
            text = {
                Text(
                    "My Resume stores your resumes offline on your device in an account-isolated SQLite database and syncs them privately to your Google-authenticated Cloud Firestore path (students/{uid}/resumes). " +
                        "There are zero payments or subscriptions. Google AdMob displays banner ads, interstitial/rewarded ads on resume views and PDF exports, and optional rewarded ads for Pro layouts according to your consent setting. " +
                        "You can permanently delete your account and all cloud records at any time from this screen."
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } }
        )
    }

    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("Help & FAQ") },
            text = {
                Text(
                    "• Offline Editing: Every edit autosaves locally and syncs automatically when online.\n" +
                        "• Pre-Written Sentences: Tap 'Choose Pre-written' in Career Objective, Summary, Experience, Projects, or Skills for 1-tap curated wording.\n" +
                        "• 10 Unique Layouts: Every template has its own A4 structure, plus customizable Accent Color & Text Density under Options.\n" +
                        "• Ad-Supported Free Access: A short ad plays before viewing a resume PDF, downloading/sharing/printing, or using a Pro layout. Zero payments ever."
                )
            },
            confirmButton = { TextButton(onClick = { showHelpDialog = false }) { Text("Got it") } }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}
