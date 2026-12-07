package com.example.resumecraft.ui.screens

import android.app.Activity
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.ai.AiFeatureType
import com.example.resumecraft.data.local.UserSettings
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.premium.PremiumEntitlementState
import com.example.resumecraft.ui.viewmodel.AiUiState

@Composable
fun AiAssistantScreen(
    resumes: List<ResumeDocument>,
    selectedFeature: AiFeatureType,
    aiState: AiUiState,
    settings: UserSettings,
    premiumState: PremiumEntitlementState,
    adMobManager: AdMobManager,
    onSelectFeature: (AiFeatureType) -> Unit,
    onGrantAiConsent: (Boolean) -> Unit,
    onRunAi: (AiFeatureType, ResumeDocument?, String, String) -> Unit,
    onApplySuggestionToResume: (ResumeDocument, AiFeatureType, String) -> Unit,
    onGrantBonusCredits: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val isPremium = premiumState is PremiumEntitlementState.ActivePremium
    val dailyLimit = if (isPremium) UserSettings.PREMIUM_DAILY_AI_LIMIT else UserSettings.DEFAULT_FREE_DAILY_AI_LIMIT

    var selectedResumeId by remember(resumes) {
        mutableStateOf(resumes.firstOrNull()?.resumeId)
    }
    var resumeDropdownExpanded by remember { mutableStateOf(false) }
    var userInput by remember { mutableStateOf("") }
    var jobDescription by remember { mutableStateOf("") }
    var showConsentDialog by remember { mutableStateOf(false) }
    var editableDraft by remember { mutableStateOf("") }

    LaunchedEffect(aiState) {
        when (aiState) {
            is AiUiState.Streaming -> editableDraft = aiState.text
            is AiUiState.Success -> editableDraft = aiState.text
            else -> Unit
        }
    }

    LaunchedEffect(Unit) {
        adMobManager.preloadRewardedAd(context, settings.personalizedAdsConsent)
    }

    val attachedResume = resumes.firstOrNull { it.resumeId == selectedResumeId }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ai_assistant_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("AI Resume Assistant", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = "Powered by Firebase AI Logic • Truthful editing without fabricating facts",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            // Usage Quota & Privacy Banner
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Filled.Shield,
                            contentDescription = "Privacy minimized context",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Quota: ${settings.dailyAiCallsUsed}/$dailyLimit today (+${settings.bonusAiCredits} bonus) • Email/phone stripped before AI.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!isPremium) {
                        TextButton(
                            onClick = {
                                val activity = context as? Activity
                                if (activity != null) {
                                    adMobManager.showRewardedAd(
                                        activity = activity,
                                        onRewardEarned = onGrantBonusCredits,
                                        onUnavailable = { onMessage(it) }
                                    )
                                }
                            }
                        ) {
                            Icon(Icons.Filled.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+3 Credits")
                        }
                    }
                }
            }
        }

        // All 15 AI Features Selector
        item {
            Text("Choose AI Tool (15 Available)", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AiFeatureType.entries) { feature ->
                    FilterChip(
                        selected = selectedFeature == feature,
                        onClick = { onSelectFeature(feature) },
                        label = { Text(feature.title) },
                        leadingIcon = if (feature.isPremiumFeature && !isPremium) {
                            { Icon(Icons.Filled.Lock, contentDescription = "Premium", modifier = Modifier.size(14.dp)) }
                        } else null,
                        modifier = Modifier.testTag("ai_feature_${feature.name}")
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = selectedFeature.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Resume Context Selector
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Attached Resume Context", style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = attachedResume?.title ?: "None selected (using manual notes only)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box {
                            OutlinedButton(onClick = { resumeDropdownExpanded = true }) {
                                Text("Select")
                            }
                            DropdownMenu(
                                expanded = resumeDropdownExpanded,
                                onDismissRequest = { resumeDropdownExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("None (manual text only)") },
                                    onClick = { selectedResumeId = null; resumeDropdownExpanded = false }
                                )
                                resumes.forEach { doc ->
                                    DropdownMenuItem(
                                        text = { Text(doc.title) },
                                        onClick = { selectedResumeId = doc.resumeId; resumeDropdownExpanded = false }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        label = { Text("Your Text, Draft, or Target Role Notes") },
                        placeholder = { Text("Paste work duties, project notes, or draft text to refine...") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_user_input")
                    )

                    if (selectedFeature.requiresJobDescription) {
                        OutlinedTextField(
                            value = jobDescription,
                            onValueChange = { jobDescription = it },
                            label = { Text("Target Job Description") },
                            placeholder = { Text("Paste the job posting to analyze or tailor against...") },
                            minLines = 3,
                            maxLines = 7,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_job_description_input")
                        )
                    }

                    val lockedPremiumFeature = selectedFeature.isPremiumFeature && !isPremium
                    Button(
                        onClick = {
                            if (lockedPremiumFeature) {
                                onMessage("Upgrade to Premium to use ${selectedFeature.title}.")
                                return@Button
                            }
                            if (!settings.aiConsentGranted) {
                                showConsentDialog = true
                                return@Button
                            }
                            onRunAi(selectedFeature, attachedResume, userInput, jobDescription)
                        },
                        enabled = aiState !is AiUiState.Loading && aiState !is AiUiState.Streaming,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("ai_generate_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (aiState is AiUiState.Loading || aiState is AiUiState.Streaming) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Generating truthful suggestion...")
                        } else {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (lockedPremiumFeature) "Premium Tool — Locked" else "Generate with AI")
                        }
                    }
                }
            }
        }

        // Error State
        if (aiState is AiUiState.Error) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = if (aiState.isQuotaError) "AI Quota Reached" else "AI Assistant Unavailable",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = aiState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // AI-Generated Suggestion Review & Edit Card
        if (editableDraft.isNotBlank()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_suggestion_review_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "AI-GENERATED SUGGESTION • REVIEW & EDIT BEFORE APPLYING",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        OutlinedTextField(
                            value = editableDraft,
                            onValueChange = { editableDraft = it },
                            label = { Text("Editable Suggestion") },
                            minLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_editable_suggestion_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(editableDraft))
                                    onMessage("Copied reviewed suggestion to clipboard.")
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy")
                            }
                            if (attachedResume != null &&
                                (selectedFeature.canApplyToSummary || selectedFeature.canApplyToObjective)
                            ) {
                                Button(
                                    onClick = {
                                        onApplySuggestionToResume(attachedResume, selectedFeature, editableDraft)
                                        onMessage("Applied reviewed text to \"${attachedResume.title}\".")
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ai_apply_to_resume_button")
                                ) {
                                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Apply to Resume")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            title = { Text("AI Data Privacy Consent") },
            text = {
                Text(
                    "To generate tailored suggestions, ResumeCraft AI sends minimized resume context (education, experience, projects, and skills) to Google's Gemini API via Firebase AI Logic. Personal contact details (email, phone, address, links, and references) are automatically stripped before transmission. AI suggestions are always editable and never applied without your approval."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onGrantAiConsent(true)
                        showConsentDialog = false
                        onRunAi(selectedFeature, attachedResume, userInput, jobDescription)
                    },
                    modifier = Modifier.testTag("accept_ai_consent_button")
                ) { Text("I Consent & Continue") }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) { Text("Decline") }
            }
        )
    }
}
