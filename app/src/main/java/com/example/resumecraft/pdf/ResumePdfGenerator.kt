package com.example.resumecraft.pdf

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumeSectionType
import com.example.resumecraft.domain.model.TemplateCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class GeneratedPdfResult(
    val file: File,
    val pageCount: Int,
    val templateId: String
)

/**
 * Native Android PdfDocument generator producing selectable-text A4 PDFs (595 x 842 pt)
 * with automatic page breaks, StaticLayout Unicode wrapping, and template-specific styling
 * for all 10 ResumeCraft AI templates.
 */
class ResumePdfGenerator {

    suspend fun generatePdf(
        context: Context,
        resume: ResumeDocument,
        outputDirectory: File? = null
    ): Result<GeneratedPdfResult> = withContext(Dispatchers.IO) {
        try {
            val outDir = outputDirectory ?: File(context.cacheDir, "pdfs").apply { mkdirs() }
            if (!outDir.exists()) outDir.mkdirs()

            val safeTitle = resume.title
                .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                .take(40)
                .ifBlank { "resume" }
            val pdfFile = File(outDir, "${safeTitle}_${resume.templateId}.pdf")

            val template = TemplateCatalog.byId(resume.templateId)
            val accentColor = template.accentHex.toInt()
            val secondaryColor = template.secondaryHex.toInt()

            val pdfDoc = PdfDocument()
            val writer = A4PageWriter(
                pdfDocument = pdfDoc,
                accentColor = accentColor,
                secondaryColor = secondaryColor,
                isExecutiveHeader = template.id == "executive_professional" || template.id == "modern_corporate",
                isTwoColumn = template.isTwoColumn,
                isMinimal = template.id == "modern_minimal"
            )

            writer.renderResume(resume)
            val totalPages = writer.finish()

            FileOutputStream(pdfFile).use { stream ->
                pdfDoc.writeTo(stream)
            }
            pdfDoc.close()

            Result.success(
                GeneratedPdfResult(
                    file = pdfFile,
                    pageCount = totalPages,
                    templateId = resume.templateId
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getSecureShareUri(context: Context, pdfFile: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            pdfFile
        )
    }

    fun buildShareIntent(context: Context, pdfFile: File, title: String): Intent {
        val uri = getSecureShareUri(context, pdfFile)
        return Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun startPrintJob(context: Context, pdfFile: File, jobName: String): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        val adapter = FilePrintDocumentAdapter(pdfFile, jobName)
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
        return true
    }

    suspend fun renderPreviewBitmaps(pdfFile: File, maxPages: Int = 5): List<Bitmap> =
        withContext(Dispatchers.IO) {
            val bitmaps = mutableListOf<Bitmap>()
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                renderer = PdfRenderer(pfd)
                val count = minOf(renderer.pageCount, maxPages)
                for (i in 0 until count) {
                    val page = renderer.openPage(i)
                    val scale = 2
                    val bmp = Bitmap.createBitmap(
                        page.width * scale,
                        page.height * scale,
                        Bitmap.Config.ARGB_8888
                    )
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    bitmaps.add(bmp)
                }
            } finally {
                runCatching { renderer?.close() }
                runCatching { pfd?.close() }
            }
            bitmaps
        }

    companion object {
        const val A4_WIDTH_PT = 595
        const val A4_HEIGHT_PT = 842
        const val MARGIN_HORIZONTAL = 42f
        const val MARGIN_TOP = 42f
        const val MARGIN_BOTTOM = 48f
    }
}

private class A4PageWriter(
    private val pdfDocument: PdfDocument,
    private val accentColor: Int,
    private val secondaryColor: Int,
    private val isExecutiveHeader: Boolean,
    private val isTwoColumn: Boolean,
    private val isMinimal: Boolean
) {
    private var currentPageNumber = 0
    private var currentPage: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var cursorY = ResumePdfGenerator.MARGIN_TOP

    private val contentWidth = (ResumePdfGenerator.A4_WIDTH_PT - ResumePdfGenerator.MARGIN_HORIZONTAL * 2).toInt()
    private val maxY = ResumePdfGenerator.A4_HEIGHT_PT - ResumePdfGenerator.MARGIN_BOTTOM

    private val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 20f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        color = Color.parseColor("#0F172A")
    }
    private val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        color = secondaryColor
    }
    private val contactPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 9.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        color = Color.parseColor("#334155")
    }
    private val sectionHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 11.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        color = accentColor
    }
    private val itemTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10.2f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        color = Color.parseColor("#0F172A")
    }
    private val itemMetaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 9.0f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        color = Color.parseColor("#475569")
    }
    private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 9.5f
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        color = Color.parseColor("#1E293B")
    }
    private val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 8.5f
        color = Color.parseColor("#64748B")
        textAlign = Paint.Align.RIGHT
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = if (isMinimal) 0.7f else 1.2f
        color = accentColor
    }

    private fun startNewPage() {
        currentPage?.let {
            drawPageFooter(it.canvas, currentPageNumber)
            pdfDocument.finishPage(it)
        }
        currentPageNumber++
        val info = PdfDocument.PageInfo.Builder(
            ResumePdfGenerator.A4_WIDTH_PT,
            ResumePdfGenerator.A4_HEIGHT_PT,
            currentPageNumber
        ).create()
        currentPage = pdfDocument.startPage(info)
        canvas = currentPage!!.canvas
        canvas!!.drawColor(Color.WHITE)
        cursorY = ResumePdfGenerator.MARGIN_TOP
    }

    private fun drawPageFooter(targetCanvas: Canvas, pageNum: Int) {
        targetCanvas.drawText(
            "Page $pageNum",
            ResumePdfGenerator.A4_WIDTH_PT - ResumePdfGenerator.MARGIN_HORIZONTAL,
            ResumePdfGenerator.A4_HEIGHT_PT - 22f,
            footerPaint
        )
    }

    private fun ensureSpace(neededHeight: Float) {
        if (currentPage == null) {
            startNewPage()
            return
        }
        if (cursorY + neededHeight > maxY) {
            startNewPage()
        }
    }

    private fun buildLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        val safeWidth = width.coerceAtLeast(40)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2.2f, 1.0f)
            .setIncludePad(false)
            .build()
    }

    private fun drawWrapped(
        text: String,
        paint: TextPaint,
        x: Float = ResumePdfGenerator.MARGIN_HORIZONTAL,
        width: Int = contentWidth,
        bottomSpacing: Float = 4f
    ) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val layout = buildLayout(clean, paint, width)
        // If a single long paragraph exceeds one page, split line-by-line so nothing clips
        if (layout.height > (maxY - ResumePdfGenerator.MARGIN_TOP)) {
            for (lineIndex in 0 until layout.lineCount) {
                val start = layout.getLineStart(lineIndex)
                val end = layout.getLineEnd(lineIndex)
                val lineText = clean.substring(start, end).trimEnd()
                val lineLayout = buildLayout(lineText, paint, width)
                ensureSpace(lineLayout.height.toFloat() + 2f)
                val c = canvas!!
                c.save()
                c.translate(x, cursorY)
                lineLayout.draw(c)
                c.restore()
                cursorY += lineLayout.height + 1.5f
            }
            cursorY += bottomSpacing
            return
        }

        ensureSpace(layout.height.toFloat() + bottomSpacing)
        val c = canvas!!
        c.save()
        c.translate(x, cursorY)
        layout.draw(c)
        c.restore()
        cursorY += layout.height + bottomSpacing
    }

    private fun drawSectionHeader(title: String) {
        ensureSpace(28f)
        cursorY += 6f
        val c = canvas!!
        val label = title.uppercase()
        val layout = buildLayout(label, sectionHeaderPaint, contentWidth)
        c.save()
        c.translate(ResumePdfGenerator.MARGIN_HORIZONTAL, cursorY)
        layout.draw(c)
        c.restore()
        cursorY += layout.height + 3f
        c.drawLine(
            ResumePdfGenerator.MARGIN_HORIZONTAL,
            cursorY,
            ResumePdfGenerator.A4_WIDTH_PT - ResumePdfGenerator.MARGIN_HORIZONTAL,
            cursorY,
            dividerPaint
        )
        cursorY += 7f
    }

    fun renderResume(resume: ResumeDocument) {
        startNewPage()
        val p = resume.payload.personalInformation
        val fullName = p.fullName.ifBlank { resume.title }

        if (isExecutiveHeader) {
            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
            val whiteName = TextPaint(namePaint).apply { color = Color.WHITE }
            val whiteSub = TextPaint(subtitlePaint).apply { color = Color.parseColor("#E2E8F0") }
            val whiteContact = TextPaint(contactPaint).apply { color = Color.parseColor("#CBD5E1") }

            val contactLine = listOf(p.email, p.phone, p.location, p.linkedIn, p.github, p.portfolio, p.website)
                .filter { it.isNotBlank() }
                .joinToString("  •  ")

            val nameLayout = buildLayout(fullName, whiteName, contentWidth)
            val titleLayout = if (p.professionalTitle.isNotBlank()) {
                buildLayout(p.professionalTitle, whiteSub, contentWidth)
            } else null
            val contactLayout = if (contactLine.isNotBlank()) {
                buildLayout(contactLine, whiteContact, contentWidth)
            } else null

            val bannerHeight = 28f + nameLayout.height +
                (titleLayout?.height ?: 0) +
                (contactLayout?.height ?: 0) + 18f

            val c = canvas!!
            c.drawRect(0f, 0f, ResumePdfGenerator.A4_WIDTH_PT.toFloat(), bannerHeight, headerPaint)
            cursorY = 22f
            c.save(); c.translate(ResumePdfGenerator.MARGIN_HORIZONTAL, cursorY); nameLayout.draw(c); c.restore()
            cursorY += nameLayout.height + 4f
            titleLayout?.let {
                c.save(); c.translate(ResumePdfGenerator.MARGIN_HORIZONTAL, cursorY); it.draw(c); c.restore()
                cursorY += it.height + 4f
            }
            contactLayout?.let {
                c.save(); c.translate(ResumePdfGenerator.MARGIN_HORIZONTAL, cursorY); it.draw(c); c.restore()
                cursorY += it.height + 4f
            }
            cursorY = bannerHeight + 14f
        } else {
            if (isTwoColumn) {
                val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
                canvas!!.drawRect(0f, 0f, 8f, ResumePdfGenerator.A4_HEIGHT_PT.toFloat(), barPaint)
            }
            drawWrapped(fullName, namePaint, bottomSpacing = 2f)
            if (p.professionalTitle.isNotBlank()) {
                drawWrapped(p.professionalTitle, subtitlePaint, bottomSpacing = 4f)
            }
            val contacts = listOf(p.email, p.phone, p.location).filter { it.isNotBlank() }.joinToString("  |  ")
            if (contacts.isNotBlank()) {
                drawWrapped(contacts, contactPaint, bottomSpacing = 2f)
            }
            val links = listOf(p.linkedIn, p.github, p.portfolio, p.website)
                .filter { it.isNotBlank() }
                .joinToString("  |  ")
            if (links.isNotBlank()) {
                drawWrapped(links, contactPaint, bottomSpacing = 8f)
            }
        }

        val orderedKeys = resume.payload.sectionOrder.ifEmpty { ResumeSectionType.defaultOrder }
        for (key in orderedKeys) {
            when (ResumeSectionType.fromKey(key)) {
                ResumeSectionType.SUMMARY -> {
                    if (p.summary.isNotBlank()) {
                        drawSectionHeader("Professional Summary")
                        drawWrapped(p.summary, bodyPaint, bottomSpacing = 6f)
                    }
                }
                ResumeSectionType.OBJECTIVE -> {
                    if (p.objective.isNotBlank()) {
                        drawSectionHeader("Career Objective")
                        drawWrapped(p.objective, bodyPaint, bottomSpacing = 6f)
                    }
                }
                ResumeSectionType.EDUCATION -> {
                    if (resume.payload.education.isNotEmpty()) {
                        drawSectionHeader("Education")
                        resume.payload.education.forEach { edu ->
                            val title = listOf(edu.qualification, edu.specialization)
                                .filter { it.isNotBlank() }
                                .joinToString(" — ")
                            if (title.isNotBlank()) drawWrapped(title, itemTitlePaint, bottomSpacing = 1f)
                            val meta = listOf(
                                edu.institution,
                                listOf(edu.startYear, edu.endYear).filter { it.isNotBlank() }.joinToString(" - "),
                                edu.grade.takeIf { it.isNotBlank() }?.let { "Grade: $it" } ?: ""
                            ).filter { it.isNotBlank() }.joinToString("  •  ")
                            if (meta.isNotBlank()) drawWrapped(meta, itemMetaPaint, bottomSpacing = 2f)
                            if (edu.description.isNotBlank()) drawWrapped(edu.description, bodyPaint, bottomSpacing = 6f)
                            else cursorY += 4f
                        }
                    }
                }
                ResumeSectionType.EXPERIENCE -> {
                    if (resume.payload.experience.isNotEmpty()) {
                        drawSectionHeader("Work Experience")
                        resume.payload.experience.forEach { exp ->
                            val headline = listOf(exp.jobTitle, exp.company)
                                .filter { it.isNotBlank() }
                                .joinToString("  —  ")
                            if (headline.isNotBlank()) drawWrapped(headline, itemTitlePaint, bottomSpacing = 1f)
                            val meta = listOf(
                                exp.employmentType,
                                listOf(exp.startDate, exp.endDate).filter { it.isNotBlank() }.joinToString(" - ")
                            ).filter { it.isNotBlank() }.joinToString("  •  ")
                            if (meta.isNotBlank()) drawWrapped(meta, itemMetaPaint, bottomSpacing = 3f)
                            if (exp.responsibilities.isNotBlank()) {
                                drawBulletBlock(exp.responsibilities)
                            }
                            if (exp.achievements.isNotBlank()) {
                                drawWrapped("Key Achievements:", itemMetaPaint, bottomSpacing = 1f)
                                drawBulletBlock(exp.achievements)
                            }
                            cursorY += 4f
                        }
                    }
                }
                ResumeSectionType.INTERNSHIPS -> {
                    if (resume.payload.internships.isNotEmpty()) {
                        drawSectionHeader("Internships")
                        resume.payload.internships.forEach { item ->
                            drawWrapped("${item.role} — ${item.organization}", itemTitlePaint, bottomSpacing = 1f)
                            if (item.duration.isNotBlank()) drawWrapped(item.duration, itemMetaPaint, bottomSpacing = 2f)
                            if (item.description.isNotBlank()) drawBulletBlock(item.description)
                            cursorY += 3f
                        }
                    }
                }
                ResumeSectionType.SKILLS -> {
                    val hasAny = resume.payload.skills.isNotEmpty() ||
                        resume.payload.technicalSkills.isNotEmpty() ||
                        resume.payload.softSkills.isNotEmpty()
                    if (hasAny) {
                        drawSectionHeader("Skills")
                        if (resume.payload.technicalSkills.isNotEmpty()) {
                            drawWrapped(
                                "Technical Skills: ${resume.payload.technicalSkills.joinToString(", ")}",
                                bodyPaint,
                                bottomSpacing = 3f
                            )
                        }
                        if (resume.payload.skills.isNotEmpty()) {
                            drawWrapped(
                                "Core Skills: ${resume.payload.skills.joinToString(", ")}",
                                bodyPaint,
                                bottomSpacing = 3f
                            )
                        }
                        if (resume.payload.softSkills.isNotEmpty()) {
                            drawWrapped(
                                "Soft Skills: ${resume.payload.softSkills.joinToString(", ")}",
                                bodyPaint,
                                bottomSpacing = 5f
                            )
                        }
                    }
                }
                ResumeSectionType.PROJECTS -> {
                    if (resume.payload.projects.isNotEmpty()) {
                        drawSectionHeader("Projects")
                        resume.payload.projects.forEach { proj ->
                            val title = listOf(proj.name, proj.duration).filter { it.isNotBlank() }.joinToString("  •  ")
                            drawWrapped(title, itemTitlePaint, bottomSpacing = 1f)
                            val techLine = listOf(
                                proj.technologies.takeIf { it.isNotBlank() }?.let { "Stack: $it" } ?: "",
                                proj.link
                            ).filter { it.isNotBlank() }.joinToString("  |  ")
                            if (techLine.isNotBlank()) drawWrapped(techLine, itemMetaPaint, bottomSpacing = 2f)
                            if (proj.description.isNotBlank()) drawBulletBlock(proj.description)
                            cursorY += 3f
                        }
                    }
                }
                ResumeSectionType.CERTIFICATIONS -> {
                    if (resume.payload.certifications.isNotEmpty()) {
                        drawSectionHeader("Certifications")
                        resume.payload.certifications.forEach { cert ->
                            val line = listOf(cert.name, cert.issuer, cert.date)
                                .filter { it.isNotBlank() }
                                .joinToString(" — ")
                            drawWrapped("• $line", bodyPaint, bottomSpacing = 3f)
                        }
                    }
                }
                ResumeSectionType.LANGUAGES -> {
                    if (resume.payload.languages.isNotEmpty()) {
                        drawSectionHeader("Languages")
                        val formatted = resume.payload.languages.joinToString("  •  ") {
                            "${it.language} (${it.proficiency})"
                        }
                        drawWrapped(formatted, bodyPaint, bottomSpacing = 4f)
                    }
                }
                ResumeSectionType.ACHIEVEMENTS -> {
                    if (resume.payload.achievements.isNotEmpty()) {
                        drawSectionHeader("Achievements")
                        resume.payload.achievements.forEach { ach ->
                            drawWrapped("• $ach", bodyPaint, bottomSpacing = 3f)
                        }
                    }
                }
                ResumeSectionType.AWARDS -> {
                    if (resume.payload.awards.isNotEmpty()) {
                        drawSectionHeader("Awards")
                        resume.payload.awards.forEach { award ->
                            val line = listOf(award.title, award.issuer, award.year)
                                .filter { it.isNotBlank() }
                                .joinToString(" — ")
                            drawWrapped("• $line", itemTitlePaint, bottomSpacing = 1f)
                            if (award.description.isNotBlank()) drawWrapped(award.description, bodyPaint, bottomSpacing = 3f)
                        }
                    }
                }
                ResumeSectionType.VOLUNTEER -> {
                    if (resume.payload.volunteerExperience.isNotEmpty()) {
                        drawSectionHeader("Volunteer Experience")
                        resume.payload.volunteerExperience.forEach { vol ->
                            drawWrapped("${vol.role} — ${vol.organization}", itemTitlePaint, bottomSpacing = 1f)
                            if (vol.duration.isNotBlank()) drawWrapped(vol.duration, itemMetaPaint, bottomSpacing = 2f)
                            if (vol.description.isNotBlank()) drawBulletBlock(vol.description)
                        }
                    }
                }
                ResumeSectionType.REFERENCES -> {
                    if (resume.payload.references.isNotEmpty()) {
                        drawSectionHeader("References")
                        resume.payload.references.forEach { ref ->
                            val line = listOf(ref.name, ref.roleAndCompany, ref.contact)
                                .filter { it.isNotBlank() }
                                .joinToString("  •  ")
                            drawWrapped("• $line", bodyPaint, bottomSpacing = 3f)
                        }
                    }
                }
                null -> Unit
            }
        }
    }

    private fun drawBulletBlock(rawText: String) {
        val lines = rawText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val formatted = if (line.startsWith("•") || line.startsWith("-")) line else "• $line"
            drawWrapped(
                text = formatted,
                paint = bodyPaint,
                x = ResumePdfGenerator.MARGIN_HORIZONTAL + 6f,
                width = contentWidth - 6,
                bottomSpacing = 2.5f
            )
        }
    }

    fun finish(): Int {
        currentPage?.let {
            drawPageFooter(it.canvas, currentPageNumber)
            pdfDocument.finishPage(it)
        }
        currentPage = null
        canvas = null
        return currentPageNumber
    }
}

private class FilePrintDocumentAdapter(
    private val file: File,
    private val documentName: String
) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder("$documentName.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        try {
            FileInputStream(file).use { input ->
                FileOutputStream(destination.fileDescriptor).use { output ->
                    input.copyTo(output)
                }
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.localizedMessage)
        }
    }
}
