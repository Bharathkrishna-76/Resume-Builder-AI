package com.example.resumecraft.data.remote

import android.content.Context
import com.example.R
import com.example.resumecraft.domain.model.AwardEntry
import com.example.resumecraft.domain.model.CertificationEntry
import com.example.resumecraft.domain.model.EducationEntry
import com.example.resumecraft.domain.model.InternshipEntry
import com.example.resumecraft.domain.model.LanguageEntry
import com.example.resumecraft.domain.model.PersonalInformation
import com.example.resumecraft.domain.model.ProjectEntry
import com.example.resumecraft.domain.model.ReferenceEntry
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumePayload
import com.example.resumecraft.domain.model.ResumeSectionType
import com.example.resumecraft.domain.model.StudentProfile
import com.example.resumecraft.domain.model.SubscriptionStatus
import com.example.resumecraft.domain.model.SyncStatus
import com.example.resumecraft.domain.model.VolunteerEntry
import com.example.resumecraft.domain.model.WorkExperienceEntry
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

interface RemoteResumeDataSource {
    suspend fun ensureStudentProfile(user: FirebaseUser): Result<StudentProfile>
    suspend fun fetchStudentProfile(uid: String): Result<StudentProfile?>
    suspend fun updateStudentProfile(
        uid: String,
        displayName: String,
        aiConsentGranted: Boolean? = null
    ): Result<Unit>
    suspend fun fetchAllResumes(uid: String): Result<List<ResumeDocument>>
    suspend fun fetchResume(uid: String, resumeId: String): Result<ResumeDocument?>
    suspend fun upsertResume(resume: ResumeDocument, existsRemotely: Boolean): Result<Unit>
    suspend fun hardDeleteResume(uid: String, resumeId: String): Result<Unit>
    suspend fun deleteAllUserData(uid: String): Result<Unit>
}

class FirestoreResumeDataSource(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) : RemoteResumeDataSource {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireAuthorizedUid(expectedUid: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUid) { "Signed-in user mismatch; refusing cross-user Firestore access." }
        return uid
    }

    override suspend fun ensureStudentProfile(user: FirebaseUser): Result<StudentProfile> {
        val uid = user.uid
        val path = "students/$uid"
        return try {
            requireAuthorizedUid(uid)
            val docRef = db.collection("students").document(uid)
            val snapshot = docRef.get().await()
            val safeName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Student").take(120)
            val safeEmail = (user.email ?: "").take(254)
            val safePhoto = user.photoUrl?.toString()?.take(1000)

            if (!snapshot.exists()) {
                val createMap = linkedMapOf<String, Any?>(
                    "uid" to uid,
                    "displayName" to safeName,
                    "email" to safeEmail,
                    "profilePhoto" to safePhoto,
                    "accountStatus" to "ACTIVE",
                    "subscriptionStatus" to "FREE",
                    "aiConsentGranted" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "lastLoginAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.set(createMap).await()
                val created = docRef.get().await()
                Result.success(snapshotToStudentProfile(created, uid))
            } else {
                val updateMap = linkedMapOf<String, Any?>(
                    "email" to safeEmail,
                    "profilePhoto" to safePhoto,
                    "lastLoginAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                docRef.update(updateMap).await()
                val refreshed = docRef.get().await()
                Result.success(snapshotToStudentProfile(refreshed, uid))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    override suspend fun fetchStudentProfile(uid: String): Result<StudentProfile?> {
        val path = "students/$uid"
        return try {
            requireAuthorizedUid(uid)
            val snapshot = db.collection("students").document(uid).get().await()
            if (!snapshot.exists()) {
                Result.success(null)
            } else {
                Result.success(snapshotToStudentProfile(snapshot, uid))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    override suspend fun updateStudentProfile(
        uid: String,
        displayName: String,
        aiConsentGranted: Boolean?
    ): Result<Unit> {
        val path = "students/$uid"
        return try {
            requireAuthorizedUid(uid)
            val trimmed = displayName.trim().take(120)
            require(trimmed.isNotEmpty()) { "Display name cannot be empty." }
            val updateMap = linkedMapOf<String, Any?>(
                "displayName" to trimmed,
                "aiConsentGranted" to aiConsentGranted,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>
            db.collection("students").document(uid).update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun fetchAllResumes(uid: String): Result<List<ResumeDocument>> {
        val path = "students/$uid/resumes"
        return try {
            requireAuthorizedUid(uid)
            val querySnap = db.collection("students")
                .document(uid)
                .collection("resumes")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .get()
                .await()
            val resumes = querySnap.documents.mapNotNull { doc ->
                snapshotToResume(doc, uid)
            }
            Result.success(resumes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    override suspend fun fetchResume(uid: String, resumeId: String): Result<ResumeDocument?> {
        val path = "students/$uid/resumes/$resumeId"
        return try {
            requireAuthorizedUid(uid)
            val snap = db.collection("students")
                .document(uid)
                .collection("resumes")
                .document(resumeId)
                .get()
                .await()
            if (!snap.exists()) Result.success(null) else Result.success(snapshotToResume(snap, uid))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    override suspend fun upsertResume(
        resume: ResumeDocument,
        existsRemotely: Boolean
    ): Result<Unit> {
        val uid = resume.ownerUid
        val path = "students/$uid/resumes/${resume.resumeId}"
        return try {
            requireAuthorizedUid(uid)
            val docRef = db.collection("students")
                .document(uid)
                .collection("resumes")
                .document(resume.resumeId)

            if (existsRemotely) {
                val updatePayload = buildResumeUpdateMap(resume)
                docRef.update(updatePayload).await()
            } else {
                val createPayload = buildResumeCreateMap(resume)
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (existsRemotely) OperationType.UPDATE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    override suspend fun hardDeleteResume(uid: String, resumeId: String): Result<Unit> {
        val path = "students/$uid/resumes/$resumeId"
        return try {
            requireAuthorizedUid(uid)
            db.collection("students")
                .document(uid)
                .collection("resumes")
                .document(resumeId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteAllUserData(uid: String): Result<Unit> {
        val path = "students/$uid"
        return try {
            requireAuthorizedUid(uid)
            val resumesSnap = db.collection("students")
                .document(uid)
                .collection("resumes")
                .get()
                .await()

            // Delete subcollection documents in batches of 400
            resumesSnap.documents.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }

            // Delete student profile document
            db.collection("students").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun buildResumeCommonFields(resume: ResumeDocument): MutableMap<String, Any?> {
        val p = resume.payload.personalInformation
        val personalMap = mapOf(
            "fullName" to p.fullName.take(120),
            "professionalTitle" to p.professionalTitle.take(140),
            "email" to p.email.take(254),
            "phone" to p.phone.take(40),
            "location" to p.location.take(140),
            "linkedIn" to p.linkedIn.take(300),
            "github" to p.github.take(300),
            "portfolio" to p.portfolio.take(300),
            "website" to p.website.take(300),
            "summary" to p.summary.take(2500),
            "objective" to p.objective.take(1500)
        )
        return linkedMapOf(
            "title" to resume.title.trim().ifBlank { "Untitled Resume" }.take(140),
            "category" to resume.category.name,
            "templateId" to resume.templateId,
            "sectionOrder" to resume.payload.sectionOrder.take(20),
            "personalInformation" to personalMap,
            "education" to resume.payload.education.take(25).map {
                mapOf(
                    "id" to it.id,
                    "institution" to it.institution,
                    "qualification" to it.qualification,
                    "specialization" to it.specialization,
                    "startYear" to it.startYear,
                    "endYear" to it.endYear,
                    "grade" to it.grade,
                    "description" to it.description
                )
            },
            "experience" to resume.payload.experience.take(40).map {
                mapOf(
                    "id" to it.id,
                    "company" to it.company,
                    "jobTitle" to it.jobTitle,
                    "employmentType" to it.employmentType,
                    "startDate" to it.startDate,
                    "endDate" to it.endDate,
                    "responsibilities" to it.responsibilities,
                    "achievements" to it.achievements
                )
            },
            "internships" to resume.payload.internships.take(25).map {
                mapOf(
                    "id" to it.id,
                    "organization" to it.organization,
                    "role" to it.role,
                    "duration" to it.duration,
                    "description" to it.description
                )
            },
            "skills" to resume.payload.skills.take(100),
            "technicalSkills" to resume.payload.technicalSkills.take(100),
            "softSkills" to resume.payload.softSkills.take(60),
            "projects" to resume.payload.projects.take(30).map {
                mapOf(
                    "id" to it.id,
                    "name" to it.name,
                    "technologies" to it.technologies,
                    "link" to it.link,
                    "duration" to it.duration,
                    "description" to it.description
                )
            },
            "certifications" to resume.payload.certifications.take(30).map {
                mapOf(
                    "id" to it.id,
                    "name" to it.name,
                    "issuer" to it.issuer,
                    "date" to it.date,
                    "credentialUrl" to it.credentialUrl
                )
            },
            "languages" to resume.payload.languages.take(20).map {
                mapOf(
                    "id" to it.id,
                    "language" to it.language,
                    "proficiency" to it.proficiency
                )
            },
            "achievements" to resume.payload.achievements.take(40),
            "awards" to resume.payload.awards.take(25).map {
                mapOf(
                    "id" to it.id,
                    "title" to it.title,
                    "issuer" to it.issuer,
                    "year" to it.year,
                    "description" to it.description
                )
            },
            "volunteerExperience" to resume.payload.volunteerExperience.take(25).map {
                mapOf(
                    "id" to it.id,
                    "organization" to it.organization,
                    "role" to it.role,
                    "duration" to it.duration,
                    "description" to it.description
                )
            },
            "references" to resume.payload.references.take(15).map {
                mapOf(
                    "id" to it.id,
                    "name" to it.name,
                    "roleAndCompany" to it.roleAndCompany,
                    "contact" to it.contact
                )
            },
            "revision" to resume.revision.coerceIn(1, 1_000_000),
            "updatedAt" to FieldValue.serverTimestamp(),
            "lastSyncedAt" to FieldValue.serverTimestamp(),
            "deletedAt" to if (resume.deletedAtMillis != null) FieldValue.serverTimestamp() else null
        )
    }

    private fun buildResumeCreateMap(resume: ResumeDocument): Map<String, Any> {
        val map = buildResumeCommonFields(resume)
        map["resumeId"] = resume.resumeId
        map["ownerUid"] = resume.ownerUid
        map["createdAt"] = FieldValue.serverTimestamp()
        @Suppress("UNCHECKED_CAST")
        return map.filterValues { it != null } as Map<String, Any>
    }

    private fun buildResumeUpdateMap(resume: ResumeDocument): Map<String, Any> {
        val map = buildResumeCommonFields(resume)
        @Suppress("UNCHECKED_CAST")
        return map.filterValues { it != null } as Map<String, Any>
    }

    private fun snapshotToStudentProfile(doc: DocumentSnapshot, fallbackUid: String): StudentProfile {
        val createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val lastLoginAt = doc.getTimestamp("lastLoginAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        return StudentProfile(
            uid = doc.getString("uid") ?: fallbackUid,
            displayName = doc.getString("displayName") ?: "Student",
            email = doc.getString("email") ?: "",
            profilePhoto = doc.getString("profilePhoto"),
            createdAtMillis = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            lastLoginAtMillis = lastLoginAt?.toDate()?.time ?: System.currentTimeMillis(),
            accountStatus = doc.getString("accountStatus") ?: "ACTIVE",
            subscriptionStatus = SubscriptionStatus.fromRaw(doc.getString("subscriptionStatus")),
            aiConsentGranted = doc.getBoolean("aiConsentGranted") ?: false
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun snapshotToResume(doc: DocumentSnapshot, uid: String): ResumeDocument? {
        val data = doc.data ?: return null
        val personalMap = data["personalInformation"] as? Map<String, Any?> ?: emptyMap()
        val personal = PersonalInformation(
            fullName = personalMap["fullName"] as? String ?: "",
            professionalTitle = personalMap["professionalTitle"] as? String ?: "",
            email = personalMap["email"] as? String ?: "",
            phone = personalMap["phone"] as? String ?: "",
            location = personalMap["location"] as? String ?: "",
            linkedIn = personalMap["linkedIn"] as? String ?: "",
            github = personalMap["github"] as? String ?: "",
            portfolio = personalMap["portfolio"] as? String ?: "",
            website = personalMap["website"] as? String ?: "",
            summary = personalMap["summary"] as? String ?: "",
            objective = personalMap["objective"] as? String ?: ""
        )

        fun readStringList(key: String): List<String> =
            (data[key] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()

        fun readMapList(key: String): List<Map<String, Any?>> =
            (data[key] as? List<*>)?.mapNotNull { it as? Map<String, Any?> } ?: emptyList()

        val payload = ResumePayload(
            sectionOrder = readStringList("sectionOrder").ifEmpty { ResumeSectionType.defaultOrder },
            personalInformation = personal,
            education = readMapList("education").map {
                EducationEntry(
                    id = it["id"] as? String ?: "",
                    institution = it["institution"] as? String ?: "",
                    qualification = it["qualification"] as? String ?: "",
                    specialization = it["specialization"] as? String ?: "",
                    startYear = it["startYear"] as? String ?: "",
                    endYear = it["endYear"] as? String ?: "",
                    grade = it["grade"] as? String ?: "",
                    description = it["description"] as? String ?: ""
                )
            },
            experience = readMapList("experience").map {
                WorkExperienceEntry(
                    id = it["id"] as? String ?: "",
                    company = it["company"] as? String ?: "",
                    jobTitle = it["jobTitle"] as? String ?: "",
                    employmentType = it["employmentType"] as? String ?: "Full-time",
                    startDate = it["startDate"] as? String ?: "",
                    endDate = it["endDate"] as? String ?: "",
                    responsibilities = it["responsibilities"] as? String ?: "",
                    achievements = it["achievements"] as? String ?: ""
                )
            },
            internships = readMapList("internships").map {
                InternshipEntry(
                    id = it["id"] as? String ?: "",
                    organization = it["organization"] as? String ?: "",
                    role = it["role"] as? String ?: "",
                    duration = it["duration"] as? String ?: "",
                    description = it["description"] as? String ?: ""
                )
            },
            skills = readStringList("skills"),
            technicalSkills = readStringList("technicalSkills"),
            softSkills = readStringList("softSkills"),
            projects = readMapList("projects").map {
                ProjectEntry(
                    id = it["id"] as? String ?: "",
                    name = it["name"] as? String ?: "",
                    technologies = it["technologies"] as? String ?: "",
                    link = it["link"] as? String ?: "",
                    duration = it["duration"] as? String ?: "",
                    description = it["description"] as? String ?: ""
                )
            },
            certifications = readMapList("certifications").map {
                CertificationEntry(
                    id = it["id"] as? String ?: "",
                    name = it["name"] as? String ?: "",
                    issuer = it["issuer"] as? String ?: "",
                    date = it["date"] as? String ?: "",
                    credentialUrl = it["credentialUrl"] as? String ?: ""
                )
            },
            languages = readMapList("languages").map {
                LanguageEntry(
                    id = it["id"] as? String ?: "",
                    language = it["language"] as? String ?: "",
                    proficiency = it["proficiency"] as? String ?: "Professional"
                )
            },
            achievements = readStringList("achievements"),
            awards = readMapList("awards").map {
                AwardEntry(
                    id = it["id"] as? String ?: "",
                    title = it["title"] as? String ?: "",
                    issuer = it["issuer"] as? String ?: "",
                    year = it["year"] as? String ?: "",
                    description = it["description"] as? String ?: ""
                )
            },
            volunteerExperience = readMapList("volunteerExperience").map {
                VolunteerEntry(
                    id = it["id"] as? String ?: "",
                    organization = it["organization"] as? String ?: "",
                    role = it["role"] as? String ?: "",
                    duration = it["duration"] as? String ?: "",
                    description = it["description"] as? String ?: ""
                )
            },
            references = readMapList("references").map {
                ReferenceEntry(
                    id = it["id"] as? String ?: "",
                    name = it["name"] as? String ?: "",
                    roleAndCompany = it["roleAndCompany"] as? String ?: "",
                    contact = it["contact"] as? String ?: ""
                )
            }
        )

        val createdTs = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val updatedTs = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val syncedTs = doc.getTimestamp("lastSyncedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val deletedTs = doc.getTimestamp("deletedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val revision = (data["revision"] as? Number)?.toInt() ?: 1

        return ResumeDocument(
            resumeId = doc.getString("resumeId") ?: doc.id,
            ownerUid = doc.getString("ownerUid") ?: uid,
            title = doc.getString("title") ?: "Untitled Resume",
            category = ResumeCategory.fromRaw(doc.getString("category")),
            templateId = doc.getString("templateId") ?: "classic_ats",
            payload = payload,
            createdAtMillis = createdTs?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAtMillis = updatedTs?.toDate()?.time ?: System.currentTimeMillis(),
            revision = revision,
            lastSyncedAtMillis = syncedTs?.toDate()?.time ?: System.currentTimeMillis(),
            deletedAtMillis = deletedTs?.toDate()?.time,
            syncStatus = SyncStatus.SYNCED
        )
    }
}
