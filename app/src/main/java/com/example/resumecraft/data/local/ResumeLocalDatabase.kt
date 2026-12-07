package com.example.resumecraft.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumePayload
import com.example.resumecraft.domain.model.SyncStatus
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import java.security.MessageDigest

@Entity(
    tableName = "resumes",
    indices = [
        Index(value = ["ownerUid"]),
        Index(value = ["ownerUid", "updatedAtMillis"])
    ]
)
data class ResumeEntity(
    @PrimaryKey val resumeId: String,
    val ownerUid: String,
    val title: String,
    val category: String,
    val templateId: String,
    val payloadJson: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val revision: Int,
    val lastSyncedAtMillis: Long?,
    val deletedAtMillis: Long?,
    val syncStatus: String,
    val contentHash: String,
    val lastSyncedHash: String?,
    val conflictRemoteJson: String?
)

@Dao
interface ResumeDao {
    @Query(
        "SELECT * FROM resumes WHERE ownerUid = :uid AND deletedAtMillis IS NULL " +
            "ORDER BY updatedAtMillis DESC"
    )
    fun observeActiveResumes(uid: String): Flow<List<ResumeEntity>>

    @Query("SELECT * FROM resumes WHERE ownerUid = :uid AND resumeId = :resumeId LIMIT 1")
    fun observeResumeById(uid: String, resumeId: String): Flow<ResumeEntity?>

    @Query("SELECT * FROM resumes WHERE ownerUid = :uid AND resumeId = :resumeId LIMIT 1")
    suspend fun getResumeById(uid: String, resumeId: String): ResumeEntity?

    @Query("SELECT * FROM resumes WHERE ownerUid = :uid")
    suspend fun getAllResumesForUser(uid: String): List<ResumeEntity>

    @Query(
        "SELECT * FROM resumes WHERE ownerUid = :uid AND " +
            "syncStatus IN ('PENDING_UPLOAD', 'PENDING_DELETE', 'FAILED')"
    )
    suspend fun getPendingSyncResumes(uid: String): List<ResumeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResume(entity: ResumeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertResumes(entities: List<ResumeEntity>)

    @Query("DELETE FROM resumes WHERE ownerUid = :uid AND resumeId = :resumeId")
    suspend fun hardDeleteResume(uid: String, resumeId: String)

    @Query("DELETE FROM resumes WHERE ownerUid = :uid")
    suspend fun clearAllForUser(uid: String)

    @Query("DELETE FROM resumes")
    suspend fun clearAll()
}

@Database(
    entities = [ResumeEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ResumeCraftDatabase : RoomDatabase() {
    abstract fun resumeDao(): ResumeDao

    companion object {
        @Volatile
        private var INSTANCE: ResumeCraftDatabase? = null

        fun getInstance(context: Context): ResumeCraftDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ResumeCraftDatabase::class.java,
                    "resumecraft_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object ResumeJsonCodec {
    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val payloadAdapter = moshi.adapter(ResumePayload::class.java)

    fun encodePayload(payload: ResumePayload): String = payloadAdapter.toJson(payload)

    fun decodePayload(json: String): ResumePayload =
        runCatching { payloadAdapter.fromJson(json) }.getOrNull() ?: ResumePayload()

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun toEntity(
        doc: ResumeDocument,
        lastSyncedHash: String? = null
    ): ResumeEntity {
        val payloadJson = encodePayload(doc.payload)
        val hashSource = "${doc.title}|${doc.category.name}|${doc.templateId}|$payloadJson|${doc.deletedAtMillis}"
        val contentHash = sha256Hex(hashSource)
        return ResumeEntity(
            resumeId = doc.resumeId,
            ownerUid = doc.ownerUid,
            title = doc.title,
            category = doc.category.name,
            templateId = doc.templateId,
            payloadJson = payloadJson,
            createdAtMillis = doc.createdAtMillis,
            updatedAtMillis = doc.updatedAtMillis,
            revision = doc.revision,
            lastSyncedAtMillis = doc.lastSyncedAtMillis,
            deletedAtMillis = doc.deletedAtMillis,
            syncStatus = doc.syncStatus.name,
            contentHash = contentHash,
            lastSyncedHash = lastSyncedHash,
            conflictRemoteJson = doc.conflictRemoteJson
        )
    }

    fun toDomain(entity: ResumeEntity): ResumeDocument = ResumeDocument(
        resumeId = entity.resumeId,
        ownerUid = entity.ownerUid,
        title = entity.title,
        category = ResumeCategory.fromRaw(entity.category),
        templateId = entity.templateId,
        payload = decodePayload(entity.payloadJson),
        createdAtMillis = entity.createdAtMillis,
        updatedAtMillis = entity.updatedAtMillis,
        revision = entity.revision,
        lastSyncedAtMillis = entity.lastSyncedAtMillis,
        deletedAtMillis = entity.deletedAtMillis,
        syncStatus = SyncStatus.fromRaw(entity.syncStatus),
        conflictRemoteJson = entity.conflictRemoteJson
    )
}
