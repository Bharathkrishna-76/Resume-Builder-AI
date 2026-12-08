package com.example.resumecraft.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlaylistAdd
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.resumecraft.domain.model.AwardEntry
import com.example.resumecraft.domain.model.CertificationEntry
import com.example.resumecraft.domain.model.EducationEntry
import com.example.resumecraft.domain.model.InternshipEntry
import com.example.resumecraft.domain.model.LanguageEntry
import com.example.resumecraft.domain.model.PresetSentenceItem
import com.example.resumecraft.domain.model.PresetSentenceSection
import com.example.resumecraft.domain.model.ProjectEntry
import com.example.resumecraft.domain.model.ReferenceEntry
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumePresets
import com.example.resumecraft.domain.model.ResumeSectionType
import com.example.resumecraft.domain.model.VolunteerEntry
import com.example.resumecraft.domain.model.WorkExperienceEntry
import kotlinx.coroutines.delay

private enum class BuilderStep(val label: String) {
    BASICS("Personal"),
    SUMMARY("Summary & Objective"),
    EDUCATION("Education"),
    EXPERIENCE("Experience"),
    INTERNSHIPS("Internships"),
    SKILLS("Skills"),
    PROJECTS("Projects"),
    MORE("Extras"),
    ORDER("Order")
}

private data class ActivePresetPicker(
    val section: PresetSentenceSection,
    val onInsert: (text: String, append: Boolean) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ResumeBuilderScreen(
    resume: ResumeDocument,
    onSave: (ResumeDocument) -> Unit,
    onPreviewPdf: (String) -> Unit,
    onBack: () -> Unit
) {
    var draft by remember(resume.resumeId) { mutableStateOf(resume) }
    var activeStep by remember { mutableStateOf(BuilderStep.BASICS) }
    var saveIndicator by remember { mutableStateOf("Saved") }
    var validationErrors by remember { mutableStateOf<List<String>>(emptyList()) }
    var activePresetPicker by remember { mutableStateOf<ActivePresetPicker?>(null) }

    // Debounced offline-first autosave (650ms)
    LaunchedEffect(draft) {
        if (draft == resume) return@LaunchedEffect
        saveIndicator = "Saving..."
        delay(650)
        onSave(draft)
        saveIndicator = "Saved locally"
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
                        Text(
                            text = "$saveIndicator • ${draft.completionPercent()}% complete",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            onSave(draft)
                            onBack()
                        },
                        modifier = Modifier.testTag("builder_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val errs = draft.validateForSave()
                            validationErrors = errs
                            onSave(draft)
                            if (errs.isEmpty()) {
                                onPreviewPdf(draft.resumeId)
                            }
                        },
                        modifier = Modifier.testTag("builder_preview_pdf_button")
                    ) {
                        Icon(Icons.Filled.PictureAsPdf, contentDescription = "Preview Resume PDF")
                    }
                    TextButton(
                        onClick = {
                            validationErrors = draft.validateForSave()
                            onSave(draft)
                            saveIndicator = "Saved"
                        },
                        modifier = Modifier.testTag("builder_save_button")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Horizontal section step selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BuilderStep.entries.forEach { step ->
                    FilterChip(
                        selected = activeStep == step,
                        onClick = { activeStep = step },
                        label = { Text(step.label) },
                        modifier = Modifier.testTag("builder_step_${step.name.lowercase()}")
                    )
                }
            }

            if (validationErrors.isNotEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        validationErrors.forEach { err ->
                            Text("• $err", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeStep) {
                    BuilderStep.BASICS -> {
                        item {
                            SectionCard("Resume Metadata") {
                                BuilderField("Resume Title", draft.title) {
                                    draft = draft.copy(title = it)
                                }
                                Text("Category", style = MaterialTheme.typography.labelMedium)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ResumeCategory.entries.forEach { cat ->
                                        FilterChip(
                                            selected = draft.category == cat,
                                            onClick = { draft = draft.copy(category = cat) },
                                            label = { Text(cat.displayName) }
                                        )
                                    }
                                }
                            }
                        }
                        item {
                            val p = draft.payload.personalInformation
                            SectionCard("Personal Information") {
                                BuilderField("Full Name *", p.fullName) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(fullName = it)))
                                }
                                BuilderField("Professional Title (e.g., Software Developer)", p.professionalTitle) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(professionalTitle = it)))
                                }
                                BuilderField("Email Address", p.email) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(email = it)))
                                }
                                BuilderField("Phone Number", p.phone) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(phone = it)))
                                }
                                BuilderField("Location (City, Country)", p.location) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(location = it)))
                                }
                                BuilderField("LinkedIn URL", p.linkedIn) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(linkedIn = it)))
                                }
                                BuilderField("GitHub URL", p.github) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(github = it)))
                                }
                                BuilderField("Portfolio / Website", p.portfolio) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(portfolio = it)))
                                }
                            }
                        }
                    }

                    BuilderStep.SUMMARY -> {
                        val p = draft.payload.personalInformation
                        item {
                            SectionCard("Career Objective") {
                                Text(
                                    text = "Choose a ready-made objective tailored for students, freshers, IT, or experienced roles — or write your own.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                BuilderField(
                                    label = "Career Objective",
                                    value = p.objective,
                                    minLines = 3
                                ) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(objective = it)))
                                }
                                PresetActionRow(
                                    buttonLabel = "Choose Pre-written Career Objective",
                                    testTag = "preset_career_objective_btn",
                                    onClick = {
                                        activePresetPicker = ActivePresetPicker(
                                            section = PresetSentenceSection.CAREER_OBJECTIVE
                                        ) { chosen, append ->
                                            val updated = mergeText(p.objective, chosen, append)
                                            draft = draft.copy(
                                                payload = draft.payload.copy(
                                                    personalInformation = draft.payload.personalInformation.copy(objective = updated)
                                                )
                                            )
                                        }
                                    }
                                )
                            }
                        }

                        item {
                            SectionCard("Professional Summary") {
                                Text(
                                    text = "Highlight your top qualifications, core strengths, and measurable career value in 2–4 concise sentences.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                BuilderField(
                                    label = "Professional Summary",
                                    value = p.summary,
                                    minLines = 4
                                ) {
                                    draft = draft.copy(payload = draft.payload.copy(personalInformation = p.copy(summary = it)))
                                }
                                PresetActionRow(
                                    buttonLabel = "Choose Pre-written Summary",
                                    testTag = "preset_summary_btn",
                                    onClick = {
                                        activePresetPicker = ActivePresetPicker(
                                            section = PresetSentenceSection.PROFESSIONAL_SUMMARY
                                        ) { chosen, append ->
                                            val updated = mergeText(p.summary, chosen, append)
                                            draft = draft.copy(
                                                payload = draft.payload.copy(
                                                    personalInformation = draft.payload.personalInformation.copy(summary = updated)
                                                )
                                            )
                                        }
                                    }
                                )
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
                                PresetActionRow(
                                    buttonLabel = "Add Pre-written Responsibility",
                                    testTag = "preset_responsibility_btn_${exp.id}",
                                    onClick = {
                                        activePresetPicker = ActivePresetPicker(
                                            section = PresetSentenceSection.WORK_RESPONSIBILITIES
                                        ) { chosen, append ->
                                            val current = draft.payload.experience.firstOrNull { it.id == exp.id } ?: exp
                                            updateExp(current.copy(responsibilities = mergeBulletLine(current.responsibilities, chosen, append)))
                                        }
                                    }
                                )
                                BuilderField("Achievements (one per line)", exp.achievements, minLines = 2) { updateExp(exp.copy(achievements = it)) }
                                PresetActionRow(
                                    buttonLabel = "Add Pre-written Achievement",
                                    testTag = "preset_work_achievement_btn_${exp.id}",
                                    onClick = {
                                        activePresetPicker = ActivePresetPicker(
                                            section = PresetSentenceSection.WORK_ACHIEVEMENTS
                                        ) { chosen, append ->
                                            val current = draft.payload.experience.firstOrNull { it.id == exp.id } ?: exp
                                            updateExp(current.copy(achievements = mergeBulletLine(current.achievements, chosen, append)))
                                        }
                                    }
                                )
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
                                PresetActionRow(
                                    buttonLabel = "Insert Pre-written Internship Bullet",
                                    testTag = "preset_internship_btn_${item.id}",
                                    onClick = {
                                        activePresetPicker = ActivePresetPicker(
                                            section = PresetSentenceSection.INTERNSHIP_DESCRIPTION
                                        ) { chosen, append ->
                                            val current = draft.payload.internships.firstOrNull { it.id == item.id } ?: item
                                            upd(current.copy(description = mergeBulletLine(current.description, chosen, append)))
                                        }
                                    }
                                )
                            }
                        }
                    }

                    BuilderStep.SKILLS -> {
                        item {
                            SectionCard("Quick-Add Role Skill Packs") {
                                Text(
                                    text = "Tap a starter pack to add curated Technical, Core, and Soft skills in one click.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ResumePresets.skillPacks.forEach { pack ->
                                        OutlinedButton(
                                            onClick = {
                                                val p = draft.payload
                                                draft = draft.copy(
                                                    payload = p.copy(
                                                        technicalSkills = (p.technicalSkills + pack.technicalSkills).distinct(),
                                                        skills = (p.skills + pack.coreSkills).distinct(),
                                                        softSkills = (p.softSkills + pack.softSkills).distinct()
                                                    )
                                                )
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("skill_pack_${pack.id}")
                                        ) {
                                            Icon(Icons.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(pack.title)
                                        }
                                    }
                                }
                            }
                        }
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
                                PresetActionRow(
                                    buttonLabel = "Insert Pre-written Project Sentence",
                                    testTag = "preset_project_btn_${proj.id}",
                                    onClick = {
                                        activePresetPicker = ActivePresetPicker(
                                            section = PresetSentenceSection.PROJECT_DESCRIPTION
                                        ) { chosen, append ->
                                            val current = draft.payload.projects.firstOrNull { it.id == proj.id } ?: proj
                                            upd(current.copy(description = mergeBulletLine(current.description, chosen, append)))
                                        }
                                    }
                                )
                            }
                        }
                    }

                    BuilderStep.MORE -> {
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

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SkillTagEditor(
                                    title = "Achievements",
                                    tags = draft.payload.achievements,
                                    placeholder = "e.g., Winner, National Hackathon 2025",
                                    onUpdate = { draft = draft.copy(payload = draft.payload.copy(achievements = it)) }
                                )
                                PresetActionRow(
                                    buttonLabel = "Add Pre-written Achievement Line",
                                    testTag = "preset_general_achievement_btn",
                                    onClick = {
                                        activePresetPicker = ActivePresetPicker(
                                            section = PresetSentenceSection.ACHIEVEMENT_LINES
                                        ) { chosen, _ ->
                                            val current = draft.payload.achievements
                                            if (!current.contains(chosen)) {
                                                draft = draft.copy(payload = draft.payload.copy(achievements = current + chosen))
                                            }
                                        }
                                    }
                                )
                            }
                        }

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

    activePresetPicker?.let { picker ->
        PresetSentencePickerDialog(
            section = picker.section,
            initialCategory = draft.category,
            onSelect = { text, append ->
                picker.onInsert(text, append)
                activePresetPicker = null
            },
            onDismiss = { activePresetPicker = null }
        )
    }
}

@Composable
private fun PresetActionRow(
    buttonLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp)
    ) {
        Icon(Icons.Filled.FormatQuote, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(buttonLabel)
    }
}

@Composable
private fun PresetSentencePickerDialog(
    section: PresetSentenceSection,
    initialCategory: ResumeCategory,
    onSelect: (text: String, append: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCategory by remember(section) {
        val exactCount = ResumePresets.allSentences.count { it.section == section && it.category == initialCategory }
        mutableStateOf<ResumeCategory?>(if (exactCount > 0) initialCategory else null)
    }

    val matching = remember(section, selectedCategory) {
        ResumePresets.sentencesFor(section, selectedCategory)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(section.title, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = section.helperHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                    ResumeCategory.entries.forEach { cat ->
                        val hasItems = ResumePresets.allSentences.any { it.section == section && it.category == cat }
                        if (hasItems) {
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.displayName) }
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(matching, key = { it.id }) { preset: PresetSentenceItem ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(preset.text, section.supportsAppendLine) },
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "${preset.category.displayName} • ${preset.tag}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = preset.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    if (section.supportsAppendLine) {
                                        TextButton(onClick = { onSelect(preset.text, false) }) {
                                            Text("Replace")
                                        }
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Button(
                                            onClick = { onSelect(preset.text, true) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text("Append Line")
                                        }
                                    } else {
                                        Button(
                                            onClick = { onSelect(preset.text, false) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                        ) {
                                            Text("Use Sentence")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

private fun mergeText(existing: String, incoming: String, append: Boolean): String {
    if (!append || existing.isBlank()) return incoming
    return "${existing.trim()}\n$incoming"
}

private fun mergeBulletLine(existing: String, incoming: String, append: Boolean): String {
    if (!append || existing.isBlank()) return incoming
    return "${existing.trimEnd()}\n$incoming"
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
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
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
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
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
