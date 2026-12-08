package com.example.resumecraft.pdf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumeSectionType
import com.example.resumecraft.domain.model.ResumeStyleOptions
import com.example.resumecraft.domain.model.ResumeTemplate
import com.example.resumecraft.domain.model.TemplateCatalog
import com.example.resumecraft.domain.model.TemplateLayoutStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class GeneratedPdfResult(
    val file: File,
    val pageCount: Int,
    val fileSizeBytes: Long
)

object ResumePdfGenerator {
    const val A4_WIDTH = 595
    const val A4_HEIGHT = 842

    suspend fun generatePdf(
        context: Context,
        resume: ResumeDocument,
        template: ResumeTemplate = TemplateCatalog.byId(resume.templateId),
        styleOptions: ResumeStyleOptions = ResumeStyleOptions(),
        outputFile: File? = null
    ): Result<GeneratedPdfResult> = withContext(Dispatchers.IO) {
        val targetFile = outputFile ?: buildCachePdfFile(context, resume)
        var pdfDocument: PdfDocument? = null
        try {
            targetFile.parentFile?.mkdirs()
            val engine = UniqueLayoutPdfEngine(template, styleOptions)
            pdfDocument = engine.render(resume)
            FileOutputStream(targetFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
            val pages = pdfDocument.pages.size
            Result.success(
                GeneratedPdfResult(
                    file = targetFile,
                    pageCount = pages,
                    fileSizeBytes = targetFile.length()
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { pdfDocument?.close() }
        }
    }

    suspend fun renderPdfPreviewBitmaps(
        pdfFile: File,
        scale: Float = 1.6f
    ): Result<List<Bitmap>> = withContext(Dispatchers.IO) {
        if (!pdfFile.exists() || pdfFile.length() == 0L) {
            return@withContext Result.failure(IllegalArgumentException("PDF file does not exist."))
        }
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val bitmaps = mutableListOf<Bitmap>()
            for (i in 0 until renderer.pageCount) {
                renderer.openPage(i).use { page ->
                    val width = (page.width * scale).toInt().coerceAtLeast(1)
                    val height = (page.height * scale).toInt().coerceAtLeast(1)
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmaps.add(bitmap)
                }
            }
            Result.success(bitmaps)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }

    suspend fun savePdfToDownloads(
        context: Context,
        sourcePdf: File,
        displayName: String
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val safeName = sanitizeFileName(displayName).let {
                if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf"
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/MyResume")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Could not create download entry."))
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourcePdf).use { input -> input.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success(uri)
            } else {
                val exportsDir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS), "MyResume")
                    .apply { mkdirs() }
                val dest = File(exportsDir, safeName)
                sourcePdf.copyTo(dest, overwrite = true)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", dest)
                Result.success(uri)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun buildSharePdfIntent(context: Context, pdfFile: File, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "$title - Resume PDF")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(shareIntent, "Share Resume PDF")
    }

    fun launchPrintJob(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(sanitizeFileName(jobName) + ".pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                try {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination?.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback?.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }

    private fun buildCachePdfFile(context: Context, resume: ResumeDocument): File {
        val dir = File(context.cacheDir, "pdfs").apply { mkdirs() }
        val safeTitle = sanitizeFileName(resume.title.ifBlank { "My_Resume" })
        return File(dir, "${safeTitle}_${resume.templateId}.pdf")
    }

    private fun sanitizeFileName(raw: String): String =
        raw.trim()
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_')
            .ifBlank { "My_Resume" }
            .take(64)
}

/**
 * Virtual multi-page A4 canvas engine supporting 10 genuinely distinct resume architectures:
 * - Single-column classic serif, split-header stripe, campus banner, timeline rail, Swiss 2-col label grid
 * - Executive slate & gold banner, corporate left-stripe boxed bars
 * - True full-height 2-column layouts (dark left sidebar, violet right rail, monogram teal folio)
 */
private class UniqueLayoutPdfEngine(
    private val template: ResumeTemplate,
    private val options: ResumeStyleOptions
) {
    private val style: TemplateLayoutStyle = template.layoutStyle
    private val scale: Float = options.fontScale.multiplier

    private val primaryColor: Int = resolvePrimaryColor()
    private val secondaryColor: Int = template.secondaryHex.toInt()
    private val tintColor: Int = blendWithWhite(primaryColor, 0.90f)
    private val softTintColor: Int = blendWithWhite(primaryColor, 0.94f)
    private val darkTextColor: Int = Color.rgb(20, 27, 38)
    private val mutedTextColor: Int = Color.rgb(88, 99, 117)
    private val lightRuleColor: Int = Color.rgb(218, 224, 232)

    private val useSerifHeadings: Boolean =
        style == TemplateLayoutStyle.CLASSIC_SERIF_CENTERED ||
            style == TemplateLayoutStyle.EXECUTIVE_SLATE_GOLD ||
            style == TemplateLayoutStyle.ELEGANT_TEAL_FOLIO

    private val useSerifBody: Boolean = style == TemplateLayoutStyle.CLASSIC_SERIF_CENTERED

    private val headingFamily: Typeface = if (useSerifHeadings) Typeface.SERIF else Typeface.SANS_SERIF
    private val bodyFamily: Typeface = if (useSerifBody) Typeface.SERIF else Typeface.SANS_SERIF

    private class VirtualPage {
        val commands = mutableListOf<(Canvas) -> Unit>()
    }

    private val pages = mutableListOf(VirtualPage())

    private fun ensurePage(index: Int): VirtualPage {
        while (pages.size <= index) {
            pages.add(VirtualPage())
        }
        return pages[index]
    }

    private inner class ColumnCursor(
        val left: Float,
        val right: Float,
        topOnPage0: Float,
        val topOnNextPages: Float,
        val bottom: Float = ResumePdfGenerator.A4_HEIGHT - 36f
    ) {
        var pageIndex: Int = 0
        var y: Float = topOnPage0
        val width: Float get() = (right - left).coerceAtLeast(40f)

        fun ensureSpace(heightNeeded: Float) {
            if (y + heightNeeded > bottom) {
                pageIndex++
                ensurePage(pageIndex)
                y = topOnNextPages
            }
        }

        fun draw(block: (Canvas) -> Unit) {
            ensurePage(pageIndex).commands.add(block)
        }

        fun advance(dy: Float) {
            y += dy
        }
    }

    fun render(resume: ResumeDocument): PdfDocument {
        when (style) {
            TemplateLayoutStyle.DEV_DARK_LEFT_SIDEBAR -> layoutDarkLeftSidebar(resume)
            TemplateLayoutStyle.CREATIVE_RIGHT_RAIL -> layoutCreativeRightRail(resume)
            TemplateLayoutStyle.ELEGANT_TEAL_FOLIO -> layoutElegantTealFolio(resume)
            TemplateLayoutStyle.SWISS_LEFT_LABEL_GRID -> layoutSwissLeftLabelGrid(resume)
            else -> layoutSingleColumnVariant(resume)
        }

        val pdf = PdfDocument()
        val totalPages = pages.size
        pages.forEachIndexed { idx, virtualPage ->
            val pageInfo = PdfDocument.PageInfo.Builder(
                ResumePdfGenerator.A4_WIDTH,
                ResumePdfGenerator.A4_HEIGHT,
                idx + 1
            ).create()
            val page = pdf.startPage(pageInfo)
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // Draw recurring per-page chrome (sidebars, stripes, page numbers)
            drawPageChrome(canvas, idx, totalPages)

            // Replay column drawing commands
            virtualPage.commands.forEach { cmd -> cmd(canvas) }

            pdf.finishPage(page)
        }
        return pdf
    }

    private fun drawPageChrome(canvas: Canvas, pageIndex: Int, totalPages: Int) {
        val w = ResumePdfGenerator.A4_WIDTH.toFloat()
        val h = ResumePdfGenerator.A4_HEIGHT.toFloat()

        when (style) {
            TemplateLayoutStyle.SPLIT_HEADER_STRIPE -> {
                if (pageIndex == 0) {
                    val p = fillPaint(primaryColor)
                    canvas.drawRect(0f, 0f, w, 8f, p)
                }
            }
            TemplateLayoutStyle.CORPORATE_BOXED_BARS -> {
                canvas.drawRect(0f, 0f, 11f, h, fillPaint(primaryColor))
            }
            TemplateLayoutStyle.DEV_DARK_LEFT_SIDEBAR -> {
                val sidebarBg = Color.rgb(15, 23, 42)
                canvas.drawRect(0f, 0f, 192f, h, fillPaint(sidebarBg))
                canvas.drawRect(190f, 0f, 193f, h, fillPaint(primaryColor))
            }
            TemplateLayoutStyle.CREATIVE_RIGHT_RAIL -> {
                canvas.drawRect(402f, 0f, w, h, fillPaint(softTintColor))
                canvas.drawRect(401f, 0f, 403f, h, fillPaint(blendWithWhite(primaryColor, 0.70f)))
                if (pageIndex == 0) {
                    canvas.drawRect(0f, 0f, 402f, 8f, fillPaint(primaryColor))
                    canvas.drawRect(402f, 0f, w, 8f, fillPaint(secondaryColor))
                }
            }
            TemplateLayoutStyle.ELEGANT_TEAL_FOLIO -> {
                val startY = if (pageIndex == 0) 118f else 0f
                canvas.drawRect(0f, startY, 196f, h, fillPaint(softTintColor))
                canvas.drawLine(196f, startY, 196f, h, strokePaint(blendWithWhite(primaryColor, 0.72f), 0.9f))
            }
            else -> Unit
        }

        if (totalPages > 1) {
            val footerPaint = textPaint(bodyFamily, Typeface.NORMAL, 7.8f * scale, mutedTextColor).apply {
                textAlign = Paint.Align.RIGHT
            }
            canvas.drawText(
                "Page ${pageIndex + 1} of $totalPages",
                w - 28f,
                h - 14f,
                footerPaint
            )
        }
    }

    // =========================================================================
    // 1. SINGLE-COLUMN VARIANTS (Templates 1, 2, 3, 4, 6, 7)
    // =========================================================================
    private fun layoutSingleColumnVariant(resume: ResumeDocument) {
        val leftMargin = when (style) {
            TemplateLayoutStyle.CORPORATE_BOXED_BARS -> 38f
            TemplateLayoutStyle.TIMELINE_MODERN -> 38f
            else -> 38f
        }
        val rightMargin = ResumePdfGenerator.A4_WIDTH - 36f
        val cursor = ColumnCursor(
            left = leftMargin,
            right = rightMargin,
            topOnPage0 = 36f,
            topOnNextPages = 38f
        )

        drawSingleColumnHeader(cursor, resume)

        val orderedKeys = resume.payload.sectionOrder.ifEmpty { ResumeSectionType.defaultOrder }
        orderedKeys.forEach { key ->
            val section = ResumeSectionType.fromKey(key) ?: return@forEach
            renderSectionInColumn(
                cursor = cursor,
                resume = resume,
                section = section,
                onDarkSurface = false,
                timelineMode = style == TemplateLayoutStyle.TIMELINE_MODERN,
                compactRail = false
            )
        }
    }

    private fun drawSingleColumnHeader(cursor: ColumnCursor, resume: ResumeDocument) {
        val p = resume.payload.personalInformation
        val fullName = p.fullName.ifBlank { resume.title.ifBlank { "Your Name" } }
        val subtitle = p.professionalTitle.trim()
        val contacts = listOf(p.email, p.phone, p.location).filter { it.isNotBlank() }
        val links = listOf(p.linkedIn, p.github, p.portfolio, p.website).filter { it.isNotBlank() }

        when (style) {
            TemplateLayoutStyle.CLASSIC_SERIF_CENTERED -> {
                val centerX = (cursor.left + cursor.right) / 2f
                val namePaint = textPaint(headingFamily, Typeface.BOLD, 21f * scale, darkTextColor).apply {
                    textAlign = Paint.Align.CENTER
                }
                cursor.advance(18f)
                val yName = cursor.y
                cursor.draw { it.drawText(fullName.uppercase(), centerX, yName, namePaint) }
                cursor.advance(14f * scale)

                if (subtitle.isNotBlank()) {
                    val subPaint = textPaint(headingFamily, Typeface.ITALIC, 10.5f * scale, mutedTextColor).apply {
                        textAlign = Paint.Align.CENTER
                    }
                    val ySub = cursor.y
                    cursor.draw { it.drawText(subtitle, centerX, ySub, subPaint) }
                    cursor.advance(13f * scale)
                }

                val allContact = (contacts + links).joinToString("  •  ")
                if (allContact.isNotBlank()) {
                    val cPaint = textPaint(bodyFamily, Typeface.NORMAL, 8.6f * scale, mutedTextColor)
                    wrapText(allContact, cPaint, cursor.width).forEach { line ->
                        val yL = cursor.y
                        val centered = Paint(cPaint).apply { textAlign = Paint.Align.CENTER }
                        cursor.draw { it.drawText(line, centerX, yL, centered) }
                        cursor.advance(11.5f * scale)
                    }
                }
                cursor.advance(4f)
                val ruleY = cursor.y
                cursor.draw { canvas ->
                    canvas.drawLine(cursor.left, ruleY, cursor.right, ruleY, strokePaint(primaryColor, 2.0f))
                    canvas.drawLine(cursor.left, ruleY + 3.5f, cursor.right, ruleY + 3.5f, strokePaint(primaryColor, 0.7f))
                }
                cursor.advance(14f)
            }

            TemplateLayoutStyle.SPLIT_HEADER_STRIPE -> {
                val startY = cursor.y + 8f
                val leftWidth = cursor.width * 0.58f
                val namePaint = textPaint(headingFamily, Typeface.BOLD, 20f * scale, primaryColor)
                val subPaint = textPaint(bodyFamily, Typeface.BOLD, 10.5f * scale, secondaryColor)
                val rightContactPaint = textPaint(bodyFamily, Typeface.NORMAL, 8.4f * scale, mutedTextColor).apply {
                    textAlign = Paint.Align.RIGHT
                }

                var leftY = startY + 12f
                wrapText(fullName, namePaint, leftWidth).forEach { line ->
                    val yl = leftY
                    cursor.draw { it.drawText(line, cursor.left, yl, namePaint) }
                    leftY += 22f * scale
                }
                if (subtitle.isNotBlank()) {
                    wrapText(subtitle, subPaint, leftWidth).forEach { line ->
                        val yl = leftY
                        cursor.draw { it.drawText(line, cursor.left, yl, subPaint) }
                        leftY += 13f * scale
                    }
                }

                var rightY = startY + 6f
                (contacts + links.take(2)).forEach { line ->
                    val yr = rightY
                    cursor.draw { it.drawText(line.take(42), cursor.right, yr, rightContactPaint) }
                    rightY += 11.5f * scale
                }

                cursor.y = maxOf(leftY, rightY) + 6f
                val lineY = cursor.y
                cursor.draw {
                    it.drawLine(cursor.left, lineY, cursor.right, lineY, strokePaint(lightRuleColor, 1.0f))
                }
                cursor.advance(12f)
            }

            TemplateLayoutStyle.CAMPUS_BANNER_CHIPS -> {
                val namePaint = textPaint(headingFamily, Typeface.BOLD, 19.5f * scale, primaryColor)
                val subPaint = textPaint(bodyFamily, Typeface.NORMAL, 10.2f * scale, darkTextColor)
                val pillPaint = textPaint(bodyFamily, Typeface.NORMAL, 8.2f * scale, secondaryColor)

                val topY = cursor.y - 6f
                val innerLeft = cursor.left + 16f
                val innerRight = cursor.right - 14f
                val nameLines = wrapText(fullName, namePaint, innerRight - innerLeft)
                val subLines = if (subtitle.isNotBlank()) wrapText(subtitle, subPaint, innerRight - innerLeft) else emptyList()
                val contactItems = (contacts + links.take(2)).filter { it.isNotBlank() }

                val estimatedHeight = 18f + (nameLines.size * 22f * scale) +
                    (subLines.size * 13f * scale) + (if (contactItems.isNotEmpty()) 26f else 6f)
                val boxRect = RectF(cursor.left, topY, cursor.right, topY + estimatedHeight)

                cursor.draw { canvas ->
                    canvas.drawRoundRect(boxRect, 10f, 10f, fillPaint(softTintColor))
                    val barRect = RectF(cursor.left, topY, cursor.left + 5.5f, topY + estimatedHeight)
                    canvas.drawRoundRect(barRect, 4f, 4f, fillPaint(primaryColor))
                }

                var cy = topY + 24f
                nameLines.forEach { line ->
                    val yLine = cy
                    cursor.draw { it.drawText(line, innerLeft, yLine, namePaint) }
                    cy += 21f * scale
                }
                subLines.forEach { line ->
                    val yLine = cy
                    cursor.draw { it.drawText(line, innerLeft, yLine, subPaint) }
                    cy += 13f * scale
                }
                if (contactItems.isNotEmpty()) {
                    cy += 4f
                    var cx = innerLeft
                    contactItems.forEach { item ->
                        val label = item.take(32)
                        val chipW = pillPaint.measureText(label) + 12f
                        if (cx + chipW <= innerRight) {
                            val chipRect = RectF(cx, cy - 10f, cx + chipW, cy + 4f)
                            val xText = cx + 6f
                            val yText = cy
                            cursor.draw { canvas ->
                                canvas.drawRoundRect(chipRect, 6f, 6f, fillPaint(Color.WHITE))
                                canvas.drawRoundRect(chipRect, 6f, 6f, strokePaint(blendWithWhite(primaryColor, 0.70f), 0.7f))
                                canvas.drawText(label, xText, yText, pillPaint)
                            }
                            cx += chipW + 6f
                        }
                    }
                }
                cursor.y = topY + estimatedHeight + 14f
            }

            TemplateLayoutStyle.TIMELINE_MODERN -> {
                val namePaint = textPaint(headingFamily, Typeface.BOLD, 21f * scale, primaryColor)
                val subPaint = textPaint(bodyFamily, Typeface.NORMAL, 10.5f * scale, darkTextColor)
                cursor.advance(14f)
                val yName = cursor.y
                cursor.draw { it.drawText(fullName, cursor.left, yName, namePaint) }
                cursor.advance(15f * scale)
                if (subtitle.isNotBlank()) {
                    val ySub = cursor.y
                    cursor.draw { it.drawText(subtitle, cursor.left, ySub, subPaint) }
                    cursor.advance(12f * scale)
                }
                val barTop = cursor.y
                val barBottom = barTop + 20f
                val contactText = (contacts + links.take(2)).joinToString("  |  ")
                val cPaint = textPaint(bodyFamily, Typeface.NORMAL, 8.3f * scale, secondaryColor)
                cursor.draw { canvas ->
                    canvas.drawRoundRect(
                        RectF(cursor.left, barTop, cursor.right, barBottom),
                        5f, 5f,
                        fillPaint(tintColor)
                    )
                    if (contactText.isNotBlank()) {
                        canvas.drawText(
                            ellipsizeToWidth(contactText, cPaint, cursor.width - 16f),
                            cursor.left + 8f,
                            barTop + 13f,
                            cPaint
                        )
                    }
                }
                cursor.y = barBottom + 14f
            }

            TemplateLayoutStyle.EXECUTIVE_SLATE_GOLD -> {
                val goldAccent = secondaryColor
                val bannerHeight = 104f
                val w = ResumePdfGenerator.A4_WIDTH.toFloat()
                val namePaint = textPaint(headingFamily, Typeface.BOLD, 22f * scale, Color.WHITE)
                val subPaint = textPaint(bodyFamily, Typeface.BOLD, 10.5f * scale, blendWithWhite(goldAccent, 0.35f))
                val cPaint = textPaint(bodyFamily, Typeface.NORMAL, 8.4f * scale, Color.rgb(226, 232, 240))

                cursor.draw { canvas ->
                    canvas.drawRect(0f, 0f, w, bannerHeight, fillPaint(primaryColor))
                    canvas.drawRect(0f, bannerHeight - 4f, w, bannerHeight, fillPaint(goldAccent))
                    canvas.drawText(fullName, cursor.left, 42f, namePaint)
                    if (subtitle.isNotBlank()) {
                        canvas.drawText(subtitle.uppercase(), cursor.left, 61f, subPaint)
                    }
                    val contactLine = (contacts + links.take(2)).joinToString("   •   ")
                    if (contactLine.isNotBlank()) {
                        canvas.drawText(
                            ellipsizeToWidth(contactLine, cPaint, cursor.width),
                            cursor.left,
                            82f,
                            cPaint
                        )
                    }
                }
                cursor.y = bannerHeight + 18f
            }

            TemplateLayoutStyle.CORPORATE_BOXED_BARS -> {
                val namePaint = textPaint(headingFamily, Typeface.BOLD, 21f * scale, secondaryColor)
                val subPaint = textPaint(bodyFamily, Typeface.BOLD, 10.5f * scale, primaryColor)
                val cPaint = textPaint(bodyFamily, Typeface.NORMAL, 8.5f * scale, mutedTextColor)

                cursor.advance(12f)
                val yName = cursor.y
                cursor.draw { it.drawText(fullName, cursor.left, yName, namePaint) }
                cursor.advance(15f * scale)
                if (subtitle.isNotBlank()) {
                    val ySub = cursor.y
                    cursor.draw { it.drawText(subtitle, cursor.left, ySub, subPaint) }
                    cursor.advance(13f * scale)
                }
                val contactLine = (contacts + links).joinToString("  •  ")
                if (contactLine.isNotBlank()) {
                    wrapText(contactLine, cPaint, cursor.width).forEach { line ->
                        val yl = cursor.y
                        cursor.draw { it.drawText(line, cursor.left, yl, cPaint) }
                        cursor.advance(11f * scale)
                    }
                }
                val lineY = cursor.y + 3f
                cursor.draw {
                    it.drawLine(cursor.left, lineY, cursor.right, lineY, strokePaint(primaryColor, 1.5f))
                }
                cursor.y = lineY + 14f
            }

            else -> Unit
        }
    }

    // =========================================================================
    // 2. SWISS LEFT-LABEL GRID (Template 5: modern_minimal)
    // =========================================================================
    private fun layoutSwissLeftLabelGrid(resume: ResumeDocument) {
        val leftEdge = 36f
        val labelRight = 152f
        val contentLeft = 168f
        val rightEdge = ResumePdfGenerator.A4_WIDTH - 36f

        val headerCursor = ColumnCursor(leftEdge, rightEdge, 38f, 38f)
        val p = resume.payload.personalInformation
        val fullName = p.fullName.ifBlank { resume.title.ifBlank { "Your Name" } }
        val namePaint = textPaint(Typeface.SANS_SERIF, Typeface.BOLD, 22f * scale, primaryColor)
        val subPaint = textPaint(Typeface.SANS_SERIF, Typeface.NORMAL, 10.5f * scale, mutedTextColor)
        val cPaint = textPaint(Typeface.SANS_SERIF, Typeface.NORMAL, 8.4f * scale, mutedTextColor)

        headerCursor.advance(14f)
        val yName = headerCursor.y
        headerCursor.draw { it.drawText(fullName, leftEdge, yName, namePaint) }
        headerCursor.advance(15f * scale)
        if (p.professionalTitle.isNotBlank()) {
            val ySub = headerCursor.y
            headerCursor.draw { it.drawText(p.professionalTitle, leftEdge, ySub, subPaint) }
            headerCursor.advance(13f * scale)
        }
        val contacts = listOf(p.email, p.phone, p.location, p.linkedIn, p.github, p.portfolio, p.website)
            .filter { it.isNotBlank() }
            .joinToString("   /   ")
        if (contacts.isNotBlank()) {
            wrapText(contacts, cPaint, rightEdge - leftEdge).forEach { line ->
                val yl = headerCursor.y
                headerCursor.draw { it.drawText(line, leftEdge, yl, cPaint) }
                headerCursor.advance(11f * scale)
            }
        }
        headerCursor.advance(6f)
        val ruleY = headerCursor.y
        headerCursor.draw {
            it.drawLine(leftEdge, ruleY, rightEdge, ruleY, strokePaint(primaryColor, 1.4f))
        }
        val startBodyY = ruleY + 16f

        val contentCursor = ColumnCursor(contentLeft, rightEdge, startBodyY, 40f)
        val labelPaint = textPaint(Typeface.SANS_SERIF, Typeface.BOLD, 8.6f * scale, primaryColor)

        val orderedKeys = resume.payload.sectionOrder.ifEmpty { ResumeSectionType.defaultOrder }
        orderedKeys.forEach { key ->
            val section = ResumeSectionType.fromKey(key) ?: return@forEach
            if (!hasSectionContent(resume, section)) return@forEach

            contentCursor.ensureSpace(36f)
            val sectionTopY = contentCursor.y
            val sectionPage = contentCursor.pageIndex

            // Draw left uppercase label aligned with section top on the exact same page
            ensurePage(sectionPage).commands.add { canvas ->
                val labelLines = wrapText(section.label.uppercase(), labelPaint, labelRight - leftEdge)
                var ly = sectionTopY + 9f
                labelLines.forEach { line ->
                    canvas.drawText(line, leftEdge, ly, labelPaint)
                    ly += 11f * scale
                }
            }

            renderSectionBodyOnly(
                cursor = contentCursor,
                resume = resume,
                section = section,
                onDarkSurface = false,
                timelineMode = false,
                compactRail = false
            )

            if (options.showDividers) {
                contentCursor.advance(4f)
                val dividerY = contentCursor.y
                val divPage = contentCursor.pageIndex
                ensurePage(divPage).commands.add { canvas ->
                    canvas.drawLine(leftEdge, dividerY, rightEdge, dividerY, strokePaint(lightRuleColor, 0.75f))
                }
                contentCursor.advance(12f)
            } else {
                contentCursor.advance(10f)
            }
        }
    }

    // =========================================================================
    // 3. DEVELOPER DARK LEFT SIDEBAR (Template 8: it_developer)
    // =========================================================================
    private fun layoutDarkLeftSidebar(resume: ResumeDocument) {
        val sidebar = ColumnCursor(left = 18f, right = 176f, topOnPage0 = 32f, topOnNextPages = 32f)
        val main = ColumnCursor(left = 212f, right = ResumePdfGenerator.A4_WIDTH - 28f, topOnPage0 = 36f, topOnNextPages = 36f)

        val p = resume.payload.personalInformation
        val fullName = p.fullName.ifBlank { resume.title.ifBlank { "Your Name" } }
        val initials = extractInitials(fullName)

        // Sidebar monospace initials badge
        val badgeCenterX = (sidebar.left + sidebar.right) / 2f
        val badgeCenterY = sidebar.y + 22f
        val initialsPaint = textPaint(Typeface.MONOSPACE, Typeface.BOLD, 16f * scale, Color.WHITE).apply {
            textAlign = Paint.Align.CENTER
        }
        sidebar.draw { canvas ->
            canvas.drawCircle(badgeCenterX, badgeCenterY, 24f, fillPaint(primaryColor))
            canvas.drawCircle(badgeCenterX, badgeCenterY, 24f, strokePaint(Color.rgb(52, 211, 153), 1.5f))
            canvas.drawText(initials, badgeCenterX, badgeCenterY + 6f, initialsPaint)
        }
        sidebar.y = badgeCenterY + 38f

        // Sidebar Contact
        drawSidebarContactBlock(sidebar, resume, onDarkSurface = true, monospaceLinks = true)

        // Sidebar Sections (Skills, Languages, Certifications)
        val sidebarSections = listOf(
            ResumeSectionType.SKILLS,
            ResumeSectionType.LANGUAGES,
            ResumeSectionType.CERTIFICATIONS
        )
        sidebarSections.forEach { section ->
            renderSectionInColumn(
                cursor = sidebar,
                resume = resume,
                section = section,
                onDarkSurface = true,
                timelineMode = false,
                compactRail = true
            )
        }

        // Main Column Header (Name + Role)
        val namePaint = textPaint(Typeface.SANS_SERIF, Typeface.BOLD, 21f * scale, darkTextColor)
        val subPaint = textPaint(Typeface.MONOSPACE, Typeface.BOLD, 10f * scale, primaryColor)
        main.advance(14f)
        wrapText(fullName, namePaint, main.width).forEach { line ->
            val yL = main.y
            main.draw { it.drawText(line, main.left, yL, namePaint) }
            main.advance(22f * scale)
        }
        if (p.professionalTitle.isNotBlank()) {
            wrapText("> ${p.professionalTitle}", subPaint, main.width).forEach { line ->
                val yL = main.y
                main.draw { it.drawText(line, main.left, yL, subPaint) }
                main.advance(14f * scale)
            }
        }
        val hrY = main.y + 2f
        main.draw { it.drawLine(main.left, hrY, main.right, hrY, strokePaint(primaryColor, 1.8f)) }
        main.y = hrY + 14f

        // Main Column Sections (respecting user sectionOrder, skipping ones placed in sidebar)
        val mainOrder = resume.payload.sectionOrder.ifEmpty { ResumeSectionType.defaultOrder }
        mainOrder.forEach { key ->
            val section = ResumeSectionType.fromKey(key) ?: return@forEach
            if (section in sidebarSections) return@forEach
            renderSectionInColumn(
                cursor = main,
                resume = resume,
                section = section,
                onDarkSurface = false,
                timelineMode = false,
                compactRail = false
            )
        }
    }

    // =========================================================================
    // 4. CREATIVE VIOLET RIGHT RAIL (Template 9: creative_professional)
    // =========================================================================
    private fun layoutCreativeRightRail(resume: ResumeDocument) {
        val main = ColumnCursor(left = 32f, right = 384f, topOnPage0 = 32f, topOnNextPages = 32f)
        val rightRail = ColumnCursor(left = 418f, right = ResumePdfGenerator.A4_WIDTH - 20f, topOnPage0 = 32f, topOnNextPages = 32f)

        val p = resume.payload.personalInformation
        val fullName = p.fullName.ifBlank { resume.title.ifBlank { "Your Name" } }

        // Main Column Expressive Header
        val namePaint = textPaint(Typeface.SANS_SERIF, Typeface.BOLD, 23f * scale, primaryColor)
        val subPaint = textPaint(Typeface.SANS_SERIF, Typeface.BOLD, 10.5f * scale, secondaryColor)
        main.advance(16f)
        wrapText(fullName, namePaint, main.width).forEach { line ->
            val yL = main.y
            main.draw { it.drawText(line, main.left, yL, namePaint) }
            main.advance(24f * scale)
        }
        if (p.professionalTitle.isNotBlank()) {
            wrapText(p.professionalTitle.uppercase(), subPaint, main.width).forEach { line ->
                val yL = main.y
                main.draw { it.drawText(line, main.left, yL, subPaint) }
                main.advance(13f * scale)
            }
        }
        val accentBarY = main.y + 4f
        main.draw {
            it.drawRoundRect(RectF(main.left, accentBarY, main.left + 64f, accentBarY + 3.5f), 2f, 2f, fillPaint(primaryColor))
        }
        main.y = accentBarY + 16f

        // Right Rail: Contact + Skills (with rating dots) + Awards + Certifications + Languages
        drawSidebarContactBlock(rightRail, resume, onDarkSurface = false, monospaceLinks = false)

        val railSections = listOf(
            ResumeSectionType.SKILLS,
            ResumeSectionType.CERTIFICATIONS,
            ResumeSectionType.LANGUAGES,
            ResumeSectionType.AWARDS,
            ResumeSectionType.ACHIEVEMENTS
        )
        railSections.forEach { section ->
            renderSectionInColumn(
                cursor = rightRail,
                resume = resume,
                section = section,
                onDarkSurface = false,
                timelineMode = false,
                compactRail = true
            )
        }

        // Main Left Column: Narrative sections
        val mainOrder = resume.payload.sectionOrder.ifEmpty { ResumeSectionType.defaultOrder }
        mainOrder.forEach { key ->
            val section = ResumeSectionType.fromKey(key) ?: return@forEach
            if (section in railSections) return@forEach
            renderSectionInColumn(
                cursor = main,
                resume = resume,
                section = section,
                onDarkSurface = false,
                timelineMode = false,
                compactRail = false
            )
        }
    }

    // =========================================================================
    // 5. ELEGANT TEAL FOLIO WITH MONOGRAM HEADER (Template 10: elegant_two_column)
    // =========================================================================
    private fun layoutElegantTealFolio(resume: ResumeDocument) {
        val w = ResumePdfGenerator.A4_WIDTH.toFloat()
        val p = resume.payload.personalInformation
        val fullName = p.fullName.ifBlank { resume.title.ifBlank { "Your Name" } }
        val initials = extractInitials(fullName)

        // Full-width Serif Monogram Header on Page 0 (y = 0..118)
        ensurePage(0).commands.add { canvas ->
            val cx = w / 2f
            // Monogram circle
            canvas.drawCircle(cx, 34f, 18f, fillPaint(softTintColor))
            canvas.drawCircle(cx, 34f, 18f, strokePaint(primaryColor, 1.5f))
            val monoPaint = textPaint(Typeface.SERIF, Typeface.BOLD, 12.5f * scale, primaryColor).apply {
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(initials, cx, 39f, monoPaint)

            val namePaint = textPaint(Typeface.SERIF, Typeface.BOLD, 19.5f * scale, darkTextColor).apply {
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(fullName, cx, 75f, namePaint)

            if (p.professionalTitle.isNotBlank()) {
                val subPaint = textPaint(Typeface.SANS_SERIF, Typeface.NORMAL, 9.6f * scale, primaryColor).apply {
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(p.professionalTitle.uppercase(), cx, 93f, subPaint)
            }
            canvas.drawLine(28f, 118f, w - 28f, 118f, strokePaint(primaryColor, 1.4f))
        }

        val leftRail = ColumnCursor(left = 20f, right = 180f, topOnPage0 = 136f, topOnNextPages = 32f)
        val rightMain = ColumnCursor(left = 216f, right = w - 28f, topOnPage0 = 136f, topOnNextPages = 32f)

        drawSidebarContactBlock(leftRail, resume, onDarkSurface = false, monospaceLinks = false)

        val leftSections = listOf(
            ResumeSectionType.EDUCATION,
            ResumeSectionType.SKILLS,
            ResumeSectionType.LANGUAGES,
            ResumeSectionType.CERTIFICATIONS
        )
        leftSections.forEach { section ->
            renderSectionInColumn(
                cursor = leftRail,
                resume = resume,
                section = section,
                onDarkSurface = false,
                timelineMode = false,
                compactRail = true
            )
        }

        val mainOrder = resume.payload.sectionOrder.ifEmpty { ResumeSectionType.defaultOrder }
        mainOrder.forEach { key ->
            val section = ResumeSectionType.fromKey(key) ?: return@forEach
            if (section in leftSections) return@forEach
            renderSectionInColumn(
                cursor = rightMain,
                resume = resume,
                section = section,
                onDarkSurface = false,
                timelineMode = false,
                compactRail = false
            )
        }
    }

    // =========================================================================
    // SHARED SECTION & BLOCK RENDERERS (STYLIZED PER TEMPLATE)
    // =========================================================================
    private fun drawSidebarContactBlock(
        cursor: ColumnCursor,
        resume: ResumeDocument,
        onDarkSurface: Boolean,
        monospaceLinks: Boolean
    ) {
        val p = resume.payload.personalInformation
        val items = listOfNotNull(
            p.email.takeIf { it.isNotBlank() }?.let { "Email" to it },
            p.phone.takeIf { it.isNotBlank() }?.let { "Phone" to it },
            p.location.takeIf { it.isNotBlank() }?.let { "Location" to it },
            p.linkedIn.takeIf { it.isNotBlank() }?.let { "LinkedIn" to it },
            p.github.takeIf { it.isNotBlank() }?.let { "GitHub" to it },
            p.portfolio.takeIf { it.isNotBlank() }?.let { "Portfolio" to it },
            p.website.takeIf { it.isNotBlank() }?.let { "Web" to it }
        )
        if (items.isEmpty()) return

        drawSectionHeading(cursor, "CONTACT", onDarkSurface, compactRail = true)
        val labelColor = if (onDarkSurface) blendWithWhite(primaryColor, 0.45f) else primaryColor
        val valueColor = if (onDarkSurface) Color.rgb(226, 232, 240) else darkTextColor
        val labelPaint = textPaint(bodyFamily, Typeface.BOLD, 7.6f * scale, labelColor)
        val valFamily = if (monospaceLinks) Typeface.MONOSPACE else bodyFamily
        val valuePaint = textPaint(valFamily, Typeface.NORMAL, 8.0f * scale, valueColor)

        items.forEach { (k, v) ->
            cursor.ensureSpace(22f)
            val yK = cursor.y
            cursor.draw { it.drawText(k.uppercase(), cursor.left, yK, labelPaint) }
            cursor.advance(9.5f * scale)
            wrapText(v, valuePaint, cursor.width).forEach { line ->
                cursor.ensureSpace(11f)
                val yV = cursor.y
                cursor.draw { it.drawText(line, cursor.left, yV, valuePaint) }
                cursor.advance(10.5f * scale)
            }
            cursor.advance(3f)
        }
        cursor.advance(6f)
    }

    private fun hasSectionContent(resume: ResumeDocument, section: ResumeSectionType): Boolean {
        val p = resume.payload
        return when (section) {
            ResumeSectionType.SUMMARY -> p.personalInformation.summary.isNotBlank()
            ResumeSectionType.OBJECTIVE -> p.personalInformation.objective.isNotBlank()
            ResumeSectionType.EDUCATION -> p.education.isNotEmpty()
            ResumeSectionType.EXPERIENCE -> p.experience.isNotEmpty()
            ResumeSectionType.INTERNSHIPS -> p.internships.isNotEmpty()
            ResumeSectionType.SKILLS -> p.technicalSkills.isNotEmpty() || p.skills.isNotEmpty() || p.softSkills.isNotEmpty()
            ResumeSectionType.PROJECTS -> p.projects.isNotEmpty()
            ResumeSectionType.CERTIFICATIONS -> p.certifications.isNotEmpty()
            ResumeSectionType.LANGUAGES -> p.languages.isNotEmpty()
            ResumeSectionType.ACHIEVEMENTS -> p.achievements.isNotEmpty()
            ResumeSectionType.AWARDS -> p.awards.isNotEmpty()
            ResumeSectionType.VOLUNTEER -> p.volunteerExperience.isNotEmpty()
            ResumeSectionType.REFERENCES -> p.references.isNotEmpty()
        }
    }

    private fun renderSectionInColumn(
        cursor: ColumnCursor,
        resume: ResumeDocument,
        section: ResumeSectionType,
        onDarkSurface: Boolean,
        timelineMode: Boolean,
        compactRail: Boolean
    ) {
        if (!hasSectionContent(resume, section)) return
        drawSectionHeading(cursor, section.label, onDarkSurface, compactRail)
        renderSectionBodyOnly(cursor, resume, section, onDarkSurface, timelineMode, compactRail)
        cursor.advance(6f)
    }

    private fun drawSectionHeading(
        cursor: ColumnCursor,
        title: String,
        onDarkSurface: Boolean,
        compactRail: Boolean
    ) {
        cursor.ensureSpace(26f)
        val upperTitle = title.uppercase()
        val fontSize = (if (compactRail) 9.2f else 10.6f) * scale
        val headingColor = when {
            onDarkSurface -> Color.rgb(110, 231, 183)
            style == TemplateLayoutStyle.EXECUTIVE_SLATE_GOLD -> primaryColor
            else -> primaryColor
        }
        val paint = textPaint(headingFamily, Typeface.BOLD, fontSize, headingColor)

        when {
            !compactRail && style == TemplateLayoutStyle.CORPORATE_BOXED_BARS -> {
                val topY = cursor.y - 2f
                val barH = 17f * scale
                cursor.draw { canvas ->
                    canvas.drawRect(cursor.left, topY, cursor.right, topY + barH, fillPaint(tintColor))
                    canvas.drawRect(cursor.left, topY, cursor.left + 4f, topY + barH, fillPaint(primaryColor))
                    canvas.drawText(upperTitle, cursor.left + 10f, topY + barH - 4.5f, paint)
                }
                cursor.y = topY + barH + 9f
            }

            !compactRail && style == TemplateLayoutStyle.SPLIT_HEADER_STRIPE -> {
                val yText = cursor.y + 9f
                cursor.draw { canvas ->
                    canvas.drawRoundRect(
                        RectF(cursor.left, yText - 10f, cursor.left + 3.8f, yText + 2f),
                        2f, 2f,
                        fillPaint(primaryColor)
                    )
                    canvas.drawText(upperTitle, cursor.left + 10f, yText, paint)
                    if (options.showDividers) {
                        canvas.drawLine(cursor.left, yText + 5f, cursor.right, yText + 5f, strokePaint(lightRuleColor, 0.8f))
                    }
                }
                cursor.y = yText + 14f
            }

            !compactRail && style == TemplateLayoutStyle.EXECUTIVE_SLATE_GOLD -> {
                val yText = cursor.y + 9f
                cursor.draw { canvas ->
                    canvas.drawText(upperTitle, cursor.left, yText, paint)
                    if (options.showDividers) {
                        canvas.drawLine(cursor.left, yText + 4.5f, cursor.left + 46f, yText + 4.5f, strokePaint(secondaryColor, 2.0f))
                        canvas.drawLine(cursor.left + 48f, yText + 4.5f, cursor.right, yText + 4.5f, strokePaint(lightRuleColor, 0.7f))
                    }
                }
                cursor.y = yText + 14f
            }

            !compactRail && style == TemplateLayoutStyle.CAMPUS_BANNER_CHIPS -> {
                val yText = cursor.y + 9f
                cursor.draw { canvas ->
                    canvas.drawCircle(cursor.left + 4f, yText - 3.5f, 3.2f, fillPaint(primaryColor))
                    canvas.drawText(upperTitle, cursor.left + 12f, yText, paint)
                    if (options.showDividers) {
                        canvas.drawLine(cursor.left, yText + 5f, cursor.right, yText + 5f, strokePaint(tintColor, 1.4f))
                    }
                }
                cursor.y = yText + 14f
            }

            else -> {
                val yText = cursor.y + 9f
                val lineColor = if (onDarkSurface) Color.rgb(51, 65, 85) else lightRuleColor
                cursor.draw { canvas ->
                    canvas.drawText(upperTitle, cursor.left, yText, paint)
                    if (options.showDividers) {
                        val ruleWidth = if (style == TemplateLayoutStyle.CLASSIC_SERIF_CENTERED) 1.0f else 0.75f
                        val ruleClr = if (style == TemplateLayoutStyle.CLASSIC_SERIF_CENTERED) primaryColor else lineColor
                        canvas.drawLine(cursor.left, yText + 4f, cursor.right, yText + 4f, strokePaint(ruleClr, ruleWidth))
                    }
                }
                cursor.y = yText + 13f
            }
        }
    }

    private fun renderSectionBodyOnly(
        cursor: ColumnCursor,
        resume: ResumeDocument,
        section: ResumeSectionType,
        onDarkSurface: Boolean,
        timelineMode: Boolean,
        compactRail: Boolean
    ) {
        val payload = resume.payload
        val bodyColor = if (onDarkSurface) Color.rgb(226, 232, 240) else darkTextColor
        val subColor = if (onDarkSurface) Color.rgb(148, 163, 184) else mutedTextColor
        val bodySize = (if (compactRail) 8.4f else 9.2f) * scale
        val subSize = (if (compactRail) 7.9f else 8.5f) * scale

        val bodyPaint = textPaint(bodyFamily, Typeface.NORMAL, bodySize, bodyColor)
        val boldPaint = textPaint(bodyFamily, Typeface.BOLD, bodySize + 0.4f, bodyColor)
        val subPaint = textPaint(bodyFamily, Typeface.ITALIC, subSize, subColor)
        val datePaint = textPaint(bodyFamily, Typeface.NORMAL, subSize, subColor)

        when (section) {
            ResumeSectionType.SUMMARY -> {
                val text = payload.personalInformation.summary.trim()
                if (style == TemplateLayoutStyle.EXECUTIVE_SLATE_GOLD && !compactRail) {
                    drawCalloutBox(cursor, text, bodyPaint, secondaryColor, softTintColor)
                } else {
                    drawWrappedParagraph(cursor, text, bodyPaint)
                }
            }

            ResumeSectionType.OBJECTIVE -> {
                val text = payload.personalInformation.objective.trim()
                if (style == TemplateLayoutStyle.EXECUTIVE_SLATE_GOLD && !compactRail) {
                    drawCalloutBox(cursor, text, bodyPaint, secondaryColor, softTintColor)
                } else {
                    drawWrappedParagraph(cursor, text, bodyPaint)
                }
            }

            ResumeSectionType.EDUCATION -> {
                payload.education.forEachIndexed { idx, edu ->
                    val heading = listOf(edu.qualification, edu.specialization).filter { it.isNotBlank() }.joinToString(" — ")
                        .ifBlank { edu.institution }
                    val dates = listOf(edu.startYear, edu.endYear).filter { it.isNotBlank() }.joinToString(" – ")
                    val meta = listOfNotNull(
                        edu.institution.takeIf { it.isNotBlank() && it != heading },
                        edu.grade.takeIf { it.isNotBlank() }?.let { "Grade: $it" }
                    ).joinToString("  |  ")

                    drawStructuredEntry(
                        cursor = cursor,
                        title = heading,
                        rightDate = dates,
                        subtitle = meta,
                        bullets = splitLines(edu.description),
                        boldPaint = boldPaint,
                        subPaint = subPaint,
                        datePaint = datePaint,
                        bodyPaint = bodyPaint,
                        timelineMode = timelineMode,
                        isLastInList = idx == payload.education.lastIndex,
                        compactRail = compactRail
                    )
                }
            }

            ResumeSectionType.EXPERIENCE -> {
                payload.experience.forEachIndexed { idx, exp ->
                    val title = listOf(exp.jobTitle, exp.company).filter { it.isNotBlank() }.joinToString(" — ")
                    val dates = listOf(exp.startDate, exp.endDate).filter { it.isNotBlank() }.joinToString(" – ")
                    val bullets = splitLines(exp.responsibilities) + splitLines(exp.achievements)
                    drawStructuredEntry(
                        cursor = cursor,
                        title = title,
                        rightDate = dates,
                        subtitle = exp.employmentType.takeIf { it.isNotBlank() } ?: "",
                        bullets = bullets,
                        boldPaint = boldPaint,
                        subPaint = subPaint,
                        datePaint = datePaint,
                        bodyPaint = bodyPaint,
                        timelineMode = timelineMode,
                        isLastInList = idx == payload.experience.lastIndex,
                        compactRail = compactRail
                    )
                }
            }

            ResumeSectionType.INTERNSHIPS -> {
                payload.internships.forEachIndexed { idx, intern ->
                    val title = listOf(intern.role, intern.organization).filter { it.isNotBlank() }.joinToString(" — ")
                    drawStructuredEntry(
                        cursor = cursor,
                        title = title,
                        rightDate = intern.duration,
                        subtitle = "",
                        bullets = splitLines(intern.description),
                        boldPaint = boldPaint,
                        subPaint = subPaint,
                        datePaint = datePaint,
                        bodyPaint = bodyPaint,
                        timelineMode = timelineMode,
                        isLastInList = idx == payload.internships.lastIndex,
                        compactRail = compactRail
                    )
                }
            }

            ResumeSectionType.SKILLS -> {
                val groups = listOfNotNull(
                    payload.technicalSkills.takeIf { it.isNotEmpty() }?.let { "Technical" to it },
                    payload.skills.takeIf { it.isNotEmpty() }?.let { "Core" to it },
                    payload.softSkills.takeIf { it.isNotEmpty() }?.let { "Soft Skills" to it }
                )

                val drawChips = options.useSkillChips && (
                    style == TemplateLayoutStyle.CAMPUS_BANNER_CHIPS ||
                        style == TemplateLayoutStyle.DEV_DARK_LEFT_SIDEBAR ||
                        style == TemplateLayoutStyle.TIMELINE_MODERN ||
                        style == TemplateLayoutStyle.CORPORATE_BOXED_BARS
                    )
                val drawDotRatings = compactRail && (
                    style == TemplateLayoutStyle.CREATIVE_RIGHT_RAIL ||
                        style == TemplateLayoutStyle.ELEGANT_TEAL_FOLIO
                    )

                groups.forEach { (groupLabel, list) ->
                    when {
                        drawDotRatings -> {
                            cursor.ensureSpace(14f)
                            val lblP = textPaint(bodyFamily, Typeface.BOLD, 8.0f * scale, primaryColor)
                            val yL = cursor.y
                            cursor.draw { it.drawText(groupLabel.uppercase(), cursor.left, yL, lblP) }
                            cursor.advance(11f * scale)
                            list.forEachIndexed { idx, skill ->
                                cursor.ensureSpace(13f)
                                val yRow = cursor.y
                                val filledDots = if (idx % 3 == 0) 5 else 4
                                cursor.draw { canvas ->
                                    canvas.drawText(
                                        ellipsizeToWidth(skill, bodyPaint, cursor.width - 42f),
                                        cursor.left,
                                        yRow,
                                        bodyPaint
                                    )
                                    val dotStart = cursor.right - 34f
                                    for (d in 0 until 5) {
                                        val dotColor = if (d < filledDots) primaryColor else lightRuleColor
                                        canvas.drawCircle(dotStart + d * 7.5f, yRow - 3f, 2.3f, fillPaint(dotColor))
                                    }
                                }
                                cursor.advance(12f * scale)
                            }
                            cursor.advance(4f)
                        }

                        drawChips -> {
                            cursor.ensureSpace(14f)
                            val lblColor = if (onDarkSurface) Color.rgb(148, 163, 184) else secondaryColor
                            val lblP = textPaint(bodyFamily, Typeface.BOLD, 8.0f * scale, lblColor)
                            val yL = cursor.y
                            cursor.draw { it.drawText(groupLabel, cursor.left, yL, lblP) }
                            cursor.advance(12f * scale)
                            drawSkillChipFlow(cursor, list, onDarkSurface)
                            cursor.advance(5f)
                        }

                        else -> {
                            drawWrappedParagraph(cursor, "$groupLabel: ${list.joinToString(" • ")}", bodyPaint)
                            cursor.advance(2f)
                        }
                    }
                }
            }

            ResumeSectionType.PROJECTS -> {
                payload.projects.forEachIndexed { idx, proj ->
                    val techSubtitle = listOfNotNull(
                        proj.technologies.takeIf { it.isNotBlank() }?.let {
                            if (style == TemplateLayoutStyle.DEV_DARK_LEFT_SIDEBAR) "[$it]" else "Tech: $it"
                        },
                        proj.link.takeIf { it.isNotBlank() }
                    ).joinToString("  •  ")
                    val projSubPaint = if (style == TemplateLayoutStyle.DEV_DARK_LEFT_SIDEBAR) {
                        textPaint(Typeface.MONOSPACE, Typeface.NORMAL, 7.9f * scale, primaryColor)
                    } else subPaint
                    drawStructuredEntry(
                        cursor = cursor,
                        title = proj.name,
                        rightDate = proj.duration,
                        subtitle = techSubtitle,
                        bullets = splitLines(proj.description),
                        boldPaint = boldPaint,
                        subPaint = projSubPaint,
                        datePaint = datePaint,
                        bodyPaint = bodyPaint,
                        timelineMode = timelineMode,
                        isLastInList = idx == payload.projects.lastIndex,
                        compactRail = compactRail
                    )
                }
            }

            ResumeSectionType.CERTIFICATIONS -> {
                payload.certifications.forEach { cert ->
                    val line = listOf(cert.name, cert.issuer, cert.date).filter { it.isNotBlank() }.joinToString(" — ")
                    drawBulletLine(cursor, line, bodyPaint, onDarkSurface)
                }
            }

            ResumeSectionType.LANGUAGES -> {
                if (compactRail) {
                    payload.languages.forEach { lang ->
                        val line = listOf(lang.language, lang.proficiency).filter { it.isNotBlank() }.joinToString(" • ")
                        drawBulletLine(cursor, line, bodyPaint, onDarkSurface)
                    }
                } else {
                    val joined = payload.languages
                        .filter { it.language.isNotBlank() }
                        .joinToString("   •   ") { "${it.language} (${it.proficiency})" }
                    drawWrappedParagraph(cursor, joined, bodyPaint)
                }
            }

            ResumeSectionType.ACHIEVEMENTS -> {
                payload.achievements.filter { it.isNotBlank() }.forEach { ach ->
                    drawBulletLine(cursor, ach, bodyPaint, onDarkSurface)
                }
            }

            ResumeSectionType.AWARDS -> {
                payload.awards.forEach { award ->
                    val header = listOf(award.title, award.issuer, award.year).filter { it.isNotBlank() }.joinToString(" — ")
                    drawBulletLine(cursor, header, boldPaint, onDarkSurface)
                    if (award.description.isNotBlank()) {
                        drawWrappedParagraph(cursor, award.description, bodyPaint, extraIndent = 10f)
                    }
                }
            }

            ResumeSectionType.VOLUNTEER -> {
                payload.volunteerExperience.forEachIndexed { idx, vol ->
                    val title = listOf(vol.role, vol.organization).filter { it.isNotBlank() }.joinToString(" — ")
                    drawStructuredEntry(
                        cursor = cursor,
                        title = title,
                        rightDate = vol.duration,
                        subtitle = "",
                        bullets = splitLines(vol.description),
                        boldPaint = boldPaint,
                        subPaint = subPaint,
                        datePaint = datePaint,
                        bodyPaint = bodyPaint,
                        timelineMode = timelineMode,
                        isLastInList = idx == payload.volunteerExperience.lastIndex,
                        compactRail = compactRail
                    )
                }
            }

            ResumeSectionType.REFERENCES -> {
                payload.references.forEach { ref ->
                    val line = listOf(ref.name, ref.roleAndCompany, ref.contact).filter { it.isNotBlank() }.joinToString(" • ")
                    drawBulletLine(cursor, line, bodyPaint, onDarkSurface)
                }
            }
        }
    }

    private fun drawStructuredEntry(
        cursor: ColumnCursor,
        title: String,
        rightDate: String,
        subtitle: String,
        bullets: List<String>,
        boldPaint: Paint,
        subPaint: Paint,
        datePaint: Paint,
        bodyPaint: Paint,
        timelineMode: Boolean,
        isLastInList: Boolean,
        compactRail: Boolean
    ) {
        cursor.ensureSpace(28f)
        val railOffset = if (timelineMode) 18f else 0f
        val entryLeft = cursor.left + railOffset
        val entryStartPage = cursor.pageIndex
        val entryStartY = cursor.y

        if (timelineMode) {
            val dotX = cursor.left + 6f
            val dotY = entryStartY - 3f
            cursor.draw { canvas ->
                canvas.drawCircle(dotX, dotY, 3.8f, fillPaint(primaryColor))
                canvas.drawCircle(dotX, dotY, 1.8f, fillPaint(Color.WHITE))
            }
        }

        // Title + Right Date (or stacked in compact rail)
        if (!compactRail && rightDate.isNotBlank()) {
            val dateW = datePaint.measureText(rightDate) + 12f
            val titleLines = wrapText(title, boldPaint, (cursor.right - entryLeft - dateW).coerceAtLeast(80f))
            titleLines.forEachIndexed { lineIdx, line ->
                val yL = cursor.y
                cursor.draw { canvas ->
                    canvas.drawText(line, entryLeft, yL, boldPaint)
                    if (lineIdx == 0) {
                        if (timelineMode) {
                            val badgeRect = RectF(
                                cursor.right - dateW + 4f,
                                yL - 9f,
                                cursor.right,
                                yL + 3f
                            )
                            canvas.drawRoundRect(badgeRect, 4f, 4f, fillPaint(tintColor))
                            val dp = Paint(datePaint).apply {
                                color = primaryColor
                                textAlign = Paint.Align.RIGHT
                            }
                            canvas.drawText(rightDate, cursor.right - 4f, yL, dp)
                        } else {
                            val dp = Paint(datePaint).apply { textAlign = Paint.Align.RIGHT }
                            canvas.drawText(rightDate, cursor.right, yL, dp)
                        }
                    }
                }
                cursor.advance(12f * scale)
            }
        } else {
            wrapText(title, boldPaint, cursor.right - entryLeft).forEach { line ->
                cursor.ensureSpace(12f)
                val yL = cursor.y
                cursor.draw { it.drawText(line, entryLeft, yL, boldPaint) }
                cursor.advance(11.5f * scale)
            }
            if (rightDate.isNotBlank()) {
                val yD = cursor.y
                cursor.draw { it.drawText(rightDate, entryLeft, yD, datePaint) }
                cursor.advance(10.5f * scale)
            }
        }

        if (subtitle.isNotBlank()) {
            wrapText(subtitle, subPaint, cursor.right - entryLeft).forEach { line ->
                cursor.ensureSpace(11f)
                val yS = cursor.y
                cursor.draw { it.drawText(line, entryLeft, yS, subPaint) }
                cursor.advance(11f * scale)
            }
        }

        bullets.forEach { bullet ->
            drawBulletLine(cursor, bullet, bodyPaint, onDarkSurface = false, extraIndent = railOffset)
        }

        if (timelineMode && !isLastInList && cursor.pageIndex == entryStartPage) {
            val lineX = cursor.left + 6f
            val yTop = entryStartY + 2f
            val yBot = cursor.y + 4f
            ensurePage(entryStartPage).commands.add { canvas ->
                canvas.drawLine(lineX, yTop, lineX, yBot, strokePaint(blendWithWhite(primaryColor, 0.55f), 1.3f))
            }
        }

        cursor.advance(5f)
    }

    private fun drawSkillChipFlow(cursor: ColumnCursor, skills: List<String>, onDarkSurface: Boolean) {
        val isMono = style == TemplateLayoutStyle.DEV_DARK_LEFT_SIDEBAR
        val chipTextColor = when {
            onDarkSurface -> Color.rgb(167, 243, 208)
            else -> secondaryColor
        }
        val chipBg = when {
            onDarkSurface -> Color.rgb(30, 41, 59)
            else -> softTintColor
        }
        val chipBorder = when {
            onDarkSurface -> Color.rgb(16, 185, 129)
            else -> blendWithWhite(primaryColor, 0.65f)
        }
        val chipPaint = textPaint(
            if (isMono) Typeface.MONOSPACE else bodyFamily,
            Typeface.NORMAL,
            (if (isMono) 7.7f else 8.1f) * scale,
            chipTextColor
        )

        var cx = cursor.left
        val chipH = 14.5f * scale
        val gapX = 5f
        val gapY = 5f

        skills.forEach { raw ->
            val label = raw.trim().take(28)
            if (label.isEmpty()) return@forEach
            val chipW = (chipPaint.measureText(label) + 12f).coerceAtMost(cursor.width)
            if (cx + chipW > cursor.right && cx > cursor.left) {
                cx = cursor.left
                cursor.advance(chipH + gapY)
            }
            cursor.ensureSpace(chipH + 4f)
            val yTop = cursor.y - 10f
            val rect = RectF(cx, yTop, cx + chipW, yTop + chipH)
            val tx = cx + 6f
            val ty = yTop + chipH - 4f
            cursor.draw { canvas ->
                val radius = if (isMono) 3.5f else 7f
                canvas.drawRoundRect(rect, radius, radius, fillPaint(chipBg))
                canvas.drawRoundRect(rect, radius, radius, strokePaint(chipBorder, 0.75f))
                canvas.drawText(ellipsizeToWidth(label, chipPaint, chipW - 10f), tx, ty, chipPaint)
            }
            cx += chipW + gapX
        }
        cursor.advance(chipH + 2f)
    }

    private fun drawCalloutBox(
        cursor: ColumnCursor,
        text: String,
        paint: Paint,
        borderAccent: Int,
        bgColor: Int
    ) {
        val lines = wrapText(text, paint, cursor.width - 20f)
        val lineH = 12f * scale
        val boxH = (lines.size * lineH) + 14f
        cursor.ensureSpace(boxH + 6f)
        val topY = cursor.y - 8f
        cursor.draw { canvas ->
            canvas.drawRoundRect(RectF(cursor.left, topY, cursor.right, topY + boxH), 4f, 4f, fillPaint(bgColor))
            canvas.drawRect(cursor.left, topY, cursor.left + 3.5f, topY + boxH, fillPaint(borderAccent))
        }
        var cy = topY + 14f
        lines.forEach { line ->
            val yL = cy
            cursor.draw { it.drawText(line, cursor.left + 12f, yL, paint) }
            cy += lineH
        }
        cursor.y = topY + boxH + 10f
    }

    private fun drawWrappedParagraph(
        cursor: ColumnCursor,
        text: String,
        paint: Paint,
        extraIndent: Float = 0f
    ) {
        val startX = cursor.left + extraIndent
        wrapText(text, paint, (cursor.right - startX).coerceAtLeast(40f)).forEach { line ->
            cursor.ensureSpace(12f * scale)
            val yL = cursor.y
            cursor.draw { it.drawText(line, startX, yL, paint) }
            cursor.advance(11.8f * scale)
        }
    }

    private fun drawBulletLine(
        cursor: ColumnCursor,
        text: String,
        paint: Paint,
        onDarkSurface: Boolean,
        extraIndent: Float = 0f
    ) {
        val bulletX = cursor.left + extraIndent + 3f
        val textX = bulletX + 9f
        val lines = wrapText(text, paint, (cursor.right - textX).coerceAtLeast(40f))
        val bulletColor = if (onDarkSurface) Color.rgb(110, 231, 183) else primaryColor
        lines.forEachIndexed { idx, line ->
            cursor.ensureSpace(12f * scale)
            val yL = cursor.y
            cursor.draw { canvas ->
                if (idx == 0) {
                    if (style == TemplateLayoutStyle.CREATIVE_RIGHT_RAIL) {
                        canvas.drawRect(bulletX, yL - 4.5f, bulletX + 3.5f, yL - 1f, fillPaint(bulletColor))
                    } else {
                        canvas.drawCircle(bulletX + 1.5f, yL - 3f, 1.6f, fillPaint(bulletColor))
                    }
                }
                canvas.drawText(line, textX, yL, paint)
            }
            cursor.advance(11.6f * scale)
        }
    }

    private fun resolvePrimaryColor(): Int {
        val override = options.accentHexOverride?.trim()
        if (!override.isNullOrBlank()) {
            val parsed = runCatching { Color.parseColor(override) }.getOrNull()
            if (parsed != null) return parsed
        }
        return template.accentHex.toInt()
    }

    private fun extractInitials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase()
            parts.size == 1 -> parts.first().take(2).uppercase()
            else -> "MR"
        }
    }

    private fun splitLines(raw: String): List<String> =
        raw.lines()
            .map { it.trim().removePrefix("•").removePrefix("-").removePrefix("*").trim() }
            .filter { it.isNotEmpty() }

    private fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val result = mutableListOf<String>()
        text.lines().forEach { paragraph ->
            val words = paragraph.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) return@forEach
            var current = StringBuilder()
            words.forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current = StringBuilder(word)
                    } else {
                        // Break long single token (like URLs) safely
                        var remaining = word
                        while (remaining.isNotEmpty()) {
                            val count = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
                            result.add(remaining.substring(0, count))
                            remaining = remaining.substring(count)
                        }
                        current = StringBuilder()
                    }
                }
            }
            if (current.isNotEmpty()) {
                result.add(current.toString())
            }
        }
        return result
    }

    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        val count = paint.breakText(text, true, (maxWidth - 12f).coerceAtLeast(20f), null)
        return text.take(count.coerceAtLeast(1)) + "…"
    }

    private fun blendWithWhite(color: Int, whiteRatio: Float): Int {
        val inv = 1f - whiteRatio
        val r = (Color.red(color) * inv + 255f * whiteRatio).toInt().coerceIn(0, 255)
        val g = (Color.green(color) * inv + 255f * whiteRatio).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) * inv + 255f * whiteRatio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun fillPaint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        this.color = color
    }

    private fun strokePaint(color: Int, strokeWidth: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.color = color
        this.strokeWidth = strokeWidth
    }

    private fun textPaint(family: Typeface, style: Int, sizePt: Float, color: Int): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(family, style)
            textSize = sizePt
            this.color = color
        }
}
