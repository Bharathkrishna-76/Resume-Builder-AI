package com.example.resumecraft

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.resumecraft.domain.model.AwardEntry
import com.example.resumecraft.domain.model.CertificationEntry
import com.example.resumecraft.domain.model.EducationEntry
import com.example.resumecraft.domain.model.InternshipEntry
import com.example.resumecraft.domain.model.LanguageEntry
import com.example.resumecraft.domain.model.PdfFontScale
import com.example.resumecraft.domain.model.PersonalInformation
import com.example.resumecraft.domain.model.ProjectEntry
import com.example.resumecraft.domain.model.ReferenceEntry
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumePayload
import com.example.resumecraft.domain.model.ResumeStyleOptions
import com.example.resumecraft.domain.model.TemplateCatalog
import com.example.resumecraft.domain.model.TemplateLayoutStyle
import com.example.resumecraft.domain.model.VolunteerEntry
import com.example.resumecraft.domain.model.WorkExperienceEntry
import com.example.resumecraft.pdf.ResumePdfGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers
import java.io.File
import java.io.OutputStream

@Implements(PdfDocument::class)
class ShadowTestPdfDocument {
    private val finishedPages = mutableListOf<PdfDocument.PageInfo>()
    private var currentPage: PdfDocument.Page? = null
    private var closed = false

    @Implementation
    fun __constructor__() {
        closed = false
    }

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        check(!closed) { "document is closed!" }
        check(currentPage == null) { "current page not finished!" }
        val bmp = Bitmap.createBitmap(
            pageInfo.pageWidth.coerceAtLeast(1),
            pageInfo.pageHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(bmp)
        val page = ReflectionHelpers.callConstructor(
            PdfDocument.Page::class.java,
            ReflectionHelpers.ClassParameter.from(Canvas::class.java, canvas),
            ReflectionHelpers.ClassParameter.from(PdfDocument.PageInfo::class.java, pageInfo)
        )
        currentPage = page
        return page
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
        check(!closed) { "document is closed!" }
        finishedPages.add(page.info)
        currentPage = null
    }

    @Implementation
    fun writeTo(out: OutputStream) {
        check(!closed) { "document is closed!" }
        val header = buildString {
            append("%PDF-1.4\n")
            append("% My Resume Native PdfDocument Test Stream\n")
            append("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n")
            append("2 0 obj << /Type /Pages /Count ${finishedPages.size} >> endobj\n")
            finishedPages.forEachIndexed { idx, info ->
                append("% Page ${idx + 1}: ${info.pageWidth}x${info.pageHeight}\n")
            }
            append("%%EOF\n")
        }
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.flush()
    }

    @Implementation
    fun close() {
        closed = true
    }

    @Implementation
    fun getPages(): List<PdfDocument.PageInfo> = finishedPages.toList()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [ShadowTestPdfDocument::class])
class ResumePdfGeneratorTest {

    private lateinit var context: Context
    private lateinit var testOutputDir: File

    @Before
    fun setUp() {
        ReflectionHelpers.getStaticField<MutableMap<*, *>>(
            androidx.core.content.FileProvider::class.java,
            "sCache"
        ).clear()
        context = ApplicationProvider.getApplicationContext()
        testOutputDir = File(context.cacheDir, "pdfs").apply {
            deleteRecursively()
            mkdirs()
        }
    }

    @Test
    fun `single page resume generates valid non empty pdf`() = runTest {
        val resume = ResumeDocument(
            ownerUid = "uid_single_page",
            title = "Concise Resume",
            category = ResumeCategory.FRESHER,
            templateId = "classic_ats",
            payload = ResumePayload(
                personalInformation = PersonalInformation(
                    fullName = "Ananya Verma",
                    professionalTitle = "Android Developer",
                    email = "ananya@example.com",
                    location = "Bengaluru, India",
                    summary = "Kotlin and Jetpack Compose developer focused on clean offline-first Android apps."
                ),
                education = listOf(
                    EducationEntry(
                        institution = "National Institute of Technology",
                        qualification = "B.Tech",
                        specialization = "Computer Science",
                        startYear = "2020",
                        endYear = "2024",
                        grade = "8.9 CGPA"
                    )
                ),
                technicalSkills = listOf("Kotlin", "Jetpack Compose", "Room", "Firebase")
            )
        )
        val outFile = File(testOutputDir, "single_page.pdf")
        val result = ResumePdfGenerator.generatePdf(context, resume, outputFile = outFile)
        assertTrue("Expected PDF generation to succeed: ${result.exceptionOrNull()}", result.isSuccess)
        val generated = result.getOrThrow()
        assertTrue(generated.file.exists())
        assertTrue(generated.file.length() > 100L)
        assertEquals(1, generated.pageCount)
        assertPdfMagicHeader(generated.file)
    }

    @Test
    fun `long multi page resume splits cleanly for both single column and two column layouts`() = runTest {
        val manyExperiences = (1..12).map { idx ->
            WorkExperienceEntry(
                company = "Enterprise Tech Corp #$idx",
                jobTitle = "Senior Software Architect $idx",
                employmentType = "Full-time",
                startDate = "Jan 2020",
                endDate = "Dec 2025",
                responsibilities = (1..5).joinToString("\n") { b ->
                    "Designed resilient microservice pipeline #$b handling high throughput event streams with automated observability and zero-downtime blue-green rollouts."
                },
                achievements = "Reduced P99 API latency by 42% and mentored 8 junior engineers across distributed teams."
            )
        }

        for (tplId in listOf("executive_professional", "it_developer", "creative_professional", "elegant_two_column")) {
            val longResume = buildSampleResume(templateId = tplId).copy(
                payload = buildSampleResume().payload.copy(experience = manyExperiences)
            )
            val outFile = File(testOutputDir, "long_$tplId.pdf")
            val result = ResumePdfGenerator.generatePdf(context, longResume, outputFile = outFile)
            assertTrue("Template $tplId failed: ${result.exceptionOrNull()}", result.isSuccess)
            val generated = result.getOrThrow()
            assertTrue("Template $tplId expected >= 2 pages, got ${generated.pageCount}", generated.pageCount >= 2)
            assertPdfMagicHeader(generated.file)
        }
    }

    @Test
    fun `resume with empty optional sections generates cleanly without crash`() = runTest {
        val minimalResume = ResumeDocument(
            ownerUid = "uid_min",
            title = "Minimal Resume",
            category = ResumeCategory.STUDENT,
            templateId = "student_resume",
            payload = ResumePayload(
                personalInformation = PersonalInformation(
                    fullName = "Jordan Lee",
                    email = "jordan@example.com"
                )
            )
        )
        val outFile = File(testOutputDir, "minimal.pdf")
        val result = ResumePdfGenerator.generatePdf(context, minimalResume, outputFile = outFile)
        assertTrue("Failed: ${result.exceptionOrNull()}", result.isSuccess)
        val generated = result.getOrThrow()
        assertEquals(1, generated.pageCount)
        assertTrue(generated.file.length() > 100L)
    }

    @Test
    fun `all 10 templates have unique layout styles and render valid pdf files with custom options`() = runTest {
        val templates = TemplateCatalog.allTemplates
        assertEquals(10, templates.size)
        assertEquals(5, templates.count { !it.isPremium })
        assertEquals(5, templates.count { it.isPremium })
        // Every single one of the 10 templates MUST have a distinct layout style!
        assertEquals(TemplateLayoutStyle.entries.size, templates.map { it.layoutStyle }.distinct().size)

        val customStyle = ResumeStyleOptions(
            accentHexOverride = "#0F766E",
            fontScale = PdfFontScale.SPACIOUS,
            showDividers = true,
            useSkillChips = true
        )

        for (template in templates) {
            val resume = buildSampleResume(templateId = template.id)
            val outFile = File(testOutputDir, "${template.id}.pdf")
            val result = ResumePdfGenerator.generatePdf(
                context = context,
                resume = resume,
                template = template,
                styleOptions = customStyle,
                outputFile = outFile
            )
            assertTrue(
                "Template ${template.id} failed PDF generation: ${result.exceptionOrNull()}",
                result.isSuccess
            )
            val generated = result.getOrThrow()
            assertTrue(generated.file.exists() && generated.file.length() > 100L)
            assertPdfMagicHeader(generated.file)
        }
    }

    @Test
    fun `unicode international text renders cleanly into pdf`() = runTest {
        val unicodeResume = buildSampleResume(templateId = "modern_minimal").copy(
            title = "Multilingual Resume",
            payload = ResumePayload(
                personalInformation = PersonalInformation(
                    fullName = "Aarav Sharma — José García / 山田太郎",
                    professionalTitle = "Développeur Senior • सॉफ्टवेयर इंजीनियर",
                    location = "München, España & 東京",
                    summary = "Built multilingual localization pipelines supporting العربية, हिन्दी, 日本語, and Français with UTF-8 fidelity."
                ),
                languages = listOf(
                    LanguageEntry(language = "English", proficiency = "Native"),
                    LanguageEntry(language = "हिन्दी (Hindi)", proficiency = "Native"),
                    LanguageEntry(language = "日本語", proficiency = "Conversational")
                )
            )
        )
        val outFile = File(testOutputDir, "unicode.pdf")
        val result = ResumePdfGenerator.generatePdf(context, unicodeResume, outputFile = outFile)
        assertTrue("Failed: ${result.exceptionOrNull()}", result.isSuccess)
        assertPdfMagicHeader(result.getOrThrow().file)
    }

    @Test
    fun `share intent uses secure FileProvider content uri and never raw file uri`() = runTest {
        val resume = buildSampleResume(templateId = "classic_ats")
        val outFile = File(testOutputDir, "share_test.pdf")
        val pdfFile = ResumePdfGenerator.generatePdf(context, resume, outputFile = outFile).getOrThrow().file

        val chooserIntent = ResumePdfGenerator.buildSharePdfIntent(context, pdfFile, resume.title)
        assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
        @Suppress("DEPRECATION")
        val innerIntent = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(innerIntent)
        assertEquals(Intent.ACTION_SEND, innerIntent!!.action)
        assertEquals("application/pdf", innerIntent.type)
        assertTrue((innerIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        @Suppress("DEPRECATION")
        val uri = innerIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        assertEquals("content", uri!!.scheme)
        assertEquals("${context.packageName}.fileprovider", uri.authority)
    }

    private fun assertPdfMagicHeader(file: File) {
        val header = file.inputStream().use { stream ->
            val buf = ByteArray(5)
            val read = stream.read(buf)
            String(buf, 0, read.coerceAtLeast(0), Charsets.US_ASCII)
        }
        assertEquals("%PDF-", header)
    }

    private fun buildSampleResume(templateId: String = "classic_ats"): ResumeDocument = ResumeDocument(
        ownerUid = "uid_pdf_test",
        title = "Software Engineer Resume",
        category = ResumeCategory.IT_PROFESSIONAL,
        templateId = templateId,
        payload = ResumePayload(
            personalInformation = PersonalInformation(
                fullName = "Ananya Verma",
                professionalTitle = "Android & Kotlin Engineer",
                email = "ananya@example.com",
                phone = "+91 9876543210",
                location = "Bengaluru, India",
                linkedIn = "linkedin.com/in/ananya",
                github = "github.com/ananya",
                summary = "Detail-oriented mobile developer experienced with Kotlin, Jetpack Compose, Room, and Firebase."
            ),
            education = listOf(
                EducationEntry(
                    institution = "National Institute of Technology",
                    qualification = "B.Tech",
                    specialization = "Computer Science",
                    startYear = "2020",
                    endYear = "2024",
                    grade = "8.9 CGPA"
                )
            ),
            experience = listOf(
                WorkExperienceEntry(
                    company = "CloudScale Systems",
                    jobTitle = "Android Developer",
                    employmentType = "Full-time",
                    startDate = "Jul 2024",
                    endDate = "Present",
                    responsibilities = "Built offline-first Compose modules with Room and WorkManager sync.",
                    achievements = "Improved startup performance by 30%."
                )
            ),
            internships = listOf(
                InternshipEntry(
                    organization = "FinEdge Labs",
                    role = "Mobile Intern",
                    duration = "Summer 2023",
                    description = "Implemented automated UI tests and dark theme accessibility."
                )
            ),
            skills = listOf("Agile", "Clean Architecture"),
            technicalSkills = listOf("Kotlin", "Jetpack Compose", "SQLite/Room", "Firebase"),
            softSkills = listOf("Communication", "Problem Solving"),
            projects = listOf(
                ProjectEntry(
                    name = "Smart Transit Companion",
                    technologies = "Kotlin, Compose, Retrofit",
                    duration = "2024",
                    description = "Real-time commuter planner with offline timetable caching."
                )
            ),
            certifications = listOf(
                CertificationEntry(name = "Associate Android Developer", issuer = "Google", date = "2024")
            ),
            languages = listOf(LanguageEntry(language = "English", proficiency = "Fluent")),
            achievements = listOf("Winner of National Campus Hackathon 2023"),
            awards = listOf(AwardEntry(title = "Dean's List", issuer = "NIT", year = "2023")),
            volunteerExperience = listOf(
                VolunteerEntry(organization = "Code4Students", role = "Mentor", duration = "2022-2023")
            ),
            references = listOf(
                ReferenceEntry(name = "Dr. R. Menon", roleAndCompany = "Professor, NIT", contact = "Available upon request")
            )
        )
    )
}
