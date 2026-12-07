package com.example.resumecraft.data.repository

import android.content.Context
import com.example.resumecraft.data.local.ResumeDao
import com.example.resumecraft.data.local.ResumeJsonCodec
import com.example.resumecraft.data.remote.RemoteResumeDataSource
import com.example.resumecraft.domain.model.PersonalInformation
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumePayload
import com.example.resumecraft.domain.model.SyncStatus
import com.example.resumecraft.sync.ConflictResolution
import com.example.resumecraft.sync.ResumeSyncEngine
import com.example.resumecraft.sync.ResumeSyncWorker
import com.example.resumecraft.sync.SyncReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class ResumeRepository(
    private val resumeDao: ResumeDao,
    private val remoteDataSource: RemoteResumeDataSource,
    private val appContext: Context? = null
) {
    private val syncEngine = ResumeSyncEngine(resumeDao, remoteDataSource)

    fun observeResumes(uid: String): Flow<List<ResumeDocument>> =
        resumeDao.observeActiveResumes(uid).map { list ->
            list.map { ResumeJsonCodec.toDomain(it) }
        }

    fun observeResume(uid: String, resumeId: String): Flow<ResumeDocument?> =
        resumeDao.observeResumeById(uid, resumeId).map { entity ->
            entity?.takeIf { it.deletedAtMillis == null }?.let { ResumeJsonCodec.toDomain(it) }
        }

    suspend fun getResume(uid: String, resumeId: String): ResumeDocument? =
        resumeDao.getResumeById(uid, resumeId)
            ?.takeIf { it.deletedAtMillis == null }
            ?.let { ResumeJsonCodec.toDomain(it) }

    suspend fun createResume(
        uid: String,
        title: String,
        category: ResumeCategory,
        templateId: String = category.defaultTemplateId,
        prefillName: String = "",
        prefillEmail: String = ""
    ): ResumeDocument {
        val now = System.currentTimeMillis()
        val cleanTitle = title.trim().ifBlank { "${category.displayName} Resume" }.take(140)
        val doc = ResumeDocument(
            resumeId = "res_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            ownerUid = uid,
            title = cleanTitle,
            category = category,
            templateId = templateId,
            payload = ResumePayload(
                personalInformation = PersonalInformation(
                    fullName = prefillName.take(120),
                    email = prefillEmail.take(254)
                )
            ),
            createdAtMillis = now,
            updatedAtMillis = now,
            revision = 1,
            syncStatus = SyncStatus.PENDING_UPLOAD
        )
        resumeDao.upsertResume(ResumeJsonCodec.toEntity(doc))
        scheduleSync(uid)
        return doc
    }

    /**
     * Local-first autosave: writes immediately to Room without waiting for the internet,
     * skips redundant revision bumps when content hash is unchanged, and queues WorkManager sync.
     */
    suspend fun saveResumeLocally(doc: ResumeDocument): ResumeDocument {
        val existing = resumeDao.getResumeById(doc.ownerUid, doc.resumeId)
        val now = System.currentTimeMillis()
        val candidateEntity = ResumeJsonCodec.toEntity(
            doc = doc.copy(updatedAtMillis = now),
            lastSyncedHash = existing?.lastSyncedHash
        )
        if (existing != null && existing.contentHash == candidateEntity.contentHash) {
            return ResumeJsonCodec.toDomain(existing)
        }
        val nextRevision = (existing?.revision ?: 0) + 1
        val updatedDoc = doc.copy(
            title = doc.title.trim().ifBlank { "Untitled Resume" }.take(140),
            updatedAtMillis = now,
            revision = nextRevision,
            syncStatus = SyncStatus.PENDING_UPLOAD
        )
        val entity = ResumeJsonCodec.toEntity(
            doc = updatedDoc,
            lastSyncedHash = existing?.lastSyncedHash
        )
        resumeDao.upsertResume(entity)
        scheduleSync(doc.ownerUid)
        return updatedDoc
    }

    suspend fun duplicateResume(uid: String, sourceResumeId: String): ResumeDocument? {
        val source = getResume(uid, sourceResumeId) ?: return null
        val now = System.currentTimeMillis()
        val copyTitle = "${source.title} (Copy)".take(140)
        val duplicated = source.copy(
            resumeId = "res_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            title = copyTitle,
            createdAtMillis = now,
            updatedAtMillis = now,
            revision = 1,
            lastSyncedAtMillis = null,
            deletedAtMillis = null,
            syncStatus = SyncStatus.PENDING_UPLOAD,
            conflictRemoteJson = null
        )
        resumeDao.upsertResume(ResumeJsonCodec.toEntity(duplicated))
        scheduleSync(uid)
        return duplicated
    }

    suspend fun renameResume(uid: String, resumeId: String, newTitle: String): ResumeDocument? {
        val existing = getResume(uid, resumeId) ?: return null
        val safeTitle = newTitle.trim().ifBlank { return existing }.take(140)
        return saveResumeLocally(existing.copy(title = safeTitle))
    }

    suspend fun applyTemplate(uid: String, resumeId: String, templateId: String): ResumeDocument? {
        val existing = getResume(uid, resumeId) ?: return null
        return saveResumeLocally(existing.copy(templateId = templateId))
    }

    suspend fun softDeleteResume(uid: String, resumeId: String) {
        val existing = resumeDao.getResumeById(uid, resumeId) ?: return
        val now = System.currentTimeMillis()
        resumeDao.upsertResume(
            existing.copy(
                deletedAtMillis = now,
                updatedAtMillis = now,
                revision = existing.revision + 1,
                syncStatus = SyncStatus.PENDING_DELETE.name
            )
        )
        scheduleSync(uid)
    }

    suspend fun syncNow(uid: String): SyncReport = syncEngine.syncForUser(uid)

    suspend fun resolveConflict(
        uid: String,
        resumeId: String,
        resolution: ConflictResolution
    ): Result<Unit> = syncEngine.resolveConflict(uid, resumeId, resolution)

    suspend fun clearLocalUserCache(uid: String) {
        resumeDao.clearAllForUser(uid)
    }

    private fun scheduleSync(uid: String) {
        appContext?.let { ResumeSyncWorker.enqueue(it, uid) }
    }
}
