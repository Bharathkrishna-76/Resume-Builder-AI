package com.example.resumecraft.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.auth.AccountDeletionResult
import com.example.resumecraft.auth.AuthOutcome
import com.example.resumecraft.auth.GoogleAuthManager
import com.example.resumecraft.data.local.AppPreferencesRepository
import com.example.resumecraft.data.local.ResumeCraftDatabase
import com.example.resumecraft.data.local.UserSettings
import com.example.resumecraft.data.remote.FirestoreResumeDataSource
import com.example.resumecraft.data.repository.ResumeRepository
import com.example.resumecraft.domain.model.PdfFontScale
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumeTemplate
import com.example.resumecraft.domain.model.StudentProfile
import com.example.resumecraft.domain.model.TemplateCatalog
import com.example.resumecraft.domain.model.ThemePreference
import com.example.resumecraft.premium.AdAccessAction
import com.example.resumecraft.premium.RewardedAccessManager
import com.example.resumecraft.premium.RewardedAccessUiState
import com.example.resumecraft.sync.ConflictResolution
import com.example.resumecraft.sync.SyncReport
import com.example.resumecraft.updater.AndroidApkIntegrityVerifier
import com.example.resumecraft.updater.ApkDownloadState
import com.example.resumecraft.updater.AppReleaseInfo
import com.example.resumecraft.updater.GitHubRepoConnectionResult
import com.example.resumecraft.updater.GitHubReleaseUpdater
import com.example.resumecraft.updater.UpdateCheckResult
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AuthUiState {
    data object Loading : AuthUiState
    data object SignedOut : AuthUiState
    data class Authenticated(val user: FirebaseUser) : AuthUiState
}

data class SyncUiState(
    val isSyncing: Boolean = false,
    val lastReport: SyncReport? = null,
    val statusText: String = "Offline-first storage active"
)

data class UpdaterUiState(
    val isChecking: Boolean = false,
    val checkResult: UpdateCheckResult? = null,
    val downloadState: ApkDownloadState? = null,
    val isVerifyingRepo: Boolean = false,
    val repoConnectionResult: GitHubRepoConnectionResult? = null
)

class ResumeCraftViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext: Context = application.applicationContext
    private val database = ResumeCraftDatabase.getInstance(appContext)
    private val remoteDataSource = FirestoreResumeDataSource(appContext)
    val repository = ResumeRepository(database.resumeDao(), remoteDataSource, appContext)
    val authManager = GoogleAuthManager()
    val preferences = AppPreferencesRepository(appContext)
    val rewardedAccessManager = RewardedAccessManager()
    val adMobManager = AdMobManager()
    val updater = GitHubReleaseUpdater()

    val rewardedAccessState: StateFlow<RewardedAccessUiState> = rewardedAccessManager.accessState

    val settings: StateFlow<UserSettings> = preferences.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserSettings()
    )

    private val _authState = MutableStateFlow<AuthUiState>(
        authManager.currentUser?.let { AuthUiState.Authenticated(it) } ?: AuthUiState.SignedOut
    )
    val authState: StateFlow<AuthUiState> = _authState.asStateFlow()

    private val _studentProfile = MutableStateFlow<StudentProfile?>(null)
    val studentProfile: StateFlow<StudentProfile?> = _studentProfile.asStateFlow()

    private val _resumes = MutableStateFlow<List<ResumeDocument>>(emptyList())
    val resumes: StateFlow<List<ResumeDocument>> = _resumes.asStateFlow()

    private val _syncState = MutableStateFlow(SyncUiState())
    val syncState: StateFlow<SyncUiState> = _syncState.asStateFlow()

    private val _updaterState = MutableStateFlow(UpdaterUiState())
    val updaterState: StateFlow<UpdaterUiState> = _updaterState.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var resumeObserverJob: Job? = null

    init {
        adMobManager.initialize(appContext, settings.value.personalizedAdsConsent)
        viewModelScope.launch {
            authManager.observeAuthState().collect { user ->
                if (user != null) {
                    _authState.value = AuthUiState.Authenticated(user)
                    onUserAuthenticated(user)
                } else {
                    _authState.value = AuthUiState.SignedOut
                    onUserSignedOut()
                }
            }
        }
    }

    private fun onUserAuthenticated(user: FirebaseUser) {
        val uid = user.uid
        resumeObserverJob?.cancel()
        resumeObserverJob = viewModelScope.launch {
            repository.observeResumes(uid).collect { list ->
                _resumes.value = list
            }
        }

        viewModelScope.launch {
            val profileResult = remoteDataSource.ensureStudentProfile(user)
            profileResult.onSuccess { profile ->
                _studentProfile.value = profile
            }.onFailure {
                _studentProfile.value = StudentProfile(
                    uid = uid,
                    displayName = user.displayName ?: "My Resume User",
                    email = user.email ?: "",
                    profilePhoto = user.photoUrl?.toString()
                )
            }
            syncNow(silent = true)
        }
    }

    private fun onUserSignedOut() {
        resumeObserverJob?.cancel()
        _resumes.value = emptyList()
        _studentProfile.value = null
        rewardedAccessManager.resetOnSignOut()
    }

    fun signInWithGoogle(activity: Activity?) {
        if (activity == null) {
            showMessage("Unable to launch Google Sign-In right now.")
            return
        }
        val credentialManager = CredentialManager.create(activity)
        viewModelScope.launch {
            when (val outcome = authManager.signInInteractive(activity, credentialManager)) {
                is AuthOutcome.Success -> {
                    _authState.value = AuthUiState.Authenticated(outcome.user)
                }
                AuthOutcome.Cancelled -> Unit
                is AuthOutcome.Error -> showMessage(outcome.message)
            }
        }
    }

    fun signOut(activityContext: Context, clearCache: Boolean = false) {
        val currentUid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid
        val credentialManager = CredentialManager.create(activityContext)
        viewModelScope.launch {
            authManager.signOut(
                credentialManager = credentialManager,
                beforeSignOut = {
                    if (clearCache && currentUid != null) {
                        repository.clearLocalUserCache(currentUid)
                    }
                }
            )
            showMessage("Signed out of My Resume.")
        }
    }

    fun deleteAccountAndAllData(activityContext: Context) {
        val credentialManager = CredentialManager.create(activityContext)
        viewModelScope.launch {
            when (
                val result = authManager.deleteAccount(credentialManager) { uid ->
                    val cloudDelete = remoteDataSource.deleteAllUserData(uid)
                    repository.clearLocalUserCache(uid)
                    cloudDelete
                }
            ) {
                AccountDeletionResult.Deleted -> {
                    showMessage("Your account and all resumes have been permanently deleted.")
                }
                AccountDeletionResult.RequiresRecentLogin -> {
                    showMessage("Please sign out and sign in again before deleting your account.")
                }
                is AccountDeletionResult.Error -> {
                    showMessage(result.message)
                }
            }
        }
    }

    fun updateDisplayName(newName: String) {
        val uid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid ?: return
        val clean = newName.trim().take(120)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val res = remoteDataSource.updateStudentProfile(uid, clean)
            res.onSuccess {
                _studentProfile.value = _studentProfile.value?.copy(displayName = clean)
                showMessage("Profile name updated.")
            }.onFailure {
                showMessage("Saved locally; cloud update failed (${it.localizedMessage ?: "offline"}).")
            }
        }
    }

    fun createResume(
        title: String,
        category: ResumeCategory,
        templateId: String = category.defaultTemplateId,
        onCreated: (ResumeDocument) -> Unit = {}
    ) {
        val auth = _authState.value as? AuthUiState.Authenticated ?: return
        viewModelScope.launch {
            val created = repository.createResume(
                uid = auth.user.uid,
                title = title,
                category = category,
                templateId = templateId,
                prefillName = _studentProfile.value?.displayName ?: auth.user.displayName.orEmpty(),
                prefillEmail = _studentProfile.value?.email ?: auth.user.email.orEmpty()
            )
            onCreated(created)
        }
    }

    fun saveResume(doc: ResumeDocument) {
        viewModelScope.launch {
            repository.saveResumeLocally(doc)
        }
    }

    fun duplicateResume(resumeId: String) {
        val uid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid ?: return
        viewModelScope.launch {
            val copy = repository.duplicateResume(uid, resumeId)
            if (copy != null) {
                showMessage("Duplicated as \"${copy.title}\"")
            }
        }
    }

    fun renameResume(resumeId: String, newTitle: String) {
        val uid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid ?: return
        viewModelScope.launch {
            repository.renameResume(uid, resumeId, newTitle)
            showMessage("Resume renamed.")
        }
    }

    fun applyTemplate(resumeId: String, templateId: String) {
        val uid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid ?: return
        val template = TemplateCatalog.byId(templateId)
        viewModelScope.launch {
            repository.applyTemplate(uid, resumeId, templateId)
            showMessage("Applied ${template.name} layout.")
        }
    }

    fun deleteResume(resumeId: String) {
        val uid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid ?: return
        viewModelScope.launch {
            repository.softDeleteResume(uid, resumeId)
            showMessage("Resume deleted (queued for cloud sync).")
        }
    }

    fun syncNow(silent: Boolean = false) {
        val uid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid ?: return
        viewModelScope.launch {
            _syncState.value = _syncState.value.copy(isSyncing = true, statusText = "Syncing with cloud...")
            val report = repository.syncNow(uid)
            val summary = when {
                report.errorMessage != null -> "Offline or sync error: ${report.errorMessage}"
                report.conflictCount > 0 -> "${report.conflictCount} sync conflict(s) need attention"
                else -> "Synced (${report.uploadedCount} up, ${report.downloadedCount} down)"
            }
            _syncState.value = SyncUiState(
                isSyncing = false,
                lastReport = report,
                statusText = summary
            )
            if (!silent) showMessage(summary)
        }
    }

    fun resolveConflict(resumeId: String, resolution: ConflictResolution) {
        val uid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid ?: return
        viewModelScope.launch {
            val res = repository.resolveConflict(uid, resumeId, resolution)
            if (res.isSuccess) {
                showMessage("Sync conflict resolved.")
            } else {
                showMessage(res.exceptionOrNull()?.localizedMessage ?: "Could not resolve conflict.")
            }
        }
    }

    fun clearLocalCache() {
        val uid = (_authState.value as? AuthUiState.Authenticated)?.user?.uid ?: return
        viewModelScope.launch {
            repository.clearLocalUserCache(uid)
            showMessage("Local cache cleared. Tap Sync Now to restore cloud resumes.")
        }
    }

    fun setThemePreference(pref: ThemePreference) {
        viewModelScope.launch { preferences.setThemePreference(pref) }
    }

    fun setPersonalizedAdsConsent(granted: Boolean) {
        viewModelScope.launch {
            preferences.setPersonalizedAdsConsent(granted)
            adMobManager.preloadInterstitialAd(appContext, granted)
            adMobManager.preloadRewardedAd(appContext, granted)
        }
    }

    fun setPdfAccentOverride(hex: String) {
        viewModelScope.launch { preferences.setPdfAccentOverride(hex) }
    }

    fun setPdfFontScale(scale: PdfFontScale) {
        viewModelScope.launch { preferences.setPdfFontScale(scale) }
    }

    fun setPdfShowDividers(show: Boolean) {
        viewModelScope.launch { preferences.setPdfShowDividers(show) }
    }

    fun setPdfUseSkillChips(useChips: Boolean) {
        viewModelScope.launch { preferences.setPdfUseSkillChips(useChips) }
    }

    fun recordResumeViewAd(resumeTitle: String) {
        rewardedAccessManager.recordAdAccess(AdAccessAction.RESUME_VIEW, resumeTitle)
    }

    fun recordResumeDownloadAd(actionLabel: String) {
        rewardedAccessManager.recordAdAccess(AdAccessAction.RESUME_DOWNLOAD, actionLabel)
    }

    fun recordProTemplateUnlock(template: ResumeTemplate) {
        rewardedAccessManager.recordAdAccess(AdAccessAction.PRO_TEMPLATE, template.name)
        showMessage("${template.name} unlocked for immediate use!")
    }

    fun connectGitHubRepository(rawInput: String) {
        val parsed = GitHubReleaseUpdater.parseRepoInput(rawInput)
        if (parsed == null) {
            _updaterState.value = _updaterState.value.copy(
                repoConnectionResult = GitHubRepoConnectionResult.Failed(
                    "Invalid GitHub URL or slug. Use format: owner/repo or https://github.com/owner/repo"
                )
            )
            return
        }
        viewModelScope.launch {
            _updaterState.value = _updaterState.value.copy(isVerifyingRepo = true, repoConnectionResult = null)
            val result = updater.verifyRepositoryConnection(parsed.first, parsed.second)
            if (result is GitHubRepoConnectionResult.Connected) {
                preferences.setGitHubRepoOverride(result.owner, result.repo)
                showMessage("Connected to GitHub: ${result.owner}/${result.repo}")
            }
            _updaterState.value = _updaterState.value.copy(
                isVerifyingRepo = false,
                repoConnectionResult = result
            )
        }
    }

    fun resetGitHubRepositoryToDefault() {
        viewModelScope.launch {
            preferences.clearGitHubRepoOverride()
            _updaterState.value = _updaterState.value.copy(repoConnectionResult = null)
            showMessage("Reset GitHub repository to build default (${BuildConfig.GITHUB_OWNER}/${BuildConfig.GITHUB_REPO}).")
        }
    }

    fun checkForAppUpdate() {
        viewModelScope.launch {
            val currentSettings = settings.value
            _updaterState.value = _updaterState.value.copy(isChecking = true, checkResult = null)
            val result = updater.checkForUpdate(
                targetOwner = currentSettings.effectiveGithubOwner,
                targetRepo = currentSettings.effectiveGithubRepo
            )
            _updaterState.value = _updaterState.value.copy(isChecking = false, checkResult = result)
        }
    }

    fun downloadAndVerifyUpdate(release: AppReleaseInfo) {
        viewModelScope.launch {
            val verifier = AndroidApkIntegrityVerifier()
            val installedCerts = runCatching {
                verifier.getInstalledSigningCertDigests(appContext)
            }.getOrDefault(emptySet())

            updater.downloadAndVerifyApk(appContext, release, installedCerts).collect { state ->
                _updaterState.value = _updaterState.value.copy(downloadState = state)
            }
        }
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun clearMessage() {
        _snackbarMessage.value = null
    }
}
