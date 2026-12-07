package com.example.resumecraft.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.resumecraft.ai.AiFeatureType
import com.example.resumecraft.domain.model.AwardEntry
import com.example.resumecraft.domain.model.CertificationEntry
import com.example.resumecraft.domain.model.EducationEntry
import com.example.resumecraft.domain.model.InternshipEntry
import com.example.resumecraft.domain.model.LanguageEntry
import com.example.resumecraft.domain.model.ProjectEntry
import com.example.resumecraft.domain.model.ReferenceEntry
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumeSectionType
import com.example.resumecraft.domain.model.VolunteerEntry
import com.example.resumecraft.domain.model.WorkExperienceEntry
import kotlinx.coroutines.delay

private enum class BuilderStep(val label: String) {
    PERSONAL("Personal"),
    SUMMARY("Summary"),
    EDUCATION("Education"),
    EXPERIENCE("Experience"),
    INTERNSHIPS("Internships"),
    SKILLS("Skills"),
    PROJECTS("Projects"),
    MORE("Extras"),
    ORDER("Order")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ResumeBuilderScreen(
    resume: ResumeDocument,
    onSave: (ResumeDocument) -> Unit,
    onBack: () -> Unit,
    onPreviewPdf: () -> Unit,
    onOpenAiTool: (AiFeatureType) -> Unit
) {
    var draft by remember(resume.resumeId) { mutableStateOf(resume) }
    var currentStep by remember { mutableStateOf(BuilderStep.PERSONAL) }
    var autosaveStatus by remember { mutableStateOf("Saved locally") }
    var validationErrors by remember { mutableStateOf<List<String>>(emptyList()) }

    // Keep draft synced if external AI apply or template switch updates resume revision
    LaunchedEffect(resume.revision, resume.templateId) {
        if (resume.revision > draft.revision || resume.templateId != draft.templateId) {
            draft = resume
        }
    }

    // Debounced local-first autosave (never waits for network)
    LaunchedEffect(draft) {
        autosaveStatus = "Saving..."
        delay(550L)
        onSave(draft)
        autosaveStatus = "Autosaved locally"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = draft.title.ifBlank { "Resume Builder" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = autosaveStatus,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = {
                        onSave(draft)
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            val errors = draft.validateForSave()
                            validationErrors = errors
                            onSave(draft)
                            if (errors.isEmpty()) onPreviewPdf()
                        },
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .testTag("builder_preview_pdf_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Preview")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("resume_builder_screen")
        ) {
            // Stepper Tabs
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(BuilderStep.entries) { step ->
                    FilterChip(
                        selected = currentStep == step,
                        onClick = { currentStep = step },
                        label = { Text(step.label) },
                        modifier = Modifier.testTag("builder_step_${step.name}")
                    )
                }
            }

            if (validationErrors.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        validationErrors.forEach { err ->
                            Text(
                                text = "• $err",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (currentStep) {
                    BuilderStep.PERSONAL -> {
                        item {
                            val p = draft.payload.personalInformation
                            SectionCard(title = "Resume Metadata & Personal Information") {
                                BuilderField("Resume Title *", draft.title) {
                                    draft = draft.copy(title = it.take(140))
                                }
                                BuilderField("Full Name *", p.fullName) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(fullName = it.take(120))))
                                }
                                BuilderField("Professional Title", p.professionalTitle) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(professionalTitle = it.take(140))))
                                }
                                BuilderField("Email", p.email) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(email = it.take(254))))
                                }
                                BuilderField("Phone Number", p.phone) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(phone = it.take(40))))
                                }
                                BuilderField("Location (City, Country)", p.location) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(location = it.take(140))))
                                }
                                BuilderField("LinkedIn URL (optional)", p.linkedIn) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(linkedIn = it.take(300))))
                                }
                                BuilderField("GitHub URL (optional)", p.github) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(github = it.take(300))))
                                }
                                BuilderField("Portfolio URL (optional)", p.portfolio) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(portfolio = it.take(300))))
                                }
                                BuilderField("Professional Website (optional)", p.website) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(website = it.take(300))))
                                }
                            }
                        }
                    }

                    BuilderStep.SUMMARY -> {
                        item {
                            val p = draft.payload.personalInformation
                            SectionCard(title = "Professional Summary & Career Objective") {
                                BuilderField("Professional Summary (optional)", p.summary, minLines = 4) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(summary = it.take(2500))))
                                }
                                OutlinedButton(onClick = { onOpenAiTool(AiFeatureType.PROFESSIONAL_SUMMARY) }) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Polish Summary with AI")
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                BuilderField("Career Objective (optional, great for students/freshers)", p.objective, minLines = 3) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(objective = it.take(1500))))
                                }
                                OutlinedButton(onClick = { onOpenAiTool(AiFeatureType.IMPROVE_OBJECTIVE) }) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Improve Objective with AI")
                                }
                            }
                        }
                    }

                    BuilderStep.EDUCATION -> {
                        item {
                            SectionHeaderAction("Education", "Add Education") {
                                draft = draft.copy(
                                    payload = draft.payload.copy(
                                        education = draft.payload.education + EducationEntry()
                                    )
                                )
                            }
                        }
                        items(draft.payload.education, key = { it.id }) { edu ->
                            EntryCard(title = edu.institution.ifBlank { "Education Record" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(education = draft.payload.education.filterNot { it.id == edu.id }))
                            }) {
                                fun updateEdu(updated: EducationEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(education = draft.payload.education.map { if (it.id == edu.id) updated else it }))
                                }
                                BuilderField("Institution", edu.institution) { updateEdu(edu.copy(institution = it)) }
                                BuilderField("Qualification / Degree", edu.qualification) { updateEdu(edu.copy(qualification = it)) }
                                BuilderField("Specialization / Major", edu.specialization) { updateEdu(edu.copy(specialization = it)) }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BuilderField("Start Year", edu.startYear, Modifier.weight(1f)) { updateEdu(edu.copy(startYear = it)) }
                                    BuilderField("End Year", edu.endYear, Modifier.weight(1f)) { updateEdu(edu.copy(endYear = it)) }
                                }
                                BuilderField("Grade / CGPA (optional)", edu.grade) { updateEdu(edu.copy(grade = it)) }
                                BuilderField("Description / Coursework", edu.description, minLines = 2) { updateEdu(edu.copy(description = it)) }
                            }
                        }
                    }

                    BuilderStep.EXPERIENCE -> {
                        item {
                            SectionHeaderAction("Work Experience", "Add Experience") {
                                draft = draft.copy(
                                    payload = draft.payload.copy(
                                        experience = draft.payload.experience + WorkExperienceEntry()
                                    )
                                )
                            }
                        }
                        items(draft.payload.experience, key = { it.id }) { exp ->
                            EntryCard(title = exp.jobTitle.ifBlank { "Work Experience" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(experience = draft.payload.experience.filterNot { it.id == exp.id }))
                            }) {
                                fun updateExp(updated: WorkExperienceEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(experience = draft.payload.experience.map { if (it.id == exp.id) updated else it }))
                                }
                                BuilderField("Company", exp.company) { updateExp(exp.copy(company = it)) }
                                BuilderField("Job Title", exp.jobTitle) { updateExp(exp.copy(jobTitle = it)) }
                                BuilderField("Employment Type (Full-time, Contract...)", exp.employmentType) { updateExp(exp.copy(employmentType = it)) }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BuilderField("Start Date", exp.startDate, Modifier.weight(1f)) { updateExp(exp.copy(startDate = it)) }
                                    BuilderField("End Date", exp.endDate, Modifier.weight(1f)) { updateExp(exp.copy(endDate = it)) }
                                }
                                BuilderField("Responsibilities (one per line)", exp.responsibilities, minLines = 3) { updateExp(exp.copy(responsibilities = it)) }
                                BuilderField("Achievements (one per line)", exp.achievements, minLines = 2) { updateExp(exp.copy(achievements = it)) }
                                OutlinedButton(onClick = { onOpenAiTool(AiFeatureType.REWRITE_EXPERIENCE) }) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Rewrite Experience with AI")
                                }
                            }
                        }
                    }

                    BuilderStep.INTERNSHIPS -> {
                        item {
                            SectionHeaderAction("Internships", "Add Internship") {
                                draft = draft.copy(
                                    payload = draft.payload.copy(
                                        internships = draft.payload.internships + InternshipEntry()
                                    )
                                )
                            }
                        }
                        items(draft.payload.internships, key = { it.id }) { item ->
                            EntryCard(title = item.role.ifBlank { "Internship" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(internships = draft.payload.internships.filterNot { it.id == item.id }))
                            }) {
                                fun upd(u: InternshipEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(internships = draft.payload.internships.map { if (it.id == item.id) u else it }))
                                }
                                BuilderField("Organization", item.organization) { upd(item.copy(organization = it)) }
                                BuilderField("Role", item.role) { upd(item.copy(role = it)) }
                                BuilderField("Duration", item.duration) { upd(item.copy(duration = it)) }
                                BuilderField("Description", item.description, minLines = 3) { upd(item.copy(description = it)) }
                            }
                        }
                    }

                    BuilderStep.SKILLS -> {
                        item {
                            SkillTagEditor(
                                title = "Technical Skills",
                                tags = draft.payload.technicalSkills,
                                placeholder = "e.g., Kotlin, Jetpack Compose, SQL",
                                onUpdate = { draft = draft.copy(payload = draft.payload.copy(technicalSkills = it)) }
                            )
                        }
                        item {
                            SkillTagEditor(
                                title = "Core / Domain Skills",
                                tags = draft.payload.skills,
                                placeholder = "e.g., Data Analysis, Financial Modeling",
                                onUpdate = { draft = draft.copy(payload = draft.payload.copy(skills = it)) }
                            )
                        }
                        item {
                            SkillTagEditor(
                                title = "Soft Skills",
                                tags = draft.payload.softSkills,
                                placeholder = "e.g., Communication, Problem Solving",
                                onUpdate = { draft = draft.copy(payload = draft.payload.copy(softSkills = it)) }
                            )
                        }
                        item {
                            OutlinedButton(
                                onClick = { onOpenAiTool(AiFeatureType.SUGGEST_SKILLS) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Get AI Skill Suggestions")
                            }
                        }
                    }

                    BuilderStep.PROJECTS -> {
                        item {
                            SectionHeaderAction("Projects", "Add Project") {
                                draft = draft.copy(
                                    payload = draft.payload.copy(
                                        projects = draft.payload.projects + ProjectEntry()
                                    )
                                )
                            }
                        }
                        items(draft.payload.projects, key = { it.id }) { proj ->
                            EntryCard(title = proj.name.ifBlank { "Project" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(projects = draft.payload.projects.filterNot { it.id == proj.id }))
                            }) {
                                fun upd(u: ProjectEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(projects = draft.payload.projects.map { if (it.id == proj.id) u else it }))
                                }
                                BuilderField("Project Name", proj.name) { upd(proj.copy(name = it)) }
                                BuilderField("Technologies Used", proj.technologies) { upd(proj.copy(technologies = it)) }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BuilderField("Duration", proj.duration, Modifier.weight(1f)) { upd(proj.copy(duration = it)) }
                                    BuilderField("Repo / Live Link", proj.link, Modifier.weight(1f)) { upd(proj.copy(link = it)) }
                                }
                                BuilderField("Description & Impact", proj.description, minLines = 3) { upd(proj.copy(description = it)) }
                                OutlinedButton(onClick = { onOpenAiTool(AiFeatureType.IMPROVE_PROJECT) }) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Improve Project Description with AI")
                                }
                            }
                        }
                    }

                    BuilderStep.MORE -> {
                        // Certifications
                        item {
                            SectionHeaderAction("Certifications", "Add") {
                                draft = draft.copy(payload = draft.payload.copy(certifications = draft.payload.certifications + CertificationEntry()))
                            }
                        }
                        items(draft.payload.certifications, key = { it.id }) { cert ->
                            EntryCard(title = cert.name.ifBlank { "Certification" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(certifications = draft.payload.certifications.filterNot { it.id == cert.id }))
                            }) {
                                fun upd(u: CertificationEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(certifications = draft.payload.certifications.map { if (it.id == cert.id) u else it }))
                                }
                                BuilderField("Certification Name", cert.name) { upd(cert.copy(name = it)) }
                                BuilderField("Issuing Organization", cert.issuer) { upd(cert.copy(issuer = it)) }
                                BuilderField("Date / Year", cert.date) { upd(cert.copy(date = it)) }
                            }
                        }

                        // Languages
                        item {
                            SectionHeaderAction("Languages", "Add") {
                                draft = draft.copy(payload = draft.payload.copy(languages = draft.payload.languages + LanguageEntry()))
                            }
                        }
                        items(draft.payload.languages, key = { it.id }) { lang ->
                            EntryCard(title = lang.language.ifBlank { "Language" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(languages = draft.payload.languages.filterNot { it.id == lang.id }))
                            }) {
                                fun upd(u: LanguageEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(languages = draft.payload.languages.map { if (it.id == lang.id) u else it }))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    BuilderField("Language", lang.language, Modifier.weight(1f)) { upd(lang.copy(language = it)) }
                                    BuilderField("Proficiency", lang.proficiency, Modifier.weight(1f)) { upd(lang.copy(proficiency = it)) }
                                }
                            }
                        }

                        // Achievements
                        item {
                            SkillTagEditor(
                                title = "Achievements",
                                tags = draft.payload.achievements,
                                placeholder = "e.g., Winner, National Hackathon 2025",
                                onUpdate = { draft = draft.copy(payload = draft.payload.copy(achievements = it)) }
                            )
                        }

                        // Awards
                        item {
                            SectionHeaderAction("Awards", "Add") {
                                draft = draft.copy(payload = draft.payload.copy(awards = draft.payload.awards + AwardEntry()))
                            }
                        }
                        items(draft.payload.awards, key = { it.id }) { award ->
                            EntryCard(title = award.title.ifBlank { "Award" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(awards = draft.payload.awards.filterNot { it.id == award.id }))
                            }) {
                                fun upd(u: AwardEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(awards = draft.payload.awards.map { if (it.id == award.id) u else it }))
                                }
                                BuilderField("Award Title", award.title) { upd(award.copy(title = it)) }
                                BuilderField("Issuer & Year", "${award.issuer} ${award.year}".trim()) { upd(award.copy(issuer = it, year = "")) }
                                BuilderField("Description", award.description) { upd(award.copy(description = it)) }
                            }
                        }

                        // Volunteer Experience
                        item {
                            SectionHeaderAction("Volunteer Experience", "Add") {
                                draft = draft.copy(payload = draft.payload.copy(volunteerExperience = draft.payload.volunteerExperience + VolunteerEntry()))
                            }
                        }
                        items(draft.payload.volunteerExperience, key = { it.id }) { vol ->
                            EntryCard(title = vol.role.ifBlank { "Volunteer Role" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(volunteerExperience = draft.payload.volunteerExperience.filterNot { it.id == vol.id }))
                            }) {
                                fun upd(u: VolunteerEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(volunteerExperience = draft.payload.volunteerExperience.map { if (it.id == vol.id) u else it }))
                                }
                                BuilderField("Organization", vol.organization) { upd(vol.copy(organization = it)) }
                                BuilderField("Role", vol.role) { upd(vol.copy(role = it)) }
                                BuilderField("Duration", vol.duration) { upd(vol.copy(duration = it)) }
                                BuilderField("Description", vol.description, minLines = 2) { upd(vol.copy(description = it)) }
                            }
                        }

                        // References
                        item {
                            SectionHeaderAction("References (Optional)", "Add") {
                                draft = draft.copy(payload = draft.payload.copy(references = draft.payload.references + ReferenceEntry()))
                            }
                        }
                        items(draft.payload.references, key = { it.id }) { ref ->
                            EntryCard(title = ref.name.ifBlank { "Reference" }, onDelete = {
                                draft = draft.copy(payload = draft.payload.copy(references = draft.payload.references.filterNot { it.id == ref.id }))
                            }) {
                                fun upd(u: ReferenceEntry) {
                                    draft = draft.copy(payload = draft.payload.copy(references = draft.payload.references.map { if (it.id == ref.id) u else it }))
                                }
                                BuilderField("Reference Name", ref.name) { upd(ref.copy(name = it)) }
                                BuilderField("Title & Company", ref.roleAndCompany) { upd(ref.copy(roleAndCompany = it)) }
                                BuilderField("Contact (Email / Phone)", ref.contact) { upd(ref.copy(contact = it)) }
                            }
                        }
                    }

                    BuilderStep.ORDER -> {
                        item {
                            Text(
                                text = "Reorder Resume Sections",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Move sections up or down to match your career stage. Empty optional sections are automatically omitted in PDF export.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val order = draft.payload.sectionOrder.ifEmpty { ResumeSectionType.defaultOrder }
                        items(order.indices.toList()) { idx ->
                            val key = order[idx]
                            val label = ResumeSectionType.fromKey(key)?.label ?: key
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${idx + 1}. $label", style = MaterialTheme.typography.bodyLarge)
                                    Row {
                                        IconButton(
                                            enabled = idx > 0,
                                            onClick = {
                                                val mutable = order.toMutableList()
                                                val tmp = mutable[idx - 1]
                                                mutable[idx - 1] = mutable[idx]
                                                mutable[idx] = tmp
                                                draft = draft.copy(payload = draft.payload.copy(sectionOrder = mutable))
                                            }
                                        ) {
                                            Icon(Icons.Filled.ArrowUpward, contentDescription = "Move section up")
                                        }
                                        IconButton(
                                            enabled = idx < order.lastIndex,
                                            onClick = {
                                                val mutable = order.toMutableList()
                                                val tmp = mutable[idx + 1]
                                                mutable[idx + 1] = mutable[idx]
                                                mutable[idx] = tmp
                                                draft = draft.copy(payload = draft.payload.copy(sectionOrder = mutable))
                                            }
                                        ) {
                                            Icon(Icons.Filled.ArrowDownward, contentDescription = "Move section down")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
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
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun EntryCard(
    title: String,
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete entry", tint = MaterialTheme.colorScheme.error)
                }
            }
            content()
        }
    }
}

@Composable
private fun SectionHeaderAction(
    title: String,
    buttonText: String,
    onAdd: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Button(onClick = onAdd, shape = RoundedCornerShape(10.dp)) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(buttonText)
        }
    }
}

@Composable
private fun BuilderField(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    minLines: Int = 1,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        minLines = minLines,
        singleLine = minLines == 1,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SkillTagEditor(
    title: String,
    tags: List<String>,
    placeholder: String,
    onUpdate: (List<String>) -> Unit
) {
    var input by remember { mutableStateOf("") }
    SectionCard(title = title) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            )
            Button(
                onClick = {
                    val itemsToAdd = input.split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && !tags.contains(it) }
                    if (itemsToAdd.isNotEmpty()) {
                        onUpdate(tags + itemsToAdd)
                        input = ""
                    }
                }
            ) { Text("Add") }
        }
        if (tags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tags.forEach { tag ->
                    InputChip(
                        selected = false,
                        onClick = { onUpdate(tags.filterNot { it == tag }) },
                        label = { Text(tag) },
                        trailingIcon = {
                            Icon(Icons.Filled.Close, contentDescription = "Remove $tag", modifier = Modifier.size(14.dp))
                        }
                    )
                }
            }
        }
    }
}
