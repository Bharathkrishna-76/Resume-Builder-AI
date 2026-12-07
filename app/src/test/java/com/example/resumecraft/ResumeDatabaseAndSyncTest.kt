package com.example.resumecraft

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.resumecraft.data.local.ResumeCraftDatabase
import com.example.resumecraft.data.local.ResumeJsonCodec
import com.example.resumecraft.data.remote.RemoteResumeDataSource
import com.example.resumecraft.data.repository.ResumeRepository
import com.example.resumecraft.domain.model.EducationEntry
import com.example.resumecraft.domain.model.PersonalInformation
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumePayload
import com.example.resumecraft.domain.model.StudentProfile
import com.example.resumecraft.domain.model.SubscriptionStatus
import com.example.resumecraft.domain.model.SyncStatus
import com.example.resumecraft.sync.ConflictResolution
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ResumeDatabaseAndSyncTest {

    private lateinit var db: ResumeCraftDatabase
    private lateinit var fakeRemote: InMemoryRemoteResumeDataSource
    private lateinit var repository: ResumeRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, ResumeCraftDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeRemote = InMemoryRemoteResumeDataSource()
        repository = ResumeRepository(
            resumeDao = db.resumeDao(),
            remoteDataSource = fakeRemote,
            appContext = null
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `local create edit rename duplicate template switch and soft delete work offline`() = runTest {
        fakeRemote.failNetwork = true

        val created = repository.createResume(
            uid = "user_alice",
            title = "Android Engineer CV",
            category = ResumeCategory.IT_PROFESSIONAL,
            prefillName = "Alice Kumar",
            prefillEmail = "alice@example.com"
        )
        assertEquals(SyncStatus.PENDING_UPLOAD, created.syncStatus)

        val edited = repository.saveResumeLocally(
            created.copy(
                payload = created.payload.copy(
                    skills = listOf("Kotlin", "Jetpack Compose"),
                    education = listOf(EducationEntry(institution = "State Tech", qualification = "B.Tech"))
                )
            )
        )
        assertEquals(2, edited.revision)
        assertEquals(listOf("Kotlin", "Jetpack Compose"), edited.payload.skills)

        val renamed = repository.renameResume("user_alice", created.resumeId, "Senior Android CV")
        assertNotNull(renamed)
        assertEquals("Senior Android CV", renamed!!.title)

        val templated = repository.applyTemplate("user_alice", created.resumeId, "modern_minimal")
        assertEquals("modern_minimal", templated!!.templateId)

        val duplicate = repository.duplicateResume("user_alice", created.resumeId)
        assertNotNull(duplicate)
        assertTrue(duplicate!!.resumeId != created.resumeId)
        assertEquals("Senior Android CV (Copy)", duplicate.title)

        val activeList = repository.observeResumes("user_alice").first()
        assertEquals(2, activeList.size)

        repository.softDeleteResume("user_alice", duplicate.resumeId)
        val afterDelete = repository.observeResumes("user_alice").first()
        assertEquals(1, afterDelete.size)
        assertEquals(created.resumeId, afterDelete.first().resumeId)
    }

    @Test
    fun `account isolation prevents one uid from reading or clearing another uid resumes`() = runTest {
        val aliceDoc = repository.createResume("uid_alice", "Alice Resume", ResumeCategory.STUDENT)
        val bobDoc = repository.createResume("uid_bob", "Bob Resume", ResumeCategory.FRESHER)

        assertEquals(1, repository.observeResumes("uid_alice").first().size)
        assertEquals(1, repository.observeResumes("uid_bob").first().size)
        assertNull(repository.getResume("uid_alice", bobDoc.resumeId))
        assertNull(repository.getResume("uid_bob", aliceDoc.resumeId))

        repository.clearLocalUserCache("uid_alice")
        assertEquals(0, repository.observeResumes("uid_alice").first().size)
        assertEquals(1, repository.observeResumes("uid_bob").first().size)
    }

    @Test
    fun `offline edit syncs online retries after transient failure and prevents duplicate uploads`() = runTest {
        val doc = repository.createResume("uid_sync", "Backend Resume", ResumeCategory.EXPERIENCED)

        // Simulate offline failure on first sync attempt
        fakeRemote.failNetwork = true
        val offlineReport = repository.syncNow("uid_sync")
        assertEquals(1, offlineReport.failedCount)
        assertNotNull(offlineReport.errorMessage)

        // Simulate upload-level failure so entity transitions to FAILED
        fakeRemote.failNetwork = false
        fakeRemote.failUpsert = true
        val failedUploadReport = repository.syncNow("uid_sync")
        assertEquals(1, failedUploadReport.failedCount)
        assertEquals(SyncStatus.FAILED, repository.getResume("uid_sync", doc.resumeId)?.syncStatus)

        // Retry when cloud recovers
        fakeRemote.failUpsert = false
        val recoveredReport = repository.syncNow("uid_sync")
        assertEquals(1, recoveredReport.uploadedCount)
        assertEquals(0, recoveredReport.failedCount)
        assertEquals(SyncStatus.SYNCED, repository.getResume("uid_sync", doc.resumeId)?.syncStatus)
        assertEquals(1, fakeRemote.upsertCallCount)

        // Force PENDING_UPLOAD with identical contentHash == lastSyncedHash -> duplicate skipped
        val entity = db.resumeDao().getResumeById("uid_sync", doc.resumeId)!!
        db.resumeDao().upsertResume(entity.copy(syncStatus = SyncStatus.PENDING_UPLOAD.name))
        val dupReport = repository.syncNow("uid_sync")
        assertEquals(1, dupReport.skippedDuplicates)
        assertEquals(0, dupReport.uploadedCount)
        assertEquals(1, fakeRemote.upsertCallCount)
    }

    @Test
    fun `cross device cloud restore downloads resumes missing locally`() = runTest {
        val remoteResume = ResumeDocument(
            resumeId = "res_cloud_device_2",
            ownerUid = "uid_restore",
            title = "Laptop Created Resume",
            category = ResumeCategory.GENERAL,
            templateId = "classic_ats",
            payload = ResumePayload(
                personalInformation = PersonalInformation(fullName = "Priya Nair", summary = "Product Analyst")
            ),
            revision = 3,
            syncStatus = SyncStatus.SYNCED
        )
        fakeRemote.seedResume(remoteResume)

        val report = repository.syncNow("uid_restore")
        assertEquals(1, report.downloadedCount)

        val restored = repository.getResume("uid_restore", "res_cloud_device_2")
        assertNotNull(restored)
        assertEquals("Laptop Created Resume", restored!!.title)
        assertEquals("Priya Nair", restored.payload.personalInformation.fullName)
        assertEquals(SyncStatus.SYNCED, restored.syncStatus)
    }

    @Test
    fun `conflict detection triggers when remote revision exceeds local unsynced revision and supports both resolutions`() = runTest {
        val localCreated = repository.createResume("uid_conflict", "Conflict CV", ResumeCategory.STUDENT)
        // Initial sync so rev=1 exists remotely
        repository.syncNow("uid_conflict")

        // Another device edits remote to revision 5
        val remoteV5 = localCreated.copy(
            revision = 5,
            payload = localCreated.payload.copy(
                personalInformation = PersonalInformation(fullName = "Cloud Version Name", summary = "Edited on tablet")
            )
        )
        fakeRemote.seedResume(remoteV5)

        // Local user edits offline (bumps local revision to 2 < remote 5)
        repository.saveResumeLocally(
            localCreated.copy(
                payload = localCreated.payload.copy(
                    personalInformation = PersonalInformation(fullName = "Phone Local Name", summary = "Edited on phone")
                )
            )
        )

        val conflictReport = repository.syncNow("uid_conflict")
        assertEquals(1, conflictReport.conflictCount)
        val conflicted = repository.getResume("uid_conflict", localCreated.resumeId)!!
        assertEquals(SyncStatus.CONFLICT, conflicted.syncStatus)
        assertNotNull(conflicted.conflictRemoteJson)

        // Resolution 1: USE_CLOUD adopts remote payload
        val useCloudRes = repository.resolveConflict("uid_conflict", localCreated.resumeId, ConflictResolution.USE_CLOUD)
        assertTrue(useCloudRes.isSuccess)
        val afterCloud = repository.getResume("uid_conflict", localCreated.resumeId)!!
        assertEquals(SyncStatus.SYNCED, afterCloud.syncStatus)
        assertEquals("Cloud Version Name", afterCloud.payload.personalInformation.fullName)

        // Trigger a second conflict and resolve with KEEP_LOCAL
        fakeRemote.seedResume(remoteV5.copy(revision = 9))
        val localEntity = db.resumeDao().getResumeById("uid_conflict", localCreated.resumeId)!!
        db.resumeDao().upsertResume(
            localEntity.copy(
                revision = 6,
                payloadJson = ResumeJsonCodec.encodePayload(
                    ResumePayload(personalInformation = PersonalInformation(fullName = "Kept Local Name"))
                ),
                syncStatus = SyncStatus.CONFLICT.name
            )
        )
        val keepLocalRes = repository.resolveConflict("uid_conflict", localCreated.resumeId, ConflictResolution.KEEP_LOCAL)
        assertTrue(keepLocalRes.isSuccess)
        val afterKeepLocal = repository.getResume("uid_conflict", localCreated.resumeId)!!
        assertEquals(SyncStatus.SYNCED, afterKeepLocal.syncStatus)
        assertEquals("Kept Local Name", afterKeepLocal.payload.personalInformation.fullName)
        assertEquals(10, afterKeepLocal.revision)
    }

    @Test
    fun `soft delete syncs deletion tombstone to cloud and removes local record`() = runTest {
        val doc = repository.createResume("uid_del", "Temp Resume", ResumeCategory.FRESHER)
        repository.syncNow("uid_del")

        repository.softDeleteResume("uid_del", doc.resumeId)
        val syncReport = repository.syncNow("uid_del")
        assertEquals(1, syncReport.deletedCount)
        assertNull(db.resumeDao().getResumeById("uid_del", doc.resumeId))
        val remoteAfter = fakeRemote.fetchResume("uid_del", doc.resumeId).getOrNull()
        assertNotNull(remoteAfter?.deletedAtMillis)
    }
}

internal class InMemoryRemoteResumeDataSource : RemoteResumeDataSource {
    private val profiles = mutableMapOf<String, StudentProfile>()
    private val resumes = mutableMapOf<String, MutableMap<String, ResumeDocument>>()

    var failNetwork: Boolean = false
    var failUpsert: Boolean = false
    var upsertCallCount: Int = 0

    fun seedProfile(profile: StudentProfile) {
        profiles[profile.uid] = profile
    }

    fun seedResume(doc: ResumeDocument) {
        resumes.getOrPut(doc.ownerUid) { mutableMapOf() }[doc.resumeId] = doc
    }

    override suspend fun ensureStudentProfile(user: FirebaseUser): Result<StudentProfile> {
        if (failNetwork) return Result.failure(IOException("Network offline"))
        val existing = profiles[user.uid]
        if (existing != null) return Result.success(existing)
        val created = StudentProfile(
            uid = user.uid,
            displayName = user.displayName ?: "Student",
            email = user.email ?: "",
            subscriptionStatus = SubscriptionStatus.FREE
        )
        profiles[user.uid] = created
        return Result.success(created)
    }

    override suspend fun fetchStudentProfile(uid: String): Result<StudentProfile?> {
        if (failNetwork) return Result.failure(IOException("Network offline"))
        return Result.success(profiles[uid])
    }

    override suspend fun updateStudentProfile(
        uid: String,
        displayName: String,
        aiConsentGranted: Boolean?
    ): Result<Unit> {
        if (failNetwork) return Result.failure(IOException("Network offline"))
        val existing = profiles[uid] ?: return Result.failure(NoSuchElementException("Profile missing"))
        profiles[uid] = existing.copy(
            displayName = displayName,
            aiConsentGranted = aiConsentGranted ?: existing.aiConsentGranted
        )
        return Result.success(Unit)
    }

    override suspend fun fetchAllResumes(uid: String): Result<List<ResumeDocument>> {
        if (failNetwork) return Result.failure(IOException("Network offline"))
        return Result.success(resumes[uid]?.values?.toList().orEmpty())
    }

    override suspend fun fetchResume(uid: String, resumeId: String): Result<ResumeDocument?> {
        if (failNetwork) return Result.failure(IOException("Network offline"))
        return Result.success(resumes[uid]?.get(resumeId))
    }

    override suspend fun upsertResume(resume: ResumeDocument, existsRemotely: Boolean): Result<Unit> {
        if (failNetwork || failUpsert) return Result.failure(IOException("Simulated cloud write failure"))
        upsertCallCount++
        resumes.getOrPut(resume.ownerUid) { mutableMapOf() }[resume.resumeId] = resume
        return Result.success(Unit)
    }

    override suspend fun hardDeleteResume(uid: String, resumeId: String): Result<Unit> {
        if (failNetwork) return Result.failure(IOException("Network offline"))
        resumes[uid]?.remove(resumeId)
        return Result.success(Unit)
    }

    override suspend fun deleteAllUserData(uid: String): Result<Unit> {
        if (failNetwork) return Result.failure(IOException("Network offline"))
        resumes.remove(uid)
        profiles.remove(uid)
        return Result.success(Unit)
    }
}
