package com.example.resumecraft.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.ads.ResumeCraftBannerAd
import com.example.resumecraft.domain.model.AccentSwatches
import com.example.resumecraft.domain.model.PdfFontScale
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumeStyleOptions
import com.example.resumecraft.domain.model.ResumeTemplate
import com.example.resumecraft.domain.model.TemplateCatalog
import com.example.resumecraft.domain.model.TemplateLayoutStyle

private enum class TemplateFilter(val label: String) {
    ALL("All 10"),
    FREE("Free (5)"),
    PRO("Pro Ad-Unlock (5)"),
    TWO_COLUMN("2-Column (3)"),
    ATS("ATS-Ready")
}

@Composable
fun TemplatesScreen(
    resumes: List<ResumeDocument>,
    styleOptions: ResumeStyleOptions,
    adMobManager: AdMobManager,
    personalizedAdsConsent: Boolean,
    onApplyTemplateToResume: (resumeId: String, templateId: String) -> Unit,
    onCreateWithTemplate: (templateId: String) -> Unit,
    onUnlockProTemplateWithAd: (template: ResumeTemplate, onUnlocked: () -> Unit) -> Unit,
    onUpdateAccentHex: (String) -> Unit,
    onUpdateFontScale: (PdfFontScale) -> Unit,
    onToggleShowDividers: (Boolean) -> Unit,
    onToggleUseSkillChips: (Boolean) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(TemplateFilter.ALL) }
    var templatePendingApply by remember { mutableStateOf<ResumeTemplate?>(null) }
    var showCustomizeSheet by remember { mutableStateOf(false) }

    val filteredTemplates = remember(selectedFilter) {
        when (selectedFilter) {
            TemplateFilter.ALL -> TemplateCatalog.allTemplates
            TemplateFilter.FREE -> TemplateCatalog.allTemplates.filter { !it.isPremium }
            TemplateFilter.PRO -> TemplateCatalog.allTemplates.filter { it.isPremium }
            TemplateFilter.TWO_COLUMN -> TemplateCatalog.allTemplates.filter { it.isTwoColumn }
            TemplateFilter.ATS -> TemplateCatalog.allTemplates.filter { it.isAtsOptimized }
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 166.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "10 Unique Resume Layouts",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Every template has its own A4 structure. Zero payments — Pro designs unlock per use with a short ad.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { showCustomizeSheet = true },
                        modifier = Modifier.testTag("templates_customize_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Options")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TemplateFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("template_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }
        }

        items(filteredTemplates, key = { it.id }) { template ->
            TemplateCard(
                template = template,
                accentOverrideHex = styleOptions.accentHexOverride,
                onSelect = {
                    if (template.isPremium) {
                        onUnlockProTemplateWithAd(template) {
                            templatePendingApply = template
                        }
                    } else {
                        templatePendingApply = template
                    }
                }
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Sponsored",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    ResumeCraftBannerAd(
                        adMobManager = adMobManager,
                        personalizedConsentGranted = personalizedAdsConsent
                    )
                }
            }
        }
    }

    templatePendingApply?.let { chosen ->
        AlertDialog(
            onDismissRequest = { templatePendingApply = null },
            title = { Text("Use ${chosen.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${chosen.layoutStyle.shortBadge} • ${chosen.layoutStyle.layoutDetail}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Apply this layout to an existing resume or create a new resume with it:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            templatePendingApply = null
                            onCreateWithTemplate(chosen.id)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create New Resume with ${chosen.name}")
                    }
                    if (resumes.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Or switch layout on an existing resume:", style = MaterialTheme.typography.labelMedium)
                        resumes.take(5).forEach { resume ->
                            OutlinedButton(
                                onClick = {
                                    templatePendingApply = null
                                    onApplyTemplateToResume(resume.resumeId, chosen.id)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(resume.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { templatePendingApply = null }) { Text("Cancel") }
            }
        )
    }

    if (showCustomizeSheet) {
        TemplateStyleOptionsDialog(
            styleOptions = styleOptions,
            onUpdateAccentHex = onUpdateAccentHex,
            onUpdateFontScale = onUpdateFontScale,
            onToggleShowDividers = onToggleShowDividers,
            onToggleUseSkillChips = onToggleUseSkillChips,
            onDismiss = { showCustomizeSheet = false }
        )
    }
}

@Composable
fun TemplateStyleOptionsDialog(
    styleOptions: ResumeStyleOptions,
    onUpdateAccentHex: (String) -> Unit,
    onUpdateFontScale: (PdfFontScale) -> Unit,
    onToggleShowDividers: (Boolean) -> Unit,
    onToggleUseSkillChips: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("PDF Layout & Style Options") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Accent Color Theme", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AccentSwatches.presets.forEach { swatch ->
                            val isSelected = (styleOptions.accentHexOverride ?: "").equals(swatch.hex, ignoreCase = true)
                            val circleColor = if (swatch.hex.isBlank()) MaterialTheme.colorScheme.surfaceVariant else Color(swatch.argb)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onUpdateAccentHex(swatch.hex) }
                                    .padding(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(circleColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Filled.Check,
                                            contentDescription = "Selected ${swatch.name}",
                                            tint = if (swatch.hex.isBlank()) MaterialTheme.colorScheme.onSurface else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = swatch.name.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Text Density / Size", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfFontScale.entries.forEach { scale ->
                            FilterChip(
                                selected = styleOptions.fontScale == scale,
                                onClick = { onUpdateFontScale(scale) },
                                label = { Text(scale.label) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Section Divider Lines", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Draw clean horizontal rules under headings",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = styleOptions.showDividers,
                        onCheckedChange = onToggleShowDividers
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Visual Skill Chips", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Render skills as pill badges in supported layouts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = styleOptions.useSkillChips,
                        onCheckedChange = onToggleUseSkillChips
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Apply Options") }
        }
    )
}

@Composable
private fun TemplateCard(
    template: ResumeTemplate,
    accentOverrideHex: String?,
    onSelect: () -> Unit
) {
    val resolvedAccent = remember(template.accentHex, accentOverrideHex) {
        if (!accentOverrideHex.isNullOrBlank()) {
            runCatching { Color(android.graphics.Color.parseColor(accentOverrideHex)) }
                .getOrElse { Color(template.accentHex) }
        } else {
            Color(template.accentHex)
        }
    }
    val secondaryColor = Color(template.secondaryHex)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("template_card_${template.id}")
            .clickable(onClick = onSelect),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
            ) {
                MiniA4TemplateArt(
                    template = template,
                    accent = resolvedAccent,
                    secondary = secondaryColor
                )

                // Layout style pill (bottom-left)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xD9111827),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = template.layoutStyle.shortBadge,
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                // Free / Pro Ad badge (top-right)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (template.isPremium) Color(0xFFB45309) else Color(0xFF0F766E),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (template.isPremium) Icons.Filled.PlayCircleOutline else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = if (template.isPremium) "PRO • AD" else "FREE",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = template.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = template.recommendedFor,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = template.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onSelect,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = if (template.isPremium) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text(if (template.isPremium) "Watch Ad to Use" else "Use Layout")
            }
        }
    }
}

/**
 * Distinct miniature A4 architectural diagram matching each template's real PDF layout.
 */
@Composable
private fun MiniA4TemplateArt(
    template: ResumeTemplate,
    accent: Color,
    secondary: Color
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val lineDark = Color(0xFF334155)
        val lineLight = Color(0xFFCBD5E1)
        val softTint = accent.copy(alpha = 0.12f)

        drawRect(Color.White)

        when (template.layoutStyle) {
            TemplateLayoutStyle.CLASSIC_SERIF_CENTERED -> {
                // Centered name + subtitle + double horizontal rule
                drawRoundRect(lineDark, Offset(w * 0.25f, h * 0.08f), Size(w * 0.50f, h * 0.045f), CornerRadius(2f, 2f))
                drawRoundRect(lineLight, Offset(w * 0.30f, h * 0.145f), Size(w * 0.40f, h * 0.02f), CornerRadius(2f, 2f))
                drawLine(accent, Offset(w * 0.10f, h * 0.20f), Offset(w * 0.90f, h * 0.20f), strokeWidth = 3f)
                drawLine(accent, Offset(w * 0.10f, h * 0.22f), Offset(w * 0.90f, h * 0.22f), strokeWidth = 1f)
                var y = h * 0.28f
                repeat(3) {
                    drawRoundRect(accent, Offset(w * 0.10f, y), Size(w * 0.28f, h * 0.024f), CornerRadius(1f, 1f))
                    drawLine(lineLight, Offset(w * 0.10f, y + h * 0.036f), Offset(w * 0.90f, y + h * 0.036f), strokeWidth = 1.2f)
                    drawRoundRect(lineLight, Offset(w * 0.10f, y + h * 0.055f), Size(w * 0.78f, h * 0.018f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.10f, y + h * 0.088f), Size(w * 0.68f, h * 0.018f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.10f, y + h * 0.120f), Size(w * 0.72f, h * 0.018f), CornerRadius(1f, 1f))
                    y += h * 0.21f
                }
            }

            TemplateLayoutStyle.SPLIT_HEADER_STRIPE -> {
                // Top accent bar + left name / right contact split
                drawRect(accent, Offset.Zero, Size(w, h * 0.035f))
                drawRoundRect(accent, Offset(w * 0.08f, h * 0.08f), Size(w * 0.44f, h * 0.045f), CornerRadius(2f, 2f))
                drawRoundRect(secondary, Offset(w * 0.08f, h * 0.14f), Size(w * 0.30f, h * 0.02f), CornerRadius(2f, 2f))
                // Right stacked contacts
                repeat(3) { i ->
                    drawRoundRect(lineLight, Offset(w * 0.66f, h * (0.08f + i * 0.032f)), Size(w * 0.26f, h * 0.017f), CornerRadius(1f, 1f))
                }
                drawLine(lineLight, Offset(w * 0.08f, h * 0.21f), Offset(w * 0.92f, h * 0.21f), strokeWidth = 1.5f)
                var y = h * 0.26f
                repeat(3) {
                    // Left vertical pill marker + heading
                    drawRoundRect(accent, Offset(w * 0.08f, y), Size(w * 0.025f, h * 0.035f), CornerRadius(2f, 2f))
                    drawRoundRect(accent, Offset(w * 0.13f, y + h * 0.006f), Size(w * 0.28f, h * 0.022f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.08f, y + h * 0.055f), Size(w * 0.82f, h * 0.018f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.08f, y + h * 0.088f), Size(w * 0.72f, h * 0.018f), CornerRadius(1f, 1f))
                    y += h * 0.21f
                }
            }

            TemplateLayoutStyle.CAMPUS_BANNER_CHIPS -> {
                // Rounded tinted header card + left stripe + contact pills
                drawRoundRect(softTint, Offset(w * 0.07f, h * 0.06f), Size(w * 0.86f, h * 0.19f), CornerRadius(10f, 10f))
                drawRoundRect(accent, Offset(w * 0.07f, h * 0.06f), Size(w * 0.032f, h * 0.19f), CornerRadius(4f, 4f))
                drawRoundRect(accent, Offset(w * 0.14f, h * 0.095f), Size(w * 0.48f, h * 0.038f), CornerRadius(2f, 2f))
                // Mini contact pills
                drawRoundRect(Color.White, Offset(w * 0.14f, h * 0.17f), Size(w * 0.24f, h * 0.04f), CornerRadius(6f, 6f))
                drawRoundRect(Color.White, Offset(w * 0.41f, h * 0.17f), Size(w * 0.22f, h * 0.04f), CornerRadius(6f, 6f))
                // Sections + skill chips row
                drawCircle(accent, radius = 4f, center = Offset(w * 0.10f, h * 0.33f))
                drawRoundRect(accent, Offset(w * 0.15f, h * 0.318f), Size(w * 0.28f, h * 0.022f), CornerRadius(1f, 1f))
                drawRoundRect(lineLight, Offset(w * 0.09f, h * 0.37f), Size(w * 0.80f, h * 0.018f), CornerRadius(1f, 1f))
                drawRoundRect(lineLight, Offset(w * 0.09f, h * 0.405f), Size(w * 0.70f, h * 0.018f), CornerRadius(1f, 1f))
                // Skill chip pills
                drawCircle(accent, radius = 4f, center = Offset(w * 0.10f, h * 0.51f))
                drawRoundRect(accent, Offset(w * 0.15f, h * 0.498f), Size(w * 0.22f, h * 0.022f), CornerRadius(1f, 1f))
                val chipWidths = listOf(0.20f, 0.24f, 0.18f, 0.22f)
                var cx = w * 0.09f
                chipWidths.forEach { cw ->
                    drawRoundRect(softTint, Offset(cx, h * 0.55f), Size(w * cw, h * 0.045f), CornerRadius(8f, 8f))
                    cx += w * (cw + 0.03f)
                    if (cx > w * 0.72f) cx = w * 0.09f
                }
                drawRoundRect(lineLight, Offset(w * 0.09f, h * 0.67f), Size(w * 0.80f, h * 0.018f), CornerRadius(1f, 1f))
                drawRoundRect(lineLight, Offset(w * 0.09f, h * 0.71f), Size(w * 0.68f, h * 0.018f), CornerRadius(1f, 1f))
            }

            TemplateLayoutStyle.TIMELINE_MODERN -> {
                // Header + shaded contact bar + vertical timeline rail with circular nodes
                drawRoundRect(accent, Offset(w * 0.08f, h * 0.06f), Size(w * 0.52f, h * 0.045f), CornerRadius(2f, 2f))
                drawRoundRect(softTint, Offset(w * 0.08f, h * 0.135f), Size(w * 0.84f, h * 0.05f), CornerRadius(4f, 4f))
                // Vertical timeline line
                val railX = w * 0.14f
                drawLine(accent.copy(alpha = 0.45f), Offset(railX, h * 0.27f), Offset(railX, h * 0.84f), strokeWidth = 2.2f)
                val nodes = listOf(0.28f, 0.46f, 0.64f, 0.80f)
                nodes.forEach { ny ->
                    drawCircle(accent, radius = 5f, center = Offset(railX, h * ny))
                    drawCircle(Color.White, radius = 2.2f, center = Offset(railX, h * ny))
                    drawRoundRect(lineDark, Offset(w * 0.22f, h * (ny - 0.012f)), Size(w * 0.42f, h * 0.022f), CornerRadius(1f, 1f))
                    drawRoundRect(softTint, Offset(w * 0.74f, h * (ny - 0.014f)), Size(w * 0.18f, h * 0.028f), CornerRadius(3f, 3f))
                    drawRoundRect(lineLight, Offset(w * 0.22f, h * (ny + 0.028f)), Size(w * 0.66f, h * 0.016f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.22f, h * (ny + 0.056f)), Size(w * 0.56f, h * 0.016f), CornerRadius(1f, 1f))
                }
            }

            TemplateLayoutStyle.SWISS_LEFT_LABEL_GRID -> {
                // Minimal header + horizontal rule + Left Labels / Right Content grid
                drawRoundRect(lineDark, Offset(w * 0.08f, h * 0.07f), Size(w * 0.50f, h * 0.045f), CornerRadius(1f, 1f))
                drawRoundRect(lineLight, Offset(w * 0.08f, h * 0.135f), Size(w * 0.72f, h * 0.017f), CornerRadius(1f, 1f))
                drawLine(lineDark, Offset(w * 0.08f, h * 0.19f), Offset(w * 0.92f, h * 0.19f), strokeWidth = 2f)
                var y = h * 0.25f
                repeat(4) {
                    // Left narrow label
                    drawRoundRect(accent, Offset(w * 0.08f, y), Size(w * 0.18f, h * 0.022f), CornerRadius(1f, 1f))
                    // Right wide content
                    drawRoundRect(lineDark, Offset(w * 0.34f, y), Size(w * 0.42f, h * 0.020f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.34f, y + h * 0.035f), Size(w * 0.56f, h * 0.016f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.34f, y + h * 0.065f), Size(w * 0.48f, h * 0.016f), CornerRadius(1f, 1f))
                    drawLine(lineLight, Offset(w * 0.08f, y + h * 0.115f), Offset(w * 0.92f, y + h * 0.115f), strokeWidth = 1f)
                    y += h * 0.155f
                }
            }

            TemplateLayoutStyle.EXECUTIVE_SLATE_GOLD -> {
                // Dark full-bleed banner + gold bar + gold-bordered summary box
                drawRect(accent, Offset.Zero, Size(w, h * 0.22f))
                drawRect(secondary, Offset(0f, h * 0.21f), Size(w, h * 0.016f))
                drawRoundRect(Color.White, Offset(w * 0.08f, h * 0.065f), Size(w * 0.55f, h * 0.042f), CornerRadius(2f, 2f))
                drawRoundRect(secondary.copy(alpha = 0.85f), Offset(w * 0.08f, h * 0.125f), Size(w * 0.34f, h * 0.022f), CornerRadius(2f, 2f))
                // Callout summary card
                drawRoundRect(softTint, Offset(w * 0.08f, h * 0.27f), Size(w * 0.84f, h * 0.13f), CornerRadius(4f, 4f))
                drawRect(secondary, Offset(w * 0.08f, h * 0.27f), Size(w * 0.022f, h * 0.13f))
                drawRoundRect(lineLight, Offset(w * 0.14f, h * 0.305f), Size(w * 0.72f, h * 0.018f), CornerRadius(1f, 1f))
                drawRoundRect(lineLight, Offset(w * 0.14f, h * 0.340f), Size(w * 0.62f, h * 0.018f), CornerRadius(1f, 1f))
                // Executive sections with gold short underline
                var y = h * 0.46f
                repeat(2) {
                    drawRoundRect(accent, Offset(w * 0.08f, y), Size(w * 0.30f, h * 0.024f), CornerRadius(1f, 1f))
                    drawLine(secondary, Offset(w * 0.08f, y + h * 0.036f), Offset(w * 0.28f, y + h * 0.036f), strokeWidth = 2.5f)
                    drawLine(lineLight, Offset(w * 0.29f, y + h * 0.036f), Offset(w * 0.92f, y + h * 0.036f), strokeWidth = 1f)
                    drawRoundRect(lineLight, Offset(w * 0.08f, y + h * 0.06f), Size(w * 0.82f, h * 0.018f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.08f, y + h * 0.095f), Size(w * 0.70f, h * 0.018f), CornerRadius(1f, 1f))
                    y += h * 0.20f
                }
            }

            TemplateLayoutStyle.CORPORATE_BOXED_BARS -> {
                // Left edge corporate bar + full-width shaded section bars
                drawRect(accent, Offset.Zero, Size(w * 0.045f, h))
                drawRoundRect(secondary, Offset(w * 0.10f, h * 0.06f), Size(w * 0.50f, h * 0.045f), CornerRadius(2f, 2f))
                drawRoundRect(accent, Offset(w * 0.10f, h * 0.12f), Size(w * 0.34f, h * 0.022f), CornerRadius(2f, 2f))
                drawLine(accent, Offset(w * 0.10f, h * 0.18f), Offset(w * 0.92f, h * 0.18f), strokeWidth = 2f)
                var y = h * 0.23f
                repeat(3) {
                    drawRect(softTint, Offset(w * 0.10f, y), Size(w * 0.82f, h * 0.05f))
                    drawRect(accent, Offset(w * 0.10f, y), Size(w * 0.022f, h * 0.05f))
                    drawRoundRect(accent, Offset(w * 0.15f, y + h * 0.014f), Size(w * 0.28f, h * 0.020f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.10f, y + h * 0.072f), Size(w * 0.80f, h * 0.018f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.10f, y + h * 0.105f), Size(w * 0.68f, h * 0.018f), CornerRadius(1f, 1f))
                    y += h * 0.21f
                }
            }

            TemplateLayoutStyle.DEV_DARK_LEFT_SIDEBAR -> {
                // TRUE 2-COLUMN: Full-height dark charcoal left sidebar + emerald border
                val darkBg = Color(0xFF0F172A)
                val sideW = w * 0.34f
                drawRect(darkBg, Offset.Zero, Size(sideW, h))
                drawRect(accent, Offset(sideW - 2f, 0f), Size(3f, h))
                // Circular monogram in sidebar
                drawCircle(accent, radius = w * 0.075f, center = Offset(sideW / 2f, h * 0.12f))
                // Sidebar monospace tag chips
                var sy = h * 0.26f
                repeat(5) {
                    drawRoundRect(Color(0xFF1E293B), Offset(w * 0.04f, sy), Size(sideW - w * 0.08f, h * 0.042f), CornerRadius(3f, 3f))
                    drawRoundRect(accent.copy(alpha = 0.8f), Offset(w * 0.06f, sy + h * 0.014f), Size(sideW * 0.55f, h * 0.014f), CornerRadius(1f, 1f))
                    sy += h * 0.095f
                }
                // Main white column
                val mx = sideW + w * 0.06f
                drawRoundRect(lineDark, Offset(mx, h * 0.07f), Size(w * 0.45f, h * 0.042f), CornerRadius(2f, 2f))
                drawRoundRect(accent, Offset(mx, h * 0.13f), Size(w * 0.30f, h * 0.02f), CornerRadius(1f, 1f))
                drawLine(accent, Offset(mx, h * 0.18f), Offset(w * 0.93f, h * 0.18f), strokeWidth = 2f)
                var my = h * 0.24f
                repeat(3) {
                    drawRoundRect(accent, Offset(mx, my), Size(w * 0.25f, h * 0.022f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(mx, my + h * 0.045f), Size(w * 0.52f, h * 0.018f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(mx, my + h * 0.078f), Size(w * 0.44f, h * 0.018f), CornerRadius(1f, 1f))
                    my += h * 0.20f
                }
            }

            TemplateLayoutStyle.CREATIVE_RIGHT_RAIL -> {
                // TRUE 2-COLUMN: Soft tinted RIGHT sidebar + top dual-color accent stripe
                val splitX = w * 0.66f
                drawRect(softTint, Offset(splitX, 0f), Size(w - splitX, h))
                drawRect(accent, Offset.Zero, Size(splitX, h * 0.032f))
                drawRect(secondary, Offset(splitX, 0f), Size(w - splitX, h * 0.032f))
                // Left narrative column
                drawRoundRect(accent, Offset(w * 0.07f, h * 0.08f), Size(w * 0.46f, h * 0.048f), CornerRadius(2f, 2f))
                drawRoundRect(accent, Offset(w * 0.07f, h * 0.15f), Size(w * 0.18f, h * 0.014f), CornerRadius(2f, 2f))
                var ly = h * 0.23f
                repeat(3) {
                    drawRoundRect(accent, Offset(w * 0.07f, ly), Size(w * 0.24f, h * 0.022f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.07f, ly + h * 0.045f), Size(w * 0.52f, h * 0.018f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.07f, ly + h * 0.078f), Size(w * 0.45f, h * 0.018f), CornerRadius(1f, 1f))
                    ly += h * 0.20f
                }
                // Right rail with skill rating dots
                val rx = splitX + w * 0.045f
                var ry = h * 0.12f
                repeat(6) {
                    drawRoundRect(secondary.copy(alpha = 0.7f), Offset(rx, ry), Size(w * 0.18f, h * 0.016f), CornerRadius(1f, 1f))
                    for (d in 0 until 4) {
                        drawCircle(
                            color = if (d < 3) accent else lineLight,
                            radius = 2.5f,
                            center = Offset(rx + d * 8f + 3f, ry + h * 0.04f)
                        )
                    }
                    ry += h * 0.11f
                }
            }

            TemplateLayoutStyle.ELEGANT_TEAL_FOLIO -> {
                // Monogram circle centered top header + 2-column warm tinted left rail below
                val headerBottom = h * 0.24f
                drawCircle(softTint, radius = w * 0.075f, center = Offset(w / 2f, h * 0.085f))
                drawCircle(accent, radius = w * 0.075f, center = Offset(w / 2f, h * 0.085f), style = Stroke(width = 2f))
                drawRoundRect(lineDark, Offset(w * 0.26f, h * 0.165f), Size(w * 0.48f, h * 0.032f), CornerRadius(2f, 2f))
                drawLine(accent, Offset(w * 0.06f, headerBottom), Offset(w * 0.94f, headerBottom), strokeWidth = 2f)

                val colSplit = w * 0.35f
                drawRect(softTint, Offset(0f, headerBottom), Size(colSplit, h - headerBottom))
                drawLine(accent.copy(alpha = 0.4f), Offset(colSplit, headerBottom), Offset(colSplit, h), strokeWidth = 1.2f)

                var ly = headerBottom + h * 0.06f
                repeat(4) {
                    drawRoundRect(accent, Offset(w * 0.05f, ly), Size(w * 0.22f, h * 0.018f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(w * 0.05f, ly + h * 0.035f), Size(w * 0.25f, h * 0.015f), CornerRadius(1f, 1f))
                    ly += h * 0.14f
                }
                var ry = headerBottom + h * 0.06f
                val rx = colSplit + w * 0.05f
                repeat(3) {
                    drawRoundRect(accent, Offset(rx, ry), Size(w * 0.26f, h * 0.022f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(rx, ry + h * 0.045f), Size(w * 0.52f, h * 0.017f), CornerRadius(1f, 1f))
                    drawRoundRect(lineLight, Offset(rx, ry + h * 0.078f), Size(w * 0.46f, h * 0.017f), CornerRadius(1f, 1f))
                    ry += h * 0.20f
                }
            }
        }
    }
}
