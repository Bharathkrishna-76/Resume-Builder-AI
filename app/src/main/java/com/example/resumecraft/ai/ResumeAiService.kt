package com.example.resumecraft.ai

import android.util.Log
import com.example.resumecraft.domain.model.ResumeDocument
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

enum class AiFeatureType(
    val title: String,
    val description: String,
    val isPremiumFeature: Boolean = false,
    val requiresJobDescription: Boolean = false,
    val canApplyToSummary: Boolean = false,
    val canApplyToObjective: Boolean = false
) {
    PROFESSIONAL_SUMMARY(
        "Professional Summary",
        "Craft a crisp 3-sentence ATS summary strictly from your stated background.",
        canApplyToSummary = true
    ),
    IMPROVE_OBJECTIVE(
        "Improve Objective",
        "Refine your career objective for clarity and target-role focus.",
        canApplyToObjective = true
    ),
    REWRITE_EXPERIENCE(
        "Rewrite Experience",
        "Turn work duties into impact-focused action statements without fabricating metrics."
    ),
    IMPROVE_PROJECT(
        "Improve Project Description",
        "Highlight technical architecture and deliverables from your real project notes."
    ),
    SUGGEST_SKILLS(
        "Suggest Relevant Skills",
        "Identify skills implied by your projects/experience for you to verify before adding."
    ),
    CORRECT_GRAMMAR(
        "Correct Grammar",
        "Fix grammar, spelling, and punctuation while preserving your exact meaning."
    ),
    IMPROVE_SENTENCES(
        "Improve Sentence Structure",
        "Tighten wordy sentences into concise, recruiter-ready phrasing."
    ),
    GENERATE_BULLETS(
        "Generate Bullet Points",
        "Convert rough notes into structured action-verb resume bullets."
    ),
    COVER_LETTER(
        "Cover Letter Generator",
        "Draft a tailored cover letter grounded strictly in your resume and job post.",
        isPremiumFeature = false,
        requiresJobDescription = true
    ),
    ANALYZE_JOB_DESCRIPTION(
        "Analyze Job Description",
        "Extract core requirements, skills, and ATS keywords from a job posting.",
        requiresJobDescription = true
    ),
    COMPARE_RESUME_JD(
        "Compare Resume vs JD",
        "Evaluate alignment between your resume and target job description.",
        isPremiumFeature = true,
        requiresJobDescription = true
    ),
    MISSING_KEYWORDS(
        "Missing Keywords",
        "List relevant job-posting terms absent from your resume (only add skills you genuinely hold).",
        requiresJobDescription = true
    ),
    IMPROVE_RESUME(
        "Resume Improvement Review",
        "Get concrete structural and clarity feedback on your current resume."
    ),
    FRESHER_CONTENT(
        "Fresher Content Helper",
        "Frame coursework, internships, and academic projects strongly for entry-level roles."
    ),
    LINKEDIN_SUMMARY(
        "LinkedIn Summary",
        "Create an engaging first-person LinkedIn About section from your verified resume facts.",
        isPremiumFeature = true
    )
}

sealed interface AiStreamEvent {
    data object Loading : AiStreamEvent
    data class Streaming(val partialText: String) : AiStreamEvent
    data class Completed(val finalText: String, val usedFallbackModel: Boolean = false) : AiStreamEvent
    data class Error(val message: String, val isQuotaError: Boolean = false) : AiStreamEvent
}

interface ResumeAiClient {
    fun executeFeature(
        feature: AiFeatureType,
        resume: ResumeDocument?,
        userInput: String,
        jobDescription: String
    ): Flow<AiStreamEvent>
}

/**
 * Strips personally identifiable contact details (email, phone, street location, personal links,
 * and reference contact info) before sending resume context to Gemini.
 */
object ResumePrivacySanitizer {
    fun buildMinimalContext(resume: ResumeDocument?): String {
        if (resume == null) return "No resume attached."
        val p = resume.payload
        return buildString {
            appendLine("Category: ${resume.category.displayName}")
            if (p.personalInformation.professionalTitle.isNotBlank()) {
                appendLine("Target Title: ${p.personalInformation.professionalTitle}")
            }
            if (p.personalInformation.summary.isNotBlank()) {
                appendLine("Current Summary: ${p.personalInformation.summary}")
            }
            if (p.personalInformation.objective.isNotBlank()) {
                appendLine("Current Objective: ${p.personalInformation.objective}")
            }
            if (p.education.isNotEmpty()) {
                appendLine("Education:")
                p.education.forEach {
                    appendLine("- ${it.qualification} (${it.specialization}) at ${it.institution}, ${it.startYear}-${it.endYear}, Grade: ${it.grade}. ${it.description}")
                }
            }
            if (p.experience.isNotEmpty()) {
                appendLine("Work Experience:")
                p.experience.forEach {
                    appendLine("- ${it.jobTitle} at ${it.company} (${it.employmentType}, ${it.startDate}-${it.endDate}): ${it.responsibilities} | Achievements: ${it.achievements}")
                }
            }
            if (p.internships.isNotEmpty()) {
                appendLine("Internships:")
                p.internships.forEach {
                    appendLine("- ${it.role} at ${it.organization} (${it.duration}): ${it.description}")
                }
            }
            val combinedSkills = (p.skills + p.technicalSkills + p.softSkills).distinct()
            if (combinedSkills.isNotEmpty()) {
                appendLine("Stated Skills: ${combinedSkills.joinToString(", ")}")
            }
            if (p.projects.isNotEmpty()) {
                appendLine("Projects:")
                p.projects.forEach {
                    appendLine("- ${it.name} [${it.technologies}]: ${it.description}")
                }
            }
            if (p.certifications.isNotEmpty()) {
                appendLine("Certifications: ${p.certifications.joinToString("; ") { "${it.name} (${it.issuer})" }}")
            }
            if (p.achievements.isNotEmpty()) {
                appendLine("Achievements: ${p.achievements.joinToString("; ")}")
            }
        }.trim()
    }
}

class FirebaseResumeAiClient : ResumeAiClient {

    private val systemPrompt = content {
        text(
            """
            You are ResumeCraft AI, a careful, truthful career writing assistant.
            STRICT TRUTHFULNESS RULES (NEVER VIOLATE):
            1. NEVER invent degrees, universities, grades, employment history, companies, job titles, dates, certifications, skills, awards, or numerical metrics.
            2. ONLY improve, organize, summarize, or analyze facts explicitly provided in the user's input or resume context.
            3. If a detail is missing (such as a metric), use a bracketed placeholder like [X%] or ask the user to fill it in—never fabricate numbers.
            4. Never promise guaranteed ATS selection or job placement.
            5. Keep output clean, ATS-friendly, concise, and ready for the user to review and edit before applying.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                temperature = 0.4f
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    override fun executeFeature(
        feature: AiFeatureType,
        resume: ResumeDocument?,
        userInput: String,
        jobDescription: String
    ): Flow<AiStreamEvent> = flow {
        emit(AiStreamEvent.Loading)
        val prompt = buildPrompt(feature, resume, userInput, jobDescription)

        var usedFallback = false
        try {
            val resultText = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    val sb = StringBuilder()
                    primaryModel.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            sb.append(delta)
                            emit(AiStreamEvent.Streaming(sb.toString()))
                        }
                    }
                    sb.toString()
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
                usedFallback = true
                runFallbackStream(prompt) { emit(AiStreamEvent.Streaming(it)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) throw e
                Log.w(TAG, "Primary model hit transient error; failing over", e)
                usedFallback = true
                runFallbackStream(prompt) { emit(AiStreamEvent.Streaming(it)) }
            }

            if (resultText.isBlank()) {
                emit(AiStreamEvent.Error("AI returned an empty response. Please refine your input and try again."))
            } else {
                emit(AiStreamEvent.Completed(resultText.trim(), usedFallback))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI request timed out after fallback attempt", e)
            emit(AiStreamEvent.Error("AI generation timed out. Check your connection and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "AI quota exceeded", e)
            emit(
                AiStreamEvent.Error(
                    "AI service quota is temporarily reached. Core resume editing and PDF export remain fully available.",
                    isQuotaError = true
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            val msg = e.localizedMessage ?: "AI Assistant is temporarily unavailable."
            val isQuota = msg.contains("quota", ignoreCase = true) || msg.contains("429")
            emit(AiStreamEvent.Error(msg, isQuotaError = isQuota))
        }
    }

    private suspend fun runFallbackStream(
        prompt: String,
        onPartial: suspend (String) -> Unit
    ): String = withTimeout(FALLBACK_TIMEOUT_MS) {
        val sb = StringBuilder()
        fallbackModel.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                sb.append(delta)
                onPartial(sb.toString())
            }
        }
        sb.toString()
    }

    internal fun buildPrompt(
        feature: AiFeatureType,
        resume: ResumeDocument?,
        userInput: String,
        jobDescription: String
    ): String {
        val sanitizedContext = ResumePrivacySanitizer.buildMinimalContext(resume)
        val taskInstruction = when (feature) {
            AiFeatureType.PROFESSIONAL_SUMMARY ->
                "Write a concise 3-4 sentence professional summary using ONLY facts from the resume context and user notes."
            AiFeatureType.IMPROVE_OBJECTIVE ->
                "Improve the career objective into 2 crisp sentences focused on contribution and growth, without fabricating credentials."
            AiFeatureType.REWRITE_EXPERIENCE ->
                "Rewrite the provided work experience text into strong, clear, ATS-friendly phrasing without inventing metrics or roles."
            AiFeatureType.IMPROVE_PROJECT ->
                "Improve the provided project description into 3 concise bullet points highlighting problem, tech stack, and outcome."
            AiFeatureType.SUGGEST_SKILLS ->
                "Suggest 8-12 relevant skills grounded in the user's stated projects, education, and experience. Clearly note that the user should only add skills they truly possess."
            AiFeatureType.CORRECT_GRAMMAR ->
                "Correct all grammar, spelling, and punctuation errors in the user text. List brief corrections at the end."
            AiFeatureType.IMPROVE_SENTENCES ->
                "Rewrite the provided text with stronger verbs and clearer sentence structure while preserving exact meaning."
            AiFeatureType.GENERATE_BULLETS ->
                "Convert the provided notes into 4-6 crisp resume bullet points starting with strong action verbs."
            AiFeatureType.COVER_LETTER ->
                "Draft a professional, customizable cover letter aligning the user's real resume background with the job description. Use [Company Name] / [Hiring Manager] placeholders where omitted."
            AiFeatureType.ANALYZE_JOB_DESCRIPTION ->
                "Analyze the job description and output: 1) Core Requirements, 2) Key Technical & Soft Skills, 3) Priority ATS Keywords, 4) Tailoring Tips."
            AiFeatureType.COMPARE_RESUME_JD ->
                "Compare the sanitized resume context with the job description. Output: 1) Matched Strengths, 2) Gaps to Address Honestly, 3) Suggested Phrasing Alignment."
            AiFeatureType.MISSING_KEYWORDS ->
                "Identify important keywords from the job description that do not appear in the resume. Remind the user to include only truthful skills."
            AiFeatureType.IMPROVE_RESUME ->
                "Review the resume structure and content. Provide 5 actionable, honest improvement suggestions prioritized by impact."
            AiFeatureType.FRESHER_CONTENT ->
                "Generate fresher/student-friendly phrasing for summary and project highlights using only the user's real coursework, skills, and projects."
            AiFeatureType.LINKEDIN_SUMMARY ->
                "Write a clear, authentic first-person LinkedIn 'About' summary (2 short paragraphs) based strictly on the provided resume context."
        }

        return buildString {
            appendLine("TASK: $taskInstruction")
            appendLine()
            appendLine("SANITIZED RESUME CONTEXT (PII REMOVED):")
            appendLine(sanitizedContext)
            if (userInput.isNotBlank()) {
                appendLine()
                appendLine("USER PROVIDED TEXT / NOTES:")
                appendLine(userInput.trim())
            }
            if (jobDescription.isNotBlank()) {
                appendLine()
                appendLine("JOB DESCRIPTION:")
                appendLine(jobDescription.trim())
            }
        }
    }

    companion object {
        private const val TAG = "ResumeAiClient"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
