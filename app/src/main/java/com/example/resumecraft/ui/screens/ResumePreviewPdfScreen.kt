package com.example.resumecraft.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.domain.model.PdfFontScale
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumeStyleOptions
import com.example.resumecraft.domain.model.ResumeTemplate
import com.example.resumecraft.domain.model.TemplateCatalog
import com.example.resumecraft.pdf.GeneratedPdfResult
import com.example.resumecraft.pdf.ResumePdfGenerator
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResumePreviewPdfScreen(
    resume: ResumeDocument,
    styleOptions: ResumeStyleOptions,
    adMobManager: AdMobManager,
    personalizedAdsConsent: Boolean,
    onSwitchTemplate: (String) -> Unit,
    onUnlockProTemplateWithAd: (template: ResumeTemplate, onUnlocked: () -> Unit) -> Unit,
    onRecordDownloadAd: (actionLabel: String) -> Unit,
    onUpdateAccentHex: (String) -> Unit,
    onUpdateFontScale: (PdfFontScale) -> Unit,
    onToggleShowDividers: (Boolean) -> Unit,
    onToggleUseSkillChips: (Boolean) -> Unit,
    onMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findPreviewActivity() }
    val scope = rememberCoroutineScope()
    val currentTemplate = remember(resume.templateId) { TemplateCatalog.byId(resume.templateId) }

    var isRendering by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }
    var pdfResult by remember { mutableStateOf<GeneratedPdfResult?>(null) }
    var pageBitmaps by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var renderError by remember { mutableStateOf<String?>(null) }
    var showStyleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(resume.resumeId, resume.updatedAtMillis, resume.templateId, styleOptions) {
        isRendering = true
        renderError = null
        val gen = ResumePdfGenerator.generatePdf(
            context = context,
            resume = resume,
            template = currentTemplate,
            styleOptions = styleOptions
        )
        gen.onSuccess { result ->
            pdfResult = result
            val rendered = ResumePdfGenerator.renderPdfPreviewBitmaps(result.file, scale = 1.65f)
            rendered.onSuccess { bitmaps ->
                pageBitmaps.forEach { it.recycle() }
                pageBitmaps = bitmaps
            }.onFailure { err ->
                renderError = err.localizedMessage ?: "Failed to render PDF preview."
            }
        }.onFailure { err ->
            renderError = err.localizedMessage ?: "Failed to generate PDF."
        }
        isRendering = false
    }

    DisposableEffect(Unit) {
        onDispose {
            pageBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    fun runAdGatedExport(actionLabel: String, action: () -> Unit) {
        if (isExporting) return
        isExporting = true
        adMobManager.showResumeDownloadAd(
            activity = activity,
            personalizedConsentGranted = personalizedAdsConsent,
            onProceed = { adShown ->
                if (adShown) {
                    onRecordDownloadAd("$actionLabel • ${resume.title}")
                }
                isExporting = false
                action()
            },
            onStatusMessage = { msg -> onMessage(msg) }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(resume.title, maxLines = 1)
                        Text(
                            text = "${currentTemplate.name} (${currentTemplate.layoutStyle.shortBadge}) • ${pdfResult?.pageCount ?: 1} page(s)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("preview_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showStyleDialog = true },
                        modifier = Modifier.testTag("preview_customize_button")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Customize PDF layout options")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val file = pdfResult?.file ?: return@Button
                                runAdGatedExport("Download PDF") {
                                    scope.launch {
                                        val saved = ResumePdfGenerator.savePdfToDownloads(context, file, resume.title)
                                        saved.onSuccess {
                                            onMessage("Saved to Downloads/MyResume/${resume.title}.pdf")
                                        }.onFailure {
                                            onMessage(it.localizedMessage ?: "Failed to save PDF.")
                                        }
                                    }
                                }
                            },
                            enabled = pdfResult != null && !isRendering && !isExporting,
                            modifier = Modifier
                                .weight(1.35f)
                                .testTag("save_pdf_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isExporting) "Loading Ad..." else "Download PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                val file = pdfResult?.file ?: return@OutlinedButton
                                runAdGatedExport("Share PDF") {
                                    runCatching {
                                        context.startActivity(ResumePdfGenerator.buildSharePdfIntent(context, file, resume.title))
                                    }.onFailure {
                                        onMessage(it.localizedMessage ?: "Unable to share PDF.")
                                    }
                                }
                            },
                            enabled = pdfResult != null && !isRendering && !isExporting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_pdf_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = {
                                val file = pdfResult?.file ?: return@OutlinedButton
                                runAdGatedExport("Print PDF") {
                                    ResumePdfGenerator.launchPrintJob(context, file, resume.title)
                                }
                            },
                            enabled = pdfResult != null && !isRendering && !isExporting,
                            modifier = Modifier.testTag("print_pdf_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = "Print PDF", modifier = Modifier.size(18.dp))
                        }
                    }
                    Text(
                        text = "Ad-supported export: a short ad plays before each Download, Share, or Print.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Quick template switcher bar (all 10 unique layouts)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TemplateCatalog.allTemplates.forEach { tpl ->
                    FilterChip(
                        selected = resume.templateId == tpl.id,
                        onClick = {
                            if (tpl.isPremium && resume.templateId != tpl.id) {
                                onUnlockProTemplateWithAd(tpl) {
                                    onSwitchTemplate(tpl.id)
                                }
                            } else {
                                onSwitchTemplate(tpl.id)
                            }
                        },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (tpl.isPremium) {
                                    Icon(
                                        Icons.Filled.PlayCircleOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(tpl.name)
                            }
                        }
                    )
                }
            }

            when {
                isRendering -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Rendering ${currentTemplate.name} A4 PDF...")
                        }
                    }
                }

                renderError != null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(renderError ?: "Error", color = MaterialTheme.colorScheme.error)
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(pageBitmaps) { index, bitmap ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                            ) {
                                Column {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "Resume PDF Page ${index + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(ResumePdfGenerator.A4_WIDTH.toFloat() / ResumePdfGenerator.A4_HEIGHT.toFloat())
                                    )
                                    Text(
                                        text = "Page ${index + 1} of ${pageBitmaps.size} • ${currentTemplate.layoutStyle.shortBadge} • A4 Export Ready",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStyleDialog) {
        TemplateStyleOptionsDialog(
            styleOptions = styleOptions,
            onUpdateAccentHex = onUpdateAccentHex,
            onUpdateFontScale = onUpdateFontScale,
            onToggleShowDividers = onToggleShowDividers,
            onToggleUseSkillChips = onToggleUseSkillChips,
            onDismiss = { showStyleDialog = false }
        )
    }
}

private tailrec fun Context.findPreviewActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPreviewActivity()
    else -> null
}
