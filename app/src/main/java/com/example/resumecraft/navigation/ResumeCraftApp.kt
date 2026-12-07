package com.example.resumecraft.navigation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.resumecraft.ai.AiFeatureType
import com.example.resumecraft.auth.AccountDeletionResult
import com.example.resumecraft.auth.GoogleAuthManager
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ThemePreference
import com.example.resumecraft.ui.screens.AiAssistantScreen
import com.example.resumecraft.ui.screens.AuthScreen
import com.example.resumecraft.ui.screens.DashboardScreen
import com.example.resumecraft.ui.screens.MyResumesScreen
import com.example.resumecraft.ui.screens.ProfileSettingsScreen
import com.example.resumecraft.ui.screens.ResumeBuilderScreen
import com.example.resumecraft.ui.screens.ResumePreviewPdfScreen
import com.example.resumecraft.ui.screens.TemplatesScreen
import com.example.resumecraft.ui.viewmodel.ResumeCraftViewModel
import com.example.ui.theme.ResumeCraftTheme
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val MY_RESUMES = "my_resumes"
    const val AI_ASSISTANT = "ai_assistant"
    const val TEMPLATES = "templates"
    const val PROFILE = "profile"
    const val BUILDER = "builder/{resumeId}"
    const val PREVIEW = "preview/{resumeId}"

    fun builder(resumeId: String) = "builder/$resumeId"
    fun preview(resumeId: String) = "preview/$resumeId"
}

private enum class BottomTab(val route: String, val label: String, val icon: ImageVector) {
    HOME(Routes.HOME, "Home", Icons.Filled.Home),
    RESUMES(Routes.MY_RESUMES, "Resumes", Icons.Filled.Description),
    AI(Routes.AI_ASSISTANT, "AI", Icons.Filled.AutoAwesome),
    TEMPLATES(Routes.TEMPLATES, "Templates", Icons.Filled.Palette),
    PROFILE(Routes.PROFILE, "Profile", Icons.Filled.Person)
}

@Composable
fun ResumeCraftRootApp() {
    val authManager = remember { GoogleAuthManager() }
    val currentUser by authManager.observeAuthState()
        .collectAsStateWithLifecycle(initialValue = authManager.currentUser)

    val signedInUser = currentUser
    if (signedInUser == null) {
        ResumeCraftTheme {
            AuthScreen(
                authManager = authManager,
                onAuthSuccess = { /* AuthStateListener automatically transitions to AuthenticatedShell */ }
            )
        }
    } else {
        // Key composition AND ViewModel by uid to guarantee strict multi-account isolation
        key(signedInUser.uid) {
            AuthenticatedShell(
                user = signedInUser,
                authManager = authManager
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    user: FirebaseUser,
    authManager: GoogleAuthManager
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ResumeCraftViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                ResumeCraftViewModel.create(
                    appContext = app.applicationContext,
                    currentUserId = user.uid,
                    firebaseUser = user
                )
            }
        }
    )

    val resumes by viewModel.resumes.collectAsStateWithLifecycle()
    val profile by viewModel.studentProfile.collectAsStateWithLifecycle()
    val settings by viewModel.userSettings.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val aiFeature by viewModel.aiSelectedFeature.collectAsStateWithLifecycle()
    val pdfState by viewModel.pdfState.collectAsStateWithLifecycle()
    val premiumState by viewModel.premiumState.collectAsStateWithLifecycle()
    val updateCheckState by viewModel.updateCheckState.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val apkDownloadState by viewModel.apkDownloadState.collectAsStateWithLifecycle()
    val gitHubConnectionState by viewModel.gitHubConnectionState.collectAsStateWithLifecycle()
    val isConnectingGitHub by viewModel.isConnectingGitHub.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val darkTheme = when (settings.themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val isTopLevelRoute = BottomTab.entries.any { it.route == currentRoute }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    ResumeCraftTheme(darkTheme = darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 700.dp

            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (isTopLevelRoute && !useNavRail) {
                        NavigationBar(modifier = Modifier.testTag("bottom_navigation_bar")) {
                            BottomTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentRoute == tab.route,
                                    onClick = { navigateTopTab(tab.route) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isTopLevelRoute && useNavRail) {
                        NavigationRail {
                            BottomTab.entries.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentRoute == tab.route,
                                    onClick = { navigateTopTab(tab.route) },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = Routes.HOME
                        ) {
                            composable(Routes.HOME) {
                                DashboardScreen(
                                    profile = profile,
                                    resumes = resumes,
                                    syncState = syncState,
                                    premiumState = premiumState,
                                    adMobManager = viewModel.adMobManager,
                                    personalizedAdsConsent = settings.personalizedAdsConsent,
                                    onCreateResume = { title, category ->
                                        viewModel.createResume(title, category) { newId ->
                                            navController.navigate(Routes.builder(newId))
                                        }
                                    },
                                    onOpenResume = { id -> navController.navigate(Routes.builder(id)) },
                                    onNavigateMyResumes = { navigateTopTab(Routes.MY_RESUMES) },
                                    onNavigateTemplates = { navigateTopTab(Routes.TEMPLATES) },
                                    onNavigateAiFeature = { feature ->
                                        viewModel.selectAiFeature(feature)
                                        navigateTopTab(Routes.AI_ASSISTANT)
                                    },
                                    onNavigateProfile = { navigateTopTab(Routes.PROFILE) },
                                    onSyncNow = { viewModel.syncNow(silent = false) }
                                )
                            }

                            composable(Routes.MY_RESUMES) {
                                MyResumesScreen(
                                    resumes = resumes,
                                    onCreateResume = { title, cat ->
                                        viewModel.createResume(title, cat) { id ->
                                            navController.navigate(Routes.builder(id))
                                        }
                                    },
                                    onEditResume = { id -> navController.navigate(Routes.builder(id)) },
                                    onPreviewPdf = { id -> navController.navigate(Routes.preview(id)) },
                                    onDuplicateResume = { id -> viewModel.duplicateResume(id) },
                                    onRenameResume = { id, newTitle -> viewModel.renameResume(id, newTitle) },
                                    onDeleteResume = { id -> viewModel.deleteResume(id) },
                                    onResolveConflict = { id, res -> viewModel.resolveConflict(id, res) }
                                )
                            }

                            composable(Routes.AI_ASSISTANT) {
                                AiAssistantScreen(
                                    resumes = resumes,
                                    selectedFeature = aiFeature,
                                    aiState = aiState,
                                    settings = settings,
                                    premiumState = premiumState,
                                    adMobManager = viewModel.adMobManager,
                                    onSelectFeature = { viewModel.selectAiFeature(it) },
                                    onGrantAiConsent = { viewModel.grantAiConsent(it) },
                                    onRunAi = { feat, res, input, jd ->
                                        viewModel.runAiAssistant(feat, res, input, jd)
                                    },
                                    onApplySuggestionToResume = { doc, feat, text ->
                                        val updatedInfo = when (feat) {
                                            AiFeatureType.PROFESSIONAL_SUMMARY ->
                                                doc.payload.personalInformation.copy(summary = text.take(2500))
                                            AiFeatureType.IMPROVE_OBJECTIVE ->
                                                doc.payload.personalInformation.copy(objective = text.take(1500))
                                            else -> doc.payload.personalInformation
                                        }
                                        viewModel.saveResumeLocally(
                                            doc.copy(payload = doc.payload.copy(personalInformation = updatedInfo))
                                        )
                                    },
                                    onGrantBonusCredits = { viewModel.grantBonusAiCredits() },
                                    onMessage = { viewModel.postMessage(it) }
                                )
                            }

                            composable(Routes.TEMPLATES) {
                                TemplatesScreen(
                                    resumes = resumes,
                                    premiumState = premiumState,
                                    adMobManager = viewModel.adMobManager,
                                    personalizedAdsConsent = settings.personalizedAdsConsent,
                                    onApplyTemplate = { resumeId, templateId ->
                                        viewModel.applyTemplateToResume(resumeId, templateId)
                                    },
                                    onCreateWithTemplate = { templateId ->
                                        viewModel.createResume(
                                            title = "New Resume",
                                            category = ResumeCategory.STUDENT,
                                            templateId = templateId
                                        ) { id ->
                                            navController.navigate(Routes.builder(id))
                                        }
                                    },
                                    onOpenPremiumSettings = { navigateTopTab(Routes.PROFILE) }
                                )
                            }

                            composable(Routes.PROFILE) {
                                ProfileSettingsScreen(
                                    profile = profile,
                                    settings = settings,
                                    premiumState = premiumState,
                                    premiumManager = viewModel.premiumManager,
                                    adMobManager = viewModel.adMobManager,
                                    updateCheckState = updateCheckState,
                                    isCheckingUpdate = isCheckingUpdate,
                                    apkDownloadState = apkDownloadState,
                                    gitHubConnectionState = gitHubConnectionState,
                                    isConnectingGitHub = isConnectingGitHub,
                                    updater = viewModel.updater,
                                    onEditName = { viewModel.updateProfileName(it) },
                                    onThemeChange = { viewModel.setThemePreference(it) },
                                    onAiConsentChange = { viewModel.grantAiConsent(it) },
                                    onAdsConsentChange = { viewModel.setPersonalizedAdsConsent(it) },
                                    onGrantBonusAiCredits = { viewModel.grantBonusAiCredits() },
                                    onRefreshPremium = { viewModel.refreshPremiumEntitlement() },
                                    onConnectGitHubRepo = { input -> viewModel.connectGitHubRepository(input) },
                                    onResetGitHubRepo = { viewModel.resetGitHubRepository() },
                                    onCheckUpdates = { viewModel.checkForAppUpdates() },
                                    onDownloadUpdate = { rel -> viewModel.downloadReleaseApk(context, rel) },
                                    onClearCache = { viewModel.clearLocalCache() },
                                    onLogout = {
                                        scope.launch {
                                            authManager.signOut(credentialManager) {
                                                viewModel.premiumManager.resetOnSignOut()
                                            }
                                        }
                                    },
                                    onDeleteAccount = {
                                        scope.launch {
                                            val result = authManager.deleteAccount(credentialManager) {
                                                viewModel.deleteAllUserDataForAccountDeletion()
                                            }
                                            when (result) {
                                                AccountDeletionResult.Deleted -> Unit
                                                AccountDeletionResult.RequiresRecentLogin ->
                                                    viewModel.postMessage("For security, please log out and sign back in with Google before deleting your account.")
                                                is AccountDeletionResult.Error ->
                                                    viewModel.postMessage(result.message)
                                            }
                                        }
                                    },
                                    onMessage = { viewModel.postMessage(it) }
                                )
                            }

                            composable(
                                route = Routes.BUILDER,
                                arguments = listOf(navArgument("resumeId") { type = NavType.StringType })
                            ) { entry ->
                                val resumeId = entry.arguments?.getString("resumeId").orEmpty()
                                val doc = resumes.firstOrNull { it.resumeId == resumeId }
                                if (doc != null) {
                                    ResumeBuilderScreen(
                                        resume = doc,
                                        onSave = { viewModel.saveResumeLocally(it) },
                                        onBack = { navController.popBackStack() },
                                        onPreviewPdf = { navController.navigate(Routes.preview(doc.resumeId)) },
                                        onOpenAiTool = { feature ->
                                            viewModel.selectAiFeature(feature)
                                            navigateTopTab(Routes.AI_ASSISTANT)
                                        }
                                    )
                                }
                            }

                            composable(
                                route = Routes.PREVIEW,
                                arguments = listOf(navArgument("resumeId") { type = NavType.StringType })
                            ) { entry ->
                                val resumeId = entry.arguments?.getString("resumeId").orEmpty()
                                val doc = resumes.firstOrNull { it.resumeId == resumeId }
                                if (doc != null) {
                                    ResumePreviewPdfScreen(
                                        resume = doc,
                                        pdfState = pdfState,
                                        pdfGenerator = viewModel.pdfGenerator,
                                        premiumState = premiumState,
                                        onGeneratePdf = { viewModel.generatePdfPreview(context, doc) },
                                        onSwitchTemplate = { templateId ->
                                            viewModel.applyTemplateToResume(doc.resumeId, templateId)
                                        },
                                        onBack = { navController.popBackStack() },
                                        onMessage = { viewModel.postMessage(it) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
