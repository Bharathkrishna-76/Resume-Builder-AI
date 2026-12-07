package com.example.resumecraft.domain.model

import com.squareup.moshi.JsonClass
import java.util.UUID

enum class ResumeCategory(
    val displayName: String,
    val subtitle: String,
    val defaultTemplateId: String
) {
    STUDENT("Student", "Highlight coursework, GPA, projects & internships", "student_resume"),
    FRESHER("Fresher", "Showcase academic achievements & core skills", "fresher_resume"),
    EXPERIENCED("Experienced", "Focus on impact, leadership & career trajectory", "classic_ats"),
    IT_PROFESSIONAL("IT Professional", "Emphasize tech stack, systems & GitHub projects", "it_developer"),
    GENERAL("General Job Seeker", "Balanced ATS-ready layout for any industry", "simple_professional");

    companion object {
        fun fromRaw(raw: String?): ResumeCategory =
            entries.firstOrNull { it.name == raw } ?: GENERAL
    }
}

enum class ResumeSectionType(val key: String, val label: String) {
    SUMMARY("summary", "Professional Summary"),
    OBJECTIVE("objective", "Career Objective"),
    EDUCATION("education", "Education"),
    EXPERIENCE("experience", "Work Experience"),
    INTERNSHIPS("internships", "Internships"),
    SKILLS("skills", "Skills"),
    PROJECTS("projects", "Projects"),
    CERTIFICATIONS("certifications", "Certifications"),
    LANGUAGES("languages", "Languages"),
    ACHIEVEMENTS("achievements", "Achievements"),
    AWARDS("awards", "Awards"),
    VOLUNTEER("volunteer", "Volunteer Experience"),
    REFERENCES("references", "References");

    companion object {
        val defaultOrder: List<String> = entries.map { it.key }
        fun fromKey(key: String): ResumeSectionType? = entries.firstOrNull { it.key == key }
    }
}

enum class SyncStatus {
    SYNCED,
    PENDING_UPLOAD,
    PENDING_DELETE,
    CONFLICT,
    FAILED;

    companion object {
        fun fromRaw(raw: String?): SyncStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_UPLOAD
    }
}

enum class SubscriptionStatus {
    FREE,
    PREMIUM,
    EXPIRED;

    companion object {
        fun fromRaw(raw: String?): SubscriptionStatus =
            entries.firstOrNull { it.name == raw } ?: FREE
    }
}

enum class ThemePreference(val label: String) {
    SYSTEM("System Default"),
    LIGHT("Light Mode"),
    DARK("Dark Mode");

    companion object {
        fun fromRaw(raw: String?): ThemePreference =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

data class ResumeTemplate(
    val id: String,
    val name: String,
    val description: String,
    val isPremium: Boolean,
    val isAtsOptimized: Boolean,
    val isTwoColumn: Boolean,
    val accentHex: Long,
    val secondaryHex: Long,
    val recommendedFor: String
)

object TemplateCatalog {
    val allTemplates: List<ResumeTemplate> = listOf(
        // FREE TEMPLATES (1-5)
        ResumeTemplate(
            id = "classic_ats",
            name = "Classic ATS",
            description = "Clean single-column chronological layout engineered for ATS readability.",
            isPremium = false,
            isAtsOptimized = true,
            isTwoColumn = false,
            accentHex = 0xFF1E293B,
            secondaryHex = 0xFF475569,
            recommendedFor = "All Industries"
        ),
        ResumeTemplate(
            id = "simple_professional",
            name = "Simple Professional",
            description = "Timeless typographic hierarchy with understated navy accents.",
            isPremium = false,
            isAtsOptimized = true,
            isTwoColumn = false,
            accentHex = 0xFF0F4C81,
            secondaryHex = 0xFF334155,
            recommendedFor = "General & Corporate"
        ),
        ResumeTemplate(
            id = "student_resume",
            name = "Student Resume",
            description = "Education-first format showcasing projects, coursework, and internships.",
            isPremium = false,
            isAtsOptimized = true,
            isTwoColumn = false,
            accentHex = 0xFF0D9488,
            secondaryHex = 0xFF115E59,
            recommendedFor = "University Students"
        ),
        ResumeTemplate(
            id = "fresher_resume",
            name = "Fresher Resume",
            description = "Structured entry-level layout highlighting skills and hands-on projects.",
            isPremium = false,
            isAtsOptimized = true,
            isTwoColumn = false,
            accentHex = 0xFF2563EB,
            secondaryHex = 0xFF1E40AF,
            recommendedFor = "Recent Graduates"
        ),
        ResumeTemplate(
            id = "modern_minimal",
            name = "Modern Minimal",
            description = "Generous whitespace and crisp horizontal dividers for effortless scanning.",
            isPremium = false,
            isAtsOptimized = true,
            isTwoColumn = false,
            accentHex = 0xFF111827,
            secondaryHex = 0xFF6B7280,
            recommendedFor = "Product & Tech"
        ),
        // PREMIUM TEMPLATES (6-10)
        ResumeTemplate(
            id = "executive_professional",
            name = "Executive Professional",
            description = "Authoritative dark slate header banner built for leadership profiles.",
            isPremium = true,
            isAtsOptimized = true,
            isTwoColumn = false,
            accentHex = 0xFF0F172A,
            secondaryHex = 0xFFB45309,
            recommendedFor = "Senior & Executive"
        ),
        ResumeTemplate(
            id = "modern_corporate",
            name = "Modern Corporate",
            description = "Refined corporate styling with structured impact callouts and section bars.",
            isPremium = true,
            isAtsOptimized = true,
            isTwoColumn = false,
            accentHex = 0xFF1D4ED8,
            secondaryHex = 0xFF0F172A,
            recommendedFor = "Finance & Consulting"
        ),
        ResumeTemplate(
            id = "it_developer",
            name = "IT Developer",
            description = "Technical architecture layout featuring prominent stack badges and GitHub links.",
            isPremium = true,
            isAtsOptimized = true,
            isTwoColumn = true,
            accentHex = 0xFF047857,
            secondaryHex = 0xFF0F172A,
            recommendedFor = "Software Engineers"
        ),
        ResumeTemplate(
            id = "creative_professional",
            name = "Creative Professional",
            description = "Distinctive editorial accent sidebar designed for designers and strategists.",
            isPremium = true,
            isAtsOptimized = false,
            isTwoColumn = true,
            accentHex = 0xFF7C3AED,
            secondaryHex = 0xFF312E81,
            recommendedFor = "Design & Marketing"
        ),
        ResumeTemplate(
            id = "elegant_two_column",
            name = "Elegant Two Column",
            description = "Balanced two-column A4 folio pairing a clean skills rail with rich narrative.",
            isPremium = true,
            isAtsOptimized = false,
            isTwoColumn = true,
            accentHex = 0xFF0F766E,
            secondaryHex = 0xFF134E4A,
            recommendedFor = "Experienced & Hybrid"
        )
    )

    fun byId(id: String): ResumeTemplate =
        allTemplates.firstOrNull { it.id == id } ?: allTemplates.first()
}

@JsonClass(generateAdapter = true)
data class PersonalInformation(
    val fullName: String = "",
    val professionalTitle: String = "",
    val email: String = "",
    val phone: String = "",
    val location: String = "",
    val linkedIn: String = "",
    val github: String = "",
    val portfolio: String = "",
    val website: String = "",
    val summary: String = "",
    val objective: String = ""
)

@JsonClass(generateAdapter = true)
data class EducationEntry(
    val id: String = UUID.randomUUID().toString(),
    val institution: String = "",
    val qualification: String = "",
    val specialization: String = "",
    val startYear: String = "",
    val endYear: String = "",
    val grade: String = "",
    val description: String = ""
)

@JsonClass(generateAdapter = true)
data class WorkExperienceEntry(
    val id: String = UUID.randomUUID().toString(),
    val company: String = "",
    val jobTitle: String = "",
    val employmentType: String = "Full-time",
    val startDate: String = "",
    val endDate: String = "",
    val responsibilities: String = "",
    val achievements: String = ""
)

@JsonClass(generateAdapter = true)
data class InternshipEntry(
    val id: String = UUID.randomUUID().toString(),
    val organization: String = "",
    val role: String = "",
    val duration: String = "",
    val description: String = ""
)

@JsonClass(generateAdapter = true)
data class ProjectEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val technologies: String = "",
    val link: String = "",
    val duration: String = "",
    val description: String = ""
)

@JsonClass(generateAdapter = true)
data class CertificationEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val issuer: String = "",
    val date: String = "",
    val credentialUrl: String = ""
)

@JsonClass(generateAdapter = true)
data class LanguageEntry(
    val id: String = UUID.randomUUID().toString(),
    val language: String = "",
    val proficiency: String = "Professional"
)

@JsonClass(generateAdapter = true)
data class AwardEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val issuer: String = "",
    val year: String = "",
    val description: String = ""
)

@JsonClass(generateAdapter = true)
data class VolunteerEntry(
    val id: String = UUID.randomUUID().toString(),
    val organization: String = "",
    val role: String = "",
    val duration: String = "",
    val description: String = ""
)

@JsonClass(generateAdapter = true)
data class ReferenceEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val roleAndCompany: String = "",
    val contact: String = ""
)

@JsonClass(generateAdapter = true)
data class ResumePayload(
    val sectionOrder: List<String> = ResumeSectionType.defaultOrder,
    val personalInformation: PersonalInformation = PersonalInformation(),
    val education: List<EducationEntry> = emptyList(),
    val experience: List<WorkExperienceEntry> = emptyList(),
    val internships: List<InternshipEntry> = emptyList(),
    val skills: List<String> = emptyList(),
    val technicalSkills: List<String> = emptyList(),
    val softSkills: List<String> = emptyList(),
    val projects: List<ProjectEntry> = emptyList(),
    val certifications: List<CertificationEntry> = emptyList(),
    val languages: List<LanguageEntry> = emptyList(),
    val achievements: List<String> = emptyList(),
    val awards: List<AwardEntry> = emptyList(),
    val volunteerExperience: List<VolunteerEntry> = emptyList(),
    val references: List<ReferenceEntry> = emptyList()
)

data class ResumeDocument(
    val resumeId: String = "res_${UUID.randomUUID().toString().replace("-", "").take(16)}",
    val ownerUid: String = "",
    val title: String = "Untitled Resume",
    val category: ResumeCategory = ResumeCategory.STUDENT,
    val templateId: String = "classic_ats",
    val payload: ResumePayload = ResumePayload(),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val lastSyncedAtMillis: Long? = null,
    val deletedAtMillis: Long? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING_UPLOAD,
    val conflictRemoteJson: String? = null
) {
    fun validateForSave(): List<String> {
        val errors = mutableListOf<String>()
        if (title.isBlank()) errors.add("Resume title is required.")
        if (title.length > 140) errors.add("Resume title must be 140 characters or fewer.")
        if (payload.personalInformation.fullName.isBlank()) {
            errors.add("Full name is required in Personal Information.")
        }
        val email = payload.personalInformation.email
        if (email.isNotBlank() && (!email.contains("@") || !email.contains("."))) {
            errors.add("Please enter a valid email address.")
        }
        return errors
    }

    fun completionPercent(): Int {
        var score = 0
        val p = payload.personalInformation
        if (p.fullName.isNotBlank()) score += 20
        if (p.email.isNotBlank() || p.phone.isNotBlank()) score += 15
        if (p.summary.isNotBlank() || p.objective.isNotBlank()) score += 15
        if (payload.education.isNotEmpty()) score += 15
        if (payload.experience.isNotEmpty() || payload.internships.isNotEmpty()) score += 15
        if (payload.skills.isNotEmpty() || payload.technicalSkills.isNotEmpty()) score += 10
        if (payload.projects.isNotEmpty() || payload.certifications.isNotEmpty()) score += 10
        return score.coerceIn(0, 100)
    }
}

data class StudentProfile(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val profilePhoto: String? = null,
    val createdAtMillis: Long = 0L,
    val lastLoginAtMillis: Long = 0L,
    val accountStatus: String = "ACTIVE",
    val subscriptionStatus: SubscriptionStatus = SubscriptionStatus.FREE,
    val aiConsentGranted: Boolean = false
)
