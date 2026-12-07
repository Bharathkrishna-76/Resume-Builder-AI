package com.example.resumecraft.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.TemplateCatalog
import com.example.resumecraft.pdf.ResumePdfGenerator
import com.example.resumecraft.premium.PremiumEntitlementState
import com.example.resumecraft.ui.viewmodel.PdfPreviewUiState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResumePreviewPdfScreen(
    resume: ResumeDocument,
    pdfState: PdfPreviewUiState,
    pdfGenerator: ResumePdfGenerator,
    premiumState: PremiumEntitlementState,
    onGeneratePdf: () -> Unit,
    onSwitchTemplate: (String) -> Unit,
    onBack: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val isPremium = premiumState is PremiumEntitlementState.ActivePremium

    LaunchedEffect(resume.resumeId, resume.templateId, resume.revision) {
        onGeneratePdf()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("A4 PDF Preview & Export", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${resume.title} • ${TemplateCatalog.byId(resume.templateId).name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to editor")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onGeneratePdf,
                        modifier = Modifier.testTag("regenerate_pdf_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Regenerate PDF")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("pdf_preview_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Instant lossless template switcher
            item {
                Text("Switch Template (Preserves All Content)", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(TemplateCatalog.allTemplates) { template ->
                        val locked = template.isPremium && !isPremium
                        FilterChip(
                            selected = resume.templateId == template.id,
                            onClick = {
                                if (locked) {
                                    onMessage("${template.name} is a Premium template.")
                                } else {
                                    onSwitchTemplate(template.id)
                                }
                            },
                            label = { Text(template.name) },
                            leadingIcon = if (locked) {
                                { Icon(Icons.Filled.Lock, contentDescription = "Premium", modifier = Modifier.size(14.dp)) }
                            } else null
                        )
                    }
                }
            }

            // Export Actions (Share via FileProvider, Download/Save to app exports, Print via PrintManager)
            item {
                val generatedFile = pdfState.generated?.file
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = generatedFile != null && !pdfState.isGenerating,
                        onClick = {
                            generatedFile?.let { file ->
                                runCatching {
                                    val shareIntent = pdfGenerator.buildShareIntent(context, file, resume.title)
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Resume PDF"))
                                }.onFailure {
                                    onMessage("Unable to open share sheet: ${it.localizedMessage}")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_pdf_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share")
                    }
                    OutlinedButton(
                        enabled = generatedFile != null && !pdfState.isGenerating,
                        onClick = {
                            generatedFile?.let { src ->
                                runCatching {
                                    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
                                    val dst = File(exportsDir, src.name)
                                    src.copyTo(dst, overwrite = true)
                                    onMessage("PDF saved to app exports: ${dst.name}")
                                }.onFailure {
                                    onMessage("Failed to save PDF copy: ${it.localizedMessage}")
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("download_pdf_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save")
                    }
                    OutlinedButton(
                        enabled = generatedFile != null && !pdfState.isGenerating,
                        onClick = {
                            generatedFile?.let { file ->
                                val started = pdfGenerator.startPrintJob(context, file, resume.title)
                                if (!started) onMessage("Android Print service is unavailable on this device.")
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("print_pdf_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Print")
                    }
                }
            }

            if (pdfState.isGenerating) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Rendering selectable A4 PDF...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            } else if (!pdfState.errorMessage.isNullOrBlank()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = pdfState.errorMessage,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                pdfState.generated?.let { info ->
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Native Selectable A4 PDF Ready • ${info.pageCount} page(s) • ${info.file.length() / 1024} KB",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                itemsIndexed(pdfState.previewBitmaps) { idx, bitmap ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                    ) {
                        Column(modifier = Modifier.background(Color.White)) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Resume PDF Page ${idx + 1}",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(595f / 842f),
                                contentScale = ContentScale.Fit
                            )
                            Text(
                                text = "Page ${idx + 1} of ${pdfState.previewBitmaps.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF475569),
                                modifier = Modifier
                                    .align(Alignment.End)
                                    .padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
