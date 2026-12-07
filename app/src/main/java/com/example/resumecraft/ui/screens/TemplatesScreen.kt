package com.example.resumecraft.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumeTemplate
import com.example.resumecraft.domain.model.TemplateCatalog
import com.example.resumecraft.premium.PremiumEntitlementState
import com.example.resumecraft.ui.components.AdMobBannerSlot

@Composable
fun TemplatesScreen(
    resumes: List<ResumeDocument>,
    premiumState: PremiumEntitlementState,
    adMobManager: AdMobManager,
    personalizedAdsConsent: Boolean,
    onApplyTemplate: (resumeId: String, templateId: String) -> Unit,
    onCreateWithTemplate: (templateId: String) -> Unit,
    onOpenPremiumSettings: () -> Unit
) {
    var filterMode by remember { mutableStateOf("ALL") } // ALL, FREE, PREMIUM
    var previewTemplate by remember { mutableStateOf<ResumeTemplate?>(null) }
    val isPremiumUser = premiumState is PremiumEntitlementState.ActivePremium

    val templates = remember(filterMode) {
        when (filterMode) {
            "FREE" -> TemplateCatalog.allTemplates.filter { !it.isPremium }
            "PREMIUM" -> TemplateCatalog.allTemplates.filter { it.isPremium }
            else -> TemplateCatalog.allTemplates
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("templates_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(text = "Resume Templates", style = MaterialTheme.typography.headlineMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "10 A4 multi-page templates. Switch designs anytime without losing resume data. ATS-friendly formatting improves parseability, though no template can guarantee ATS selection or job placement.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = filterMode == "ALL",
                    onClick = { filterMode = "ALL" },
                    label = { Text("All (10)") }
                )
                FilterChip(
                    selected = filterMode == "FREE",
                    onClick = { filterMode = "FREE" },
                    label = { Text("Free (5)") }
                )
                FilterChip(
                    selected = filterMode == "PREMIUM",
                    onClick = { filterMode = "PREMIUM" },
                    label = { Text("Premium (5)") }
                )
            }
        }

        items(templates.chunked(2)) { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { template ->
                    TemplateThumbnailCard(
                        template = template,
                        isUnlocked = !template.isPremium || isPremiumUser,
                        modifier = Modifier.weight(1f),
                        onClick = { previewTemplate = template }
                    )
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        item {
            AdMobBannerSlot(
                adMobManager = adMobManager,
                personalizedConsentGranted = personalizedAdsConsent,
                isPremiumUser = isPremiumUser
            )
        }
    }

    previewTemplate?.let { template ->
        TemplatePreviewDialog(
            template = template,
            resumes = resumes,
            isUnlocked = !template.isPremium || isPremiumUser,
            onDismiss = { previewTemplate = null },
            onApplyToExisting = { resumeId ->
                onApplyTemplate(resumeId, template.id)
                previewTemplate = null
            },
            onCreateNew = {
                onCreateWithTemplate(template.id)
                previewTemplate = null
            },
            onOpenPremium = {
                previewTemplate = null
                onOpenPremiumSettings()
            }
        )
    }
}

@Composable
private fun TemplateThumbnailCard(
    template: ResumeTemplate,
    isUnlocked: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val accent = Color(template.accentHex)
    Card(
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag("template_card_${template.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // A4 Mini Document Mockup Thumbnail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.74f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
            ) {
                MiniA4TemplateArt(template = template, accent = accent)
                // Badge overlay
                Surface(
                    color = if (template.isPremium) Color(0xFFD97706) else Color(0xFF0D9488),
                    shape = RoundedCornerShape(bottomStart = 8.dp),
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (template.isPremium) {
                            Icon(
                                imageVector = if (isUnlocked) Icons.Filled.WorkspacePremium else Icons.Filled.Lock,
                                contentDescription = "Premium template",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                        }
                        Text(
                            text = if (template.isPremium) "PRO" else "FREE",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = template.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (template.isAtsOptimized) {
                    Icon(
                        imageVector = Icons.Filled.Verified,
                        contentDescription = "ATS Friendly",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "ATS • ${template.recommendedFor}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = template.recommendedFor,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniA4TemplateArt(template: ResumeTemplate, accent: Color) {
    val isExecutive = template.id == "executive_professional" || template.id == "modern_corporate"
    Column(modifier = Modifier.fillMaxSize()) {
        if (isExecutive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .background(accent)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.fillMaxWidth(0.55f).height(6.dp).clip(RoundedCornerShape(2.dp)).background(Color.White))
                    Box(Modifier.fillMaxWidth(0.38f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.7f)))
                }
            }
        }
        if (template.isTwoColumn) {
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(42.dp)
                        .background(accent.copy(alpha = 0.14f))
                        .padding(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(Modifier.fillMaxWidth().height(5.dp).background(accent, RoundedCornerShape(2.dp)))
                    repeat(5) {
                        Box(Modifier.fillMaxWidth(0.85f).height(3.dp).background(Color(0xFF94A3B8), RoundedCornerShape(2.dp)))
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (!isExecutive) {
                        Box(Modifier.fillMaxWidth(0.75f).height(6.dp).background(accent, RoundedCornerShape(2.dp)))
                    }
                    repeat(3) {
                        Box(Modifier.fillMaxWidth(0.45f).height(4.dp).background(accent.copy(alpha = 0.8f), RoundedCornerShape(2.dp)))
                        Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFFCBD5E1), RoundedCornerShape(2.dp)))
                        Box(Modifier.fillMaxWidth(0.9f).height(3.dp).background(Color(0xFFCBD5E1), RoundedCornerShape(2.dp)))
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (!isExecutive) {
                    Box(Modifier.fillMaxWidth(0.62f).height(7.dp).background(accent, RoundedCornerShape(2.dp)))
                    Box(Modifier.fillMaxWidth(0.45f).height(3.5.dp).background(Color(0xFF94A3B8), RoundedCornerShape(2.dp)))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(accent.copy(alpha = 0.6f)))
                }
                repeat(4) {
                    Box(Modifier.fillMaxWidth(0.4f).height(4.dp).background(accent, RoundedCornerShape(2.dp)))
                    Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFFCBD5E1), RoundedCornerShape(2.dp)))
                    Box(Modifier.fillMaxWidth(0.88f).height(3.dp).background(Color(0xFFCBD5E1), RoundedCornerShape(2.dp)))
                }
            }
        }
    }
}

@Composable
private fun TemplatePreviewDialog(
    template: ResumeTemplate,
    resumes: List<ResumeDocument>,
    isUnlocked: Boolean,
    onDismiss: () -> Unit,
    onApplyToExisting: (String) -> Unit,
    onCreateNew: () -> Unit,
    onOpenPremium: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(template.name, modifier = Modifier.weight(1f))
                if (template.isPremium) {
                    Icon(
                        Icons.Filled.WorkspacePremium,
                        contentDescription = "Premium",
                        tint = Color(0xFFD97706)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                ) {
                    MiniA4TemplateArt(template = template, accent = Color(template.accentHex))
                }
                Text(template.description, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Layout: ${if (template.isTwoColumn) "Two-Column A4" else "Single-Column A4"} • ${if (template.isAtsOptimized) "ATS-Friendly Structure" else "Editorial Layout"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!isUnlocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "This is a Premium template. Verify or upgrade your subscription in Profile to apply it, or choose any of the 5 Free ATS templates.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else if (resumes.isNotEmpty()) {
                    Text(
                        text = "Apply to an existing resume (preserves all content):",
                        style = MaterialTheme.typography.titleSmall
                    )
                    resumes.take(4).forEach { doc ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onApplyToExisting(doc.resumeId) }
                                .padding(vertical = 6.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                doc.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isUnlocked) {
                Button(onClick = onOpenPremium) { Text("View Premium") }
            } else {
                Button(onClick = onCreateNew) { Text("New Resume with Template") }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
