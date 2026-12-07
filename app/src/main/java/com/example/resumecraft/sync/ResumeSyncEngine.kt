package com.example.resumecraft.sync

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.resumecraft.data.local.ResumeCraftDatabase
import com.example.resumecraft.data.local.ResumeDao
import com.example.resumecraft.data.local.ResumeJsonCodec
import com.example.resumecraft.data.remote.FirestoreResumeDataSource
import com.example.resumecraft.data.remote.RemoteResumeDataSource
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.SyncStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

data class SyncReport(
    val uploadedCount: Int = 0,
    val downloadedCount: Int = 0,
    val deletedCount: Int = 0,
    val conflictCount: Int = 0,
    val skippedDuplicates: Int = 0,
    val failedCount: Int = 0,
    val errorMessage: String? = null
)

enum class ConflictResolution {
    KEEP_LOCAL,
    USE_CLOUD
}

class ResumeSyncEngine(
    private val resumeDao: ResumeDao,
    private val remoteDataSource: RemoteResumeDataSource
) {
    /**
     * Bidirectional local-first synchronization for a single authenticated UID:
     * 1. Push pending local edits & soft-deletes (skipping duplicate uploads when contentHash == lastSyncedHash).
     * 2. Detect conflicting edits when remote revision > local revision while local has unsynced edits.
     * 3. Restore cloud resumes created on other devices.
     */
    suspend fun syncForUser(uid: String): SyncReport {
        if (uid.isBlank()) return SyncReport(errorMessage = "Missing user ID for sync.")
        var uploaded = 0
        var downloaded = 0
        var deleted = 0
        var conflicts = 0
        var skippedDuplicates = 0
        var failed = 0

        val remoteResult = remoteDataSource.fetchAllResumes(uid)
        val remoteList = remoteResult.getOrElse { error ->
            Log.w(TAG, "Cloud fetch failed; offline or network error: ${error.message}")
            return SyncReport(failedCount = 1, errorMessage = error.localizedMessage ?: "Sync unavailable offline.")
        }
        val remoteById = remoteList.associateBy { it.resumeId }
        val localList = resumeDao.getAllResumesForUser(uid)
        val localById = localList.associateBy { it.resumeId }

        // Phase 1: Push local pending changes
        for (localEntity in localList) {
            val status = SyncStatus.fromRaw(localEntity.syncStatus)
            val remote = remoteById[localEntity.resumeId]

            if (status == SyncStatus.SYNCED) continue
            if (status == SyncStatus.CONFLICT) {
                conflicts++
                continue
            }

            // Duplicate upload prevention: skip if content hash already matches last synced hash
            if (status == SyncStatus.PENDING_UPLOAD &&
                localEntity.lastSyncedHash != null &&
                localEntity.contentHash == localEntity.lastSyncedHash &&
                remote != null
            ) {
                resumeDao.upsertResume(
                    localEntity.copy(
                        syncStatus = SyncStatus.SYNCED.name,
                        lastSyncedAtMillis = System.currentTimeMillis()
                    )
                )
                skippedDuplicates++
                continue
            }

            // Conflict detection: remote has advanced beyond our local revision while we have unsynced edits
            if (remote != null &&
                status == SyncStatus.PENDING_UPLOAD &&
                remote.revision > localEntity.revision
            ) {
                val remoteJson = ResumeJsonCodec.encodePayload(remote.payload)
                resumeDao.upsertResume(
                    localEntity.copy(
                        syncStatus = SyncStatus.CONFLICT.name,
                        conflictRemoteJson = remoteJson
                    )
                )
                conflicts++
                continue
            }

            val localDomain = ResumeJsonCodec.toDomain(localEntity)

            if (status == SyncStatus.PENDING_DELETE || localDomain.deletedAtMillis != null) {
                val res = if (remote != null) {
                    remoteDataSource.upsertResume(
                        resume = localDomain.copy(
                            revision = maxOf(localDomain.revision, remote.revision + 1),
                            deletedAtMillis = localDomain.deletedAtMillis ?: System.currentTimeMillis()
                        ),
                        existsRemotely = true
                    )
                } else {
                    Result.success(Unit)
                }

                if (res.isSuccess) {
                    resumeDao.hardDeleteResume(uid, localEntity.resumeId)
                    deleted++
                } else {
                    resumeDao.upsertResume(localEntity.copy(syncStatus = SyncStatus.FAILED.name))
                    failed++
                }
            } else {
                val nextRevision = if (remote != null) {
                    maxOf(localDomain.revision, remote.revision + 1)
                } else {
                    localDomain.revision.coerceAtLeast(1)
                }
                val toPush = localDomain.copy(revision = nextRevision)
                val pushResult = remoteDataSource.upsertResume(
                    resume = toPush,
                    existsRemotely = remote != null
                )
                if (pushResult.isSuccess) {
                    val now = System.currentTimeMillis()
                    val syncedEntity = ResumeJsonCodec.toEntity(
                        doc = toPush.copy(
                            lastSyncedAtMillis = now,
                            syncStatus = SyncStatus.SYNCED,
                            conflictRemoteJson = null
                        ),
                        lastSyncedHash = localEntity.contentHash
                    )
                    resumeDao.upsertResume(syncedEntity)
                    uploaded++
                } else {
                    resumeDao.upsertResume(localEntity.copy(syncStatus = SyncStatus.FAILED.name))
                    failed++
                }
            }
        }

        // Phase 2: Pull remote resumes missing locally or newer on cloud
        for (remote in remoteList) {
            val localEntity = localById[remote.resumeId]
            if (remote.deletedAtMillis != null) {
                if (localEntity != null) {
                    resumeDao.hardDeleteResume(uid, remote.resumeId)
                    deleted++
                }
                continue
            }

            if (localEntity == null) {
                val entity = ResumeJsonCodec.toEntity(remote.copy(syncStatus = SyncStatus.SYNCED))
                resumeDao.upsertResume(entity.copy(lastSyncedHash = entity.contentHash))
                downloaded++
            } else {
                val localStatus = SyncStatus.fromRaw(localEntity.syncStatus)
                if (localStatus == SyncStatus.SYNCED && remote.revision > localEntity.revision) {
                    val updatedEntity = ResumeJsonCodec.toEntity(remote.copy(syncStatus = SyncStatus.SYNCED))
                    resumeDao.upsertResume(updatedEntity.copy(lastSyncedHash = updatedEntity.contentHash))
                    downloaded++
                }
            }
        }

        return SyncReport(
            uploadedCount = uploaded,
            downloadedCount = downloaded,
            deletedCount = deleted,
            conflictCount = conflicts,
            skippedDuplicates = skippedDuplicates,
            failedCount = failed
        )
    }

    suspend fun resolveConflict(
        uid: String,
        resumeId: String,
        resolution: ConflictResolution
    ): Result<Unit> {
        return try {
            val localEntity = resumeDao.getResumeById(uid, resumeId)
                ?: return Result.failure(IllegalArgumentException("Resume not found locally."))
            val remote = remoteDataSource.fetchResume(uid, resumeId).getOrNull()

            when (resolution) {
                ConflictResolution.KEEP_LOCAL -> {
                    val bumpedRevision = maxOf(localEntity.revision, (remote?.revision ?: 0) + 1)
                    val localDoc = ResumeJsonCodec.toDomain(localEntity).copy(
                        revision = bumpedRevision,
                        syncStatus = SyncStatus.PENDING_UPLOAD,
                        conflictRemoteJson = null,
                        updatedAtMillis = System.currentTimeMillis()
                    )
                    val pushResult = remoteDataSource.upsertResume(localDoc, existsRemotely = remote != null)
                    if (pushResult.isSuccess) {
                        val synced = ResumeJsonCodec.toEntity(
                            localDoc.copy(
                                syncStatus = SyncStatus.SYNCED,
                                lastSyncedAtMillis = System.currentTimeMillis()
                            )
                        )
                        resumeDao.upsertResume(synced.copy(lastSyncedHash = synced.contentHash))
                    } else {
                        resumeDao.upsertResume(ResumeJsonCodec.toEntity(localDoc))
                    }
                    Result.success(Unit)
                }

                ConflictResolution.USE_CLOUD -> {
                    if (remote != null) {
                        val entity = ResumeJsonCodec.toEntity(
                            remote.copy(syncStatus = SyncStatus.SYNCED, conflictRemoteJson = null)
                        )
                        resumeDao.upsertResume(entity.copy(lastSyncedHash = entity.contentHash))
                    } else {
                        val payload = localEntity.conflictRemoteJson?.let {
                            ResumeJsonCodec.decodePayload(it)
                        }
                        if (payload != null) {
                            val updated = ResumeJsonCodec.toDomain(localEntity).copy(
                                payload = payload,
                                syncStatus = SyncStatus.SYNCED,
                                conflictRemoteJson = null
                            )
                            val entity = ResumeJsonCodec.toEntity(updated)
                            resumeDao.upsertResume(entity.copy(lastSyncedHash = entity.contentHash))
                        }
                    }
                    Result.success(Unit)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "ResumeSyncEngine"
    }
}

class ResumeSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val requestedUid = inputData.getString(KEY_UID)
        val signedInUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
        val targetUid = requestedUid?.takeIf { it.isNotBlank() && it == signedInUid }
            ?: return Result.success()

        return try {
            val dao = ResumeCraftDatabase.getInstance(applicationContext).resumeDao()
            val remote = FirestoreResumeDataSource(applicationContext)
            val engine = ResumeSyncEngine(dao, remote)
            val report = engine.syncForUser(targetUid)
            if (report.failedCount > 0) Result.retry() else Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Background sync failed; scheduling retry: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "ResumeSyncWorker"
        const val KEY_UID = "sync_uid"
        private const val UNIQUE_WORK_PREFIX = "resumecraft_sync_"

        fun enqueue(context: Context, uid: String) {
            if (uid.isBlank()) return
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<ResumeSyncWorker>()
                .setConstraints(constraints)
                .setInputData(workDataOf(KEY_UID to uid))
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .build()
            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    "$UNIQUE_WORK_PREFIX$uid",
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }.onFailure {
                Log.w(TAG, "WorkManager unavailable in current context: ${it.message}")
            }
        }
    }
}
