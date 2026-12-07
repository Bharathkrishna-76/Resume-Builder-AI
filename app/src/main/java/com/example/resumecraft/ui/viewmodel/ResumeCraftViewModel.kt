package com.example.resumecraft.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.ai.AiFeatureType
import com.example.resumecraft.ai.AiStreamEvent
import com.example.resumecraft.ai.FirebaseResumeAiClient
import com.example.resumecraft.ai.ResumeAiClient
import com.example.resumecraft.data.local.AppPreferencesRepository
import com.example.resumecraft.data.local.ResumeCraftDatabase
import com.example.resumecraft.data.local.UserSettings
import com.example.resumecraft.data.remote.FirestoreResumeDataSource
import com.example.resumecraft.data.remote.RemoteResumeDataSource
import com.example.resumecraft.data.repository.ResumeRepository
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.StudentProfile
import com.example.resumecraft.domain.model.ThemePreference
import com.example.resumecraft.pdf.GeneratedPdfResult
import com.example.resumecraft.pdf.ResumePdfGenerator
import com.example.resumecraft.premium.PremiumEntitlementState
import com.example.resumecraft.premium.PremiumManager
import com.example.resumecraft.premium.ServerBackedEntitlementVerifier
import com.example.resumecraft.sync.ConflictResolution
import com.example.resumecraft.sync.SyncReport
import com.example.resumecraft.updater.AndroidApkIntegrityVerifier
import com.example.resumecraft.updater.ApkDownloadState
import com.example.resumecraft.updater.AppReleaseInfo
import com.example.resumecraft.updater.GitHubRepoConnectionResult
import com.example.resumecraft.updater.GitHubReleaseUpdater
import com.example.resumecraft.updater.UpdateCheckResult
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String, val usedFallback: Boolean = false) : AiUiState
    data class Error(val message: String, val isQuotaError: Boolean = false) : AiUiState
}

data class PdfPreviewUiState(
    val isGenerating: Boolean = false,
    val generated: GeneratedPdfResult? = null,
    val previewBitmaps: List<Bitmap> = emptyList(),
    val errorMessage: String? = null
)

data class SyncUiState(
    val isSyncing: Boolean = false,
    val lastReport: SyncReport? = null,
    val statusBanner: String? = null
)

class ResumeCraftViewModel(
    val currentUserId: String,
    private val firebaseUser: FirebaseUser?,
    private val resumeRepository: ResumeRepository,
    private val remoteDataSource: RemoteResumeDataSource,
    private val preferencesRepository: AppPreferencesRepository,
    private val aiClient: ResumeAiClient,
    val pdfGenerator: ResumePdfGenerator,
    val updater: GitHubReleaseUpdater,
    val adMobManager: AdMobManager,
    val premiumManager: PremiumManager
) : ViewModel() {

    val resumes: StateFlow<List<ResumeDocument>> = resumeRepository.observeResumes(currentUserId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    val userSettings: StateFlow<UserSettings> = preferencesRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserSettings()
        )

    val premiumState: StateFlow<PremiumEntitlementState> = premiumManager.entitlementState

    private val _studentProfile = MutableStateFlow(
        StudentProfile(
            uid = currentUserId,
            displayName = firebaseUser?.displayName ?: "Student",
            email = firebaseUser?.email ?: "",
            profilePhoto = firebaseUser?.photoUrl?.toString()
        )
    )
    val studentProfile: StateFlow<StudentProfile> = _studentProfile.asStateFlow()

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    private val _aiSelectedFeature = MutableStateFlow(AiFeatureType.PROFESSIONAL_SUMMARY)
    val aiSelectedFeature: StateFlow<AiFeatureType> = _aiSelectedFeature.asStateFlow()

    private val _pdfState = MutableStateFlow(PdfPreviewUiState())
    val pdfState: StateFlow<PdfPreviewUiState> = _pdfState.asStateFlow()

    private val _updateCheckState = MutableStateFlow<UpdateCheckResult?>(null)
    val updateCheckState: StateFlow<UpdateCheckResult?> = _updateCheckState.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _apkDownloadState = MutableStateFlow<ApkDownloadState?>(null)
    val apkDownloadState: StateFlow<ApkDownloadState?> = _apkDownloadState.asStateFlow()

    private val _gitHubConnectionState = MutableStateFlow<GitHubRepoConnectionResult?>(null)
    val gitHubConnectionState: StateFlow<GitHubRepoConnectionResult?> = _gitHubConnectionState.asStateFlow()

    private val _isConnectingGitHub = MutableStateFlow(false)
    val isConnectingGitHub: StateFlow<Boolean> = _isConnectingGitHub.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var activeAiJob: Job? = null

    init {
        bootstrapSession()
    }

    private fun bootstrapSession() {
        viewModelScope.launch {
            firebaseUser?.let { user ->
                remoteDataSource.ensureStudentProfile(user).onSuccess { profile ->
                    _studentProfile.value = profile
                    if (profile.aiConsentGranted) {
                        preferencesRepository.setAiConsent(true)
                    }
                }
            }
            premiumManager.refreshEntitlement(currentUserId)
            syncNow(silent = true)
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun postMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun createResume(
        title: String,
        category: ResumeCategory,
        templateId: String = category.defaultTemplateId,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            val profile = _studentProfile.value
            val created = resumeRepository.createResume(
                uid = currentUserId,
                title = title,
                category = category,
                templateId = templateId,
                prefillName = profile.displayName,
                prefillEmail = profile.email
            )
            onCreated(created.resumeId)
        }
    }

    fun saveResumeLocally(doc: ResumeDocument) {
        viewModelScope.launch {
            resumeRepository.saveResumeLocally(doc.copy(ownerUid = currentUserId))
        }
    }

    fun duplicateResume(resumeId: String) {
        viewModelScope.launch {
            val dup = resumeRepository.duplicateResume(currentUserId, resumeId)
            if (dup != null) {
                _snackbarMessage.value = "Duplicated as \"${dup.title}\""
            }
        }
    }

    fun renameResume(resumeId: String, newTitle: String) {
        viewModelScope.launch {
            resumeRepository.renameResume(currentUserId, resumeId, newTitle)
            _snackbarMessage.value = "Resume renamed."
        }
    }

    fun applyTemplateToResume(resumeId: String, templateId: String) {
        viewModelScope.launch {
            resumeRepository.applyTemplate(currentUserId, resumeId, templateId)
            _snackbarMessage.value = "Template updated without losing your data."
        }
    }

    fun deleteResume(resumeId: String) {
        viewModelScope.launch {
            resumeRepository.softDeleteResume(currentUserId, resumeId)
            _snackbarMessage.value = "Resume deleted and queued for cloud sync."
        }
    }

    fun syncNow(silent: Boolean = false) {
        viewModelScope.launch {
            _syncState.update { it.copy(isSyncing = true, statusBanner = null) }
            val report = resumeRepository.syncNow(currentUserId)
            val msg = when {
                report.errorMessage != null -> "Offline mode: changes safely saved locally."
                report.conflictCount > 0 -> "${report.conflictCount} resume conflict(s) need review."
                report.uploadedCount > 0 || report.downloadedCount > 0 ->
                    "Synced (${report.uploadedCount} uploaded, ${report.downloadedCount} restored)."
                else -> "All resumes backed up."
            }
            _syncState.value = SyncUiState(
                isSyncing = false,
                lastReport = report,
                statusBanner = msg
            )
            if (!silent) {
                _snackbarMessage.value = msg
            }
        }
    }

    fun resolveConflict(resumeId: String, resolution: ConflictResolution) {
        viewModelScope.launch {
            val res = resumeRepository.resolveConflict(currentUserId, resumeId, resolution)
            _snackbarMessage.value = if (res.isSuccess) {
                if (resolution == ConflictResolution.KEEP_LOCAL) "Kept local version and synced."
                else "Restored cloud version."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Conflict resolution failed."
            }
        }
    }

    fun selectAiFeature(feature: AiFeatureType) {
        _aiSelectedFeature.value = feature
    }

    fun grantAiConsent(granted: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAiConsent(granted)
            remoteDataSource.updateStudentProfile(
                uid = currentUserId,
                displayName = _studentProfile.value.displayName,
                aiConsentGranted = granted
            )
            _studentProfile.update { it.copy(aiConsentGranted = granted) }
        }
    }

    fun runAiAssistant(
        feature: AiFeatureType,
        resume: ResumeDocument?,
        userInput: String,
        jobDescription: String
    ) {
        activeAiJob?.cancel()
        activeAiJob = viewModelScope.launch {
            val settings = preferencesRepository.getSnapshot()
            if (!settings.aiConsentGranted) {
                _aiState.value = AiUiState.Error("Please accept the AI privacy notice before sending resume context.")
                return@launch
            }
            val quotaAllowed = preferencesRepository.tryConsumeAiQuota(premiumManager.hasActivePremium)
            if (!quotaAllowed) {
                _aiState.value = AiUiState.Error(
                    "Daily AI usage limit reached. Watch an optional rewarded ad for bonus credits, or continue editing and exporting PDFs offline.",
                    isQuotaError = true
                )
                return@launch
            }

            try {
                aiClient.executeFeature(feature, resume, userInput, jobDescription).collect { event ->
                    when (event) {
                        AiStreamEvent.Loading -> _aiState.value = AiUiState.Loading
                        is AiStreamEvent.Streaming -> _aiState.value = AiUiState.Streaming(event.partialText)
                        is AiStreamEvent.Completed -> _aiState.value = AiUiState.Success(event.finalText, event.usedFallbackModel)
                        is AiStreamEvent.Error -> _aiState.value = AiUiState.Error(event.message, event.isQuotaError)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "AI Assistant failed.")
            }
        }
    }

    fun resetAiState() {
        activeAiJob?.cancel()
        _aiState.value = AiUiState.Idle
    }

    fun grantBonusAiCredits() {
        viewModelScope.launch {
            preferencesRepository.grantRewardedBonusCredits(3)
            _snackbarMessage.value = "+3 bonus AI credits added!"
        }
    }

    fun generatePdfPreview(context: Context, resume: ResumeDocument) {
        viewModelScope.launch {
            _pdfState.value = PdfPreviewUiState(isGenerating = true)
            val result = pdfGenerator.generatePdf(context, resume)
            result.onSuccess { generated ->
                val bitmaps = runCatching { pdfGenerator.renderPreviewBitmaps(generated.file) }
                    .getOrDefault(emptyList())
                _pdfState.value = PdfPreviewUiState(
                    isGenerating = false,
                    generated = generated,
                    previewBitmaps = bitmaps
                )
            }.onFailure { err ->
                _pdfState.value = PdfPreviewUiState(
                    isGenerating = false,
                    errorMessage = err.localizedMessage ?: "Failed to generate PDF."
                )
            }
        }
    }

    fun updateProfileName(newName: String) {
        viewModelScope.launch {
            val clean = newName.trim().take(120)
            if (clean.isEmpty()) {
                _snackbarMessage.value = "Display name cannot be empty."
                return@launch
            }
            val res = remoteDataSource.updateStudentProfile(currentUserId, clean)
            if (res.isSuccess) {
                _studentProfile.update { it.copy(displayName = clean) }
                _snackbarMessage.value = "Profile updated."
            } else {
                _snackbarMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Could not update profile."
            }
        }
    }

    fun setThemePreference(theme: ThemePreference) {
        viewModelScope.launch {
            preferencesRepository.setTheme(theme)
        }
    }

    fun setPersonalizedAdsConsent(granted: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setPersonalizedAdsConsent(granted)
        }
    }

    fun refreshPremiumEntitlement() {
        viewModelScope.launch {
            val status = premiumManager.refreshEntitlement(currentUserId)
            _snackbarMessage.value = when (status) {
                is PremiumEntitlementState.ActivePremium -> "Premium entitlement verified."
                is PremiumEntitlementState.Expired -> "Subscription expired. Free features remain active."
                PremiumEntitlementState.Free -> "Account is on the Free tier."
                is PremiumEntitlementState.VerificationFailed -> status.reason
            }
        }
    }

    fun connectGitHubRepository(rawRepoInput: String) {
        viewModelScope.launch {
            val parsed = GitHubReleaseUpdater.parseRepoInput(rawRepoInput)
            if (parsed == null) {
                val msg = "Enter a valid GitHub URL or owner/repo (e.g. myuser/ResumeCraftAI)."
                _gitHubConnectionState.value = GitHubRepoConnectionResult.Failed(msg)
                _snackbarMessage.value = msg
                return@launch
            }
            val (owner, repo) = parsed
            _isConnectingGitHub.value = true
            val result = updater.verifyRepositoryConnection(owner, repo)
            _gitHubConnectionState.value = result
            _isConnectingGitHub.value = false

            when (result) {
                is GitHubRepoConnectionResult.Connected -> {
                    preferencesRepository.setGitHubRepository(result.owner, result.repo)
                    _snackbarMessage.value = "Connected to ${result.owner}/${result.repo}."
                    checkForAppUpdates()
                }
                is GitHubRepoConnectionResult.Failed -> {
                    _snackbarMessage.value = result.reason
                }
            }
        }
    }

    fun resetGitHubRepository() {
        viewModelScope.launch {
            preferencesRepository.resetGitHubRepository()
            _gitHubConnectionState.value = null
            _updateCheckState.value = null
            _snackbarMessage.value = "Reset to build-configured GitHub repository."
        }
    }

    fun checkForAppUpdates() {
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            val snapshot = preferencesRepository.getSnapshot()
            _updateCheckState.value = updater.checkForUpdate(
                targetOwner = snapshot.effectiveGithubOwner,
                targetRepo = snapshot.effectiveGithubRepo
            )
            _isCheckingUpdate.value = false
        }
    }

    fun downloadReleaseApk(context: Context, release: AppReleaseInfo) {
        viewModelScope.launch {
            val installedCerts = AndroidApkIntegrityVerifier().getInstalledSigningCertDigests(context)
            updater.downloadAndVerifyApk(context, release, installedCerts).collect { state ->
                _apkDownloadState.value = state
            }
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            resumeRepository.clearLocalUserCache(currentUserId)
            _snackbarMessage.value = "Local cache cleared. Syncing from cloud if online..."
            syncNow(silent = true)
        }
    }

    suspend fun deleteAllUserDataForAccountDeletion(): Result<Unit> {
        val cloudRes = remoteDataSource.deleteAllUserData(currentUserId)
        if (cloudRes.isFailure) return cloudRes
        resumeRepository.clearLocalUserCache(currentUserId)
        preferencesRepository.clearAll()
        premiumManager.resetOnSignOut()
        return Result.success(Unit)
    }

    companion object {
        fun create(
            appContext: Context,
            currentUserId: String,
            firebaseUser: FirebaseUser?
        ): ResumeCraftViewModel {
            val db = ResumeCraftDatabase.getInstance(appContext)
            val remote = FirestoreResumeDataSource(appContext)
            val repo = ResumeRepository(db.resumeDao(), remote, appContext)
            val prefs = AppPreferencesRepository(appContext)
            val aiClient = FirebaseResumeAiClient()
            val pdfGenerator = ResumePdfGenerator()
            val updater = GitHubReleaseUpdater()
            val adMobManager = AdMobManager().apply { initialize(appContext) }
            val premiumManager = PremiumManager(ServerBackedEntitlementVerifier(remote))
            return ResumeCraftViewModel(
                currentUserId = currentUserId,
                firebaseUser = firebaseUser,
                resumeRepository = repo,
                remoteDataSource = remote,
                preferencesRepository = prefs,
                aiClient = aiClient,
                pdfGenerator = pdfGenerator,
                updater = updater,
                adMobManager = adMobManager,
                premiumManager = premiumManager
            )
        }
    }
}
