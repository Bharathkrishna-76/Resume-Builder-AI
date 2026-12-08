package com.example.resumecraft.domain.model

enum class PresetSentenceSection(
    val title: String,
    val helperHint: String,
    val supportsAppendLine: Boolean = false
) {
    CAREER_OBJECTIVE(
        title = "Career Objective Samples",
        helperHint = "Pick a ready-made career objective tailored to your stage and edit any details."
    ),
    PROFESSIONAL_SUMMARY(
        title = "Professional Summary Samples",
        helperHint = "Choose a strong opening summary highlighting your strengths and impact."
    ),
    WORK_RESPONSIBILITIES(
        title = "Work Responsibilities",
        helperHint = "Tap to insert or append action-verb responsibility bullets.",
        supportsAppendLine = true
    ),
    WORK_ACHIEVEMENTS(
        title = "Work Achievements",
        helperHint = "Tap to add measurable impact statements to your experience.",
        supportsAppendLine = true
    ),
    INTERNSHIP_DESCRIPTION(
        title = "Internship Bullet Samples",
        helperHint = "Ready-to-use sentences for internships and industrial training.",
        supportsAppendLine = true
    ),
    PROJECT_DESCRIPTION(
        title = "Project Description Samples",
        helperHint = "Highlight architecture, implementation, and measurable outcomes.",
        supportsAppendLine = true
    ),
    ACHIEVEMENT_LINES(
        title = "Achievement & Award Ideas",
        helperHint = "One-tap achievement lines you can customize with your results.",
        supportsAppendLine = false
    )
}

data class PresetSentenceItem(
    val id: String,
    val section: PresetSentenceSection,
    val category: ResumeCategory,
    val tag: String,
    val text: String
)

data class SkillPackPreset(
    val id: String,
    val title: String,
    val category: ResumeCategory,
    val technicalSkills: List<String>,
    val coreSkills: List<String>,
    val softSkills: List<String>
)

/**
 * Curated offline library of pre-written sentences and skill packs for My Resume.
 * Works 100% offline with zero AI dependencies.
 */
object ResumePresets {

    val allSentences: List<PresetSentenceItem> = listOf(
        // ==================== CAREER OBJECTIVES ====================
        PresetSentenceItem(
            id = "obj_stu_1",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.STUDENT,
            tag = "Internship Seeker",
            text = "Motivated undergraduate student seeking an internship opportunity to apply academic knowledge, strengthen hands-on technical and analytical skills, and contribute meaningfully to real-world team projects."
        ),
        PresetSentenceItem(
            id = "obj_stu_2",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.STUDENT,
            tag = "Campus Placement",
            text = "Detail-oriented final-year student with strong foundations in problem solving and project execution, looking to begin my career in a growth-focused organization where I can learn fast and deliver reliable results."
        ),
        PresetSentenceItem(
            id = "obj_stu_3",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.STUDENT,
            tag = "Research & Projects",
            text = "Curious and dedicated student eager to join a collaborative engineering or research team, bringing strong coursework discipline, practical lab experience, and a commitment to continuous learning."
        ),
        PresetSentenceItem(
            id = "obj_fresh_1",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.FRESHER,
            tag = "Entry-Level Role",
            text = "Enthusiastic recent graduate seeking an entry-level position to leverage my academic training, internship exposure, and strong work ethic while contributing to team objectives and organizational growth."
        ),
        PresetSentenceItem(
            id = "obj_fresh_2",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.FRESHER,
            tag = "Fast Learner",
            text = "Ambitious fresher with hands-on project experience and strong communication skills, aiming to secure a challenging starter role where I can solve practical business problems and grow professionally."
        ),
        PresetSentenceItem(
            id = "obj_fresh_3",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.FRESHER,
            tag = "Graduate Trainee",
            text = "Goal-driven graduate looking for a trainee or associate role that values adaptability, analytical thinking, and quality execution while offering structured mentorship and long-term career progression."
        ),
        PresetSentenceItem(
            id = "obj_it_1",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Software Developer",
            text = "Seeking a Software Developer role where I can design clean, maintainable applications, collaborate with cross-functional engineers, and build reliable digital products that delight users."
        ),
        PresetSentenceItem(
            id = "obj_it_2",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Mobile / Web Tech",
            text = "Passionate technology graduate aiming to join a modern engineering team to build scalable mobile and web solutions, write well-tested code, and continuously expand my system design expertise."
        ),
        PresetSentenceItem(
            id = "obj_exp_1",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.EXPERIENCED,
            tag = "Career Growth",
            text = "Results-oriented professional aiming to transition into a high-impact senior role where I can lead strategic initiatives, optimize operational workflows, and drive measurable business value."
        ),
        PresetSentenceItem(
            id = "obj_exp_2",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.EXPERIENCED,
            tag = "Team Leadership",
            text = "Experienced specialist seeking a leadership opportunity to mentor high-performing teams, align cross-departmental goals, and deliver consistent quality on mission-critical deliverables."
        ),
        PresetSentenceItem(
            id = "obj_gen_1",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.GENERAL,
            tag = "All-Purpose",
            text = "Dependable and organized professional seeking a rewarding role in a progressive company where I can apply my core strengths, maintain high standards of service, and support long-term success."
        ),
        PresetSentenceItem(
            id = "obj_gen_2",
            section = PresetSentenceSection.CAREER_OBJECTIVE,
            category = ResumeCategory.GENERAL,
            tag = "Customer & Ops",
            text = "Dedicated candidate with strong interpersonal and time-management abilities looking to contribute to a dynamic workplace focused on operational excellence and customer satisfaction."
        ),

        // ==================== PROFESSIONAL SUMMARIES ====================
        PresetSentenceItem(
            id = "sum_stu_1",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.STUDENT,
            tag = "Academic Achiever",
            text = "High-achieving university student combining strong academic performance with practical hands-on project work. Skilled in teamwork, structured documentation, and delivering assignments accurately under tight deadlines."
        ),
        PresetSentenceItem(
            id = "sum_fresh_1",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.FRESHER,
            tag = "Job-Ready Fresher",
            text = "Self-motivated graduate equipped with practical internship experience, portfolio projects, and modern tool proficiency. Recognized for quick onboarding, clear communication, and ownership from day one."
        ),
        PresetSentenceItem(
            id = "sum_fresh_2",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.FRESHER,
            tag = "Analytical Graduate",
            text = "Analytical and detail-focused fresher with a solid foundation in research, reporting, and cross-functional collaboration. Eager to bring fresh perspective and disciplined execution to an entry-level team."
        ),
        PresetSentenceItem(
            id = "sum_it_1",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Software Engineer",
            text = "Software developer experienced in building responsive applications, REST APIs, and clean database architectures. Committed to readable code, automated testing, performance tuning, and Agile collaboration."
        ),
        PresetSentenceItem(
            id = "sum_it_2",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Full-Stack / Mobile",
            text = "Detail-oriented developer with end-to-end experience taking features from UI wireframes to production release. Adept at debugging complex issues, optimizing load times, and shipping user-friendly software."
        ),
        PresetSentenceItem(
            id = "sum_exp_1",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.EXPERIENCED,
            tag = "Results-Driven Pro",
            text = "Accomplished professional with a proven track record of exceeding performance targets, streamlining processes, and collaborating across business and technical stakeholders to deliver projects on time and within scope."
        ),
        PresetSentenceItem(
            id = "sum_exp_2",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.EXPERIENCED,
            tag = "Manager & Strategist",
            text = "Strategic team leader experienced in project planning, stakeholder communication, and process improvement. Known for turning ambiguous goals into clear roadmaps and mentoring team members to high performance."
        ),
        PresetSentenceItem(
            id = "sum_gen_1",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.GENERAL,
            tag = "Versatile Professional",
            text = "Adaptable and conscientious professional with strong organizational, communication, and problem-solving skills. Consistently recognized for reliability, attention to detail, and maintaining calm under pressure."
        ),
        PresetSentenceItem(
            id = "sum_gen_2",
            section = PresetSentenceSection.PROFESSIONAL_SUMMARY,
            category = ResumeCategory.GENERAL,
            tag = "Operations & Admin",
            text = "Resourceful specialist experienced in coordinating daily operations, preparing accurate reports, and supporting clients with empathy and speed. Focused on accuracy, efficiency, and continuous improvement."
        ),

        // ==================== WORK RESPONSIBILITIES ====================
        PresetSentenceItem(
            id = "resp_it_1",
            section = PresetSentenceSection.WORK_RESPONSIBILITIES,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Feature Development",
            text = "Designed, implemented, and maintained core application features using clean architecture and modular components."
        ),
        PresetSentenceItem(
            id = "resp_it_2",
            section = PresetSentenceSection.WORK_RESPONSIBILITIES,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "API & Database",
            text = "Integrated RESTful APIs and optimized local and cloud database queries to improve responsiveness and offline reliability."
        ),
        PresetSentenceItem(
            id = "resp_it_3",
            section = PresetSentenceSection.WORK_RESPONSIBILITIES,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Code Reviews & QA",
            text = "Participated in peer code reviews, wrote unit tests, and resolved production defects ahead of release milestones."
        ),
        PresetSentenceItem(
            id = "resp_exp_1",
            section = PresetSentenceSection.WORK_RESPONSIBILITIES,
            category = ResumeCategory.EXPERIENCED,
            tag = "Project Ownership",
            text = "Managed end-to-end project schedules, coordinated cross-functional teams, and tracked deliverables against KPIs."
        ),
        PresetSentenceItem(
            id = "resp_exp_2",
            section = PresetSentenceSection.WORK_RESPONSIBILITIES,
            category = ResumeCategory.EXPERIENCED,
            tag = "Client Management",
            text = "Served as primary point of contact for key accounts, translating client requirements into actionable execution plans."
        ),
        PresetSentenceItem(
            id = "resp_exp_3",
            section = PresetSentenceSection.WORK_RESPONSIBILITIES,
            category = ResumeCategory.EXPERIENCED,
            tag = "Mentoring",
            text = "Trained and mentored junior team members on standard operating procedures, quality benchmarks, and best practices."
        ),
        PresetSentenceItem(
            id = "resp_gen_1",
            section = PresetSentenceSection.WORK_RESPONSIBILITIES,
            category = ResumeCategory.GENERAL,
            tag = "Daily Operations",
            text = "Executed daily operational workflows accurately while maintaining organized records and meeting weekly deadlines."
        ),
        PresetSentenceItem(
            id = "resp_gen_2",
            section = PresetSentenceSection.WORK_RESPONSIBILITIES,
            category = ResumeCategory.GENERAL,
            tag = "Reporting & Support",
            text = "Prepared weekly status summaries, resolved customer inquiries promptly, and escalated complex issues with clear documentation."
        ),

        // ==================== WORK ACHIEVEMENTS ====================
        PresetSentenceItem(
            id = "ach_it_1",
            section = PresetSentenceSection.WORK_ACHIEVEMENTS,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Performance Gain",
            text = "Reduced screen load time and crash rates by optimizing rendering logic and background network handling."
        ),
        PresetSentenceItem(
            id = "ach_it_2",
            section = PresetSentenceSection.WORK_ACHIEVEMENTS,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Automation",
            text = "Automated repetitive build, test, and deployment tasks, cutting manual release preparation time significantly."
        ),
        PresetSentenceItem(
            id = "ach_exp_1",
            section = PresetSentenceSection.WORK_ACHIEVEMENTS,
            category = ResumeCategory.EXPERIENCED,
            tag = "Process Efficiency",
            text = "Streamlined team reporting and approval workflows, reducing turnaround time by over 25% without adding headcount."
        ),
        PresetSentenceItem(
            id = "ach_exp_2",
            section = PresetSentenceSection.WORK_ACHIEVEMENTS,
            category = ResumeCategory.EXPERIENCED,
            tag = "Target Exceeded",
            text = "Consistently achieved 100%+ of quarterly quality and delivery targets while maintaining high stakeholder satisfaction."
        ),
        PresetSentenceItem(
            id = "ach_gen_1",
            section = PresetSentenceSection.WORK_ACHIEVEMENTS,
            category = ResumeCategory.GENERAL,
            tag = "Recognition",
            text = "Recognized by management for dependability, zero-error documentation, and stepping in to support peak-period operations."
        ),
        PresetSentenceItem(
            id = "ach_gen_2",
            section = PresetSentenceSection.WORK_ACHIEVEMENTS,
            category = ResumeCategory.GENERAL,
            tag = "Customer Satisfaction",
            text = "Improved customer resolution speed by organizing reusable FAQ templates and standard troubleshooting checklists."
        ),

        // ==================== INTERNSHIP DESCRIPTIONS ====================
        PresetSentenceItem(
            id = "int_stu_1",
            section = PresetSentenceSection.INTERNSHIP_DESCRIPTION,
            category = ResumeCategory.STUDENT,
            tag = "Engineering Intern",
            text = "Assisted senior team members in developing, testing, and documenting core modules during agile sprint cycles."
        ),
        PresetSentenceItem(
            id = "int_stu_2",
            section = PresetSentenceSection.INTERNSHIP_DESCRIPTION,
            category = ResumeCategory.STUDENT,
            tag = "Research & Analysis",
            text = "Collected and analyzed datasets, prepared weekly presentation decks, and summarized findings for project leads."
        ),
        PresetSentenceItem(
            id = "int_fresh_1",
            section = PresetSentenceSection.INTERNSHIP_DESCRIPTION,
            category = ResumeCategory.FRESHER,
            tag = "Hands-on Delivery",
            text = "Built and deployed an internal utility that automated routine data validation and saved hours of manual effort weekly."
        ),
        PresetSentenceItem(
            id = "int_gen_1",
            section = PresetSentenceSection.INTERNSHIP_DESCRIPTION,
            category = ResumeCategory.GENERAL,
            tag = "Operations Intern",
            text = "Supported daily team coordination, maintained accurate tracking sheets, and collaborated across departments to meet deadlines."
        ),

        // ==================== PROJECT DESCRIPTIONS ====================
        PresetSentenceItem(
            id = "proj_it_1",
            section = PresetSentenceSection.PROJECT_DESCRIPTION,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "App Architecture",
            text = "Architected and built a full-featured application with offline-first local storage, cloud synchronization, and clean MVVM structure."
        ),
        PresetSentenceItem(
            id = "proj_it_2",
            section = PresetSentenceSection.PROJECT_DESCRIPTION,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "UI & Testing",
            text = "Designed an intuitive responsive interface, implemented input validation, and verified reliability with automated unit tests."
        ),
        PresetSentenceItem(
            id = "proj_stu_1",
            section = PresetSentenceSection.PROJECT_DESCRIPTION,
            category = ResumeCategory.STUDENT,
            tag = "Capstone Project",
            text = "Led a 4-member academic capstone team from requirements gathering through live demonstration, earning top evaluation marks."
        ),
        PresetSentenceItem(
            id = "proj_fresh_1",
            section = PresetSentenceSection.PROJECT_DESCRIPTION,
            category = ResumeCategory.FRESHER,
            tag = "Portfolio Showcase",
            text = "Developed a real-world portfolio project solving an everyday workflow bottleneck, complete with clean documentation and live demo."
        ),
        PresetSentenceItem(
            id = "proj_gen_1",
            section = PresetSentenceSection.PROJECT_DESCRIPTION,
            category = ResumeCategory.GENERAL,
            tag = "Business Initiative",
            text = "Planned and executed an end-to-end improvement initiative covering research, budgeting, timeline tracking, and final impact report."
        ),

        // ==================== GENERAL ACHIEVEMENTS ====================
        PresetSentenceItem(
            id = "gach_stu_1",
            section = PresetSentenceSection.ACHIEVEMENT_LINES,
            category = ResumeCategory.STUDENT,
            tag = "Academic Honor",
            text = "Placed on the Dean's Honor List for maintaining top academic standing across consecutive semesters."
        ),
        PresetSentenceItem(
            id = "gach_stu_2",
            section = PresetSentenceSection.ACHIEVEMENT_LINES,
            category = ResumeCategory.STUDENT,
            tag = "Hackathon / Event",
            text = "Secured Top 3 finish among 50+ participating teams in an inter-college technical hackathon."
        ),
        PresetSentenceItem(
            id = "gach_fresh_1",
            section = PresetSentenceSection.ACHIEVEMENT_LINES,
            category = ResumeCategory.FRESHER,
            tag = "Leadership",
            text = "Organized and led campus workshops and technical seminars attended by 150+ students."
        ),
        PresetSentenceItem(
            id = "gach_it_1",
            section = PresetSentenceSection.ACHIEVEMENT_LINES,
            category = ResumeCategory.IT_PROFESSIONAL,
            tag = "Open Source / Code",
            text = "Published open-source projects and reusable code libraries with clear documentation and CI workflows."
        ),
        PresetSentenceItem(
            id = "gach_exp_1",
            section = PresetSentenceSection.ACHIEVEMENT_LINES,
            category = ResumeCategory.EXPERIENCED,
            tag = "Star Performer",
            text = "Awarded Employee of the Quarter for consistently delivering high-priority projects ahead of schedule."
        ),
        PresetSentenceItem(
            id = "gach_gen_1",
            section = PresetSentenceSection.ACHIEVEMENT_LINES,
            category = ResumeCategory.GENERAL,
            tag = "Community Impact",
            text = "Coordinated community outreach drives and volunteer programs supporting local education initiatives."
        )
    )

    val skillPacks: List<SkillPackPreset> = listOf(
        SkillPackPreset(
            id = "pack_android",
            title = "Android & Mobile Dev",
            category = ResumeCategory.IT_PROFESSIONAL,
            technicalSkills = listOf("Kotlin", "Jetpack Compose", "Android SDK", "Room DB", "Firebase", "REST APIs", "Git"),
            coreSkills = listOf("MVVM Architecture", "Material Design 3", "Unit Testing", "Offline-First Sync"),
            softSkills = listOf("Problem Solving", "Team Collaboration", "Code Review")
        ),
        SkillPackPreset(
            id = "pack_web",
            title = "Full-Stack Web Dev",
            category = ResumeCategory.IT_PROFESSIONAL,
            technicalSkills = listOf("JavaScript", "TypeScript", "React", "Node.js", "SQL", "HTML5", "CSS3", "Git"),
            coreSkills = listOf("Responsive UI", "API Design", "Database Modeling", "Cloud Deployment"),
            softSkills = listOf("Analytical Thinking", "Agile Delivery", "Clear Documentation")
        ),
        SkillPackPreset(
            id = "pack_student",
            title = "Student / Fresher Starter",
            category = ResumeCategory.STUDENT,
            technicalSkills = listOf("MS Office", "Excel", "Google Workspace", "Python", "SQL", "Canva"),
            coreSkills = listOf("Research & Reporting", "Data Analysis", "Project Documentation", "Presentations"),
            softSkills = listOf("Quick Learner", "Communication", "Time Management", "Teamwork")
        ),
        SkillPackPreset(
            id = "pack_business",
            title = "Corporate & Management",
            category = ResumeCategory.EXPERIENCED,
            technicalSkills = listOf("Excel (Pivot/VLOOKUP)", "Power BI", "CRM Tools", "Jira", "Notion"),
            coreSkills = listOf("Project Management", "Stakeholder Alignment", "Process Optimization", "KPI Reporting"),
            softSkills = listOf("Leadership", "Negotiation", "Decision Making", "Mentoring")
        ),
        SkillPackPreset(
            id = "pack_general",
            title = "Operations & Support",
            category = ResumeCategory.GENERAL,
            technicalSkills = listOf("Microsoft Office", "Google Docs & Sheets", "Email Etiquette", "Data Entry"),
            coreSkills = listOf("Customer Service", "Scheduling & Coordination", "Quality Assurance", "Record Keeping"),
            softSkills = listOf("Adaptability", "Attention to Detail", "Active Listening", "Reliability")
        )
    )

    fun sentencesFor(
        section: PresetSentenceSection,
        categoryFilter: ResumeCategory? = null
    ): List<PresetSentenceItem> {
        val bySection = allSentences.filter { it.section == section }
        return if (categoryFilter == null) {
            bySection
        } else {
            val exact = bySection.filter { it.category == categoryFilter }
            if (exact.isNotEmpty()) exact else bySection
        }
    }
}
