package com.example.resumecraft.navigation

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeTemplate
import com.example.resumecraft.domain.model.ThemePreference
import com.example.resumecraft.ui.screens.AuthScreen
import com.example.resumecraft.ui.screens.DashboardScreen
import com.example.resumecraft.ui.screens.MyResumesScreen
import com.example.resumecraft.ui.screens.ProfileSettingsScreen
import com.example.resumecraft.ui.screens.ResumeBuilderScreen
import com.example.resumecraft.ui.screens.ResumePreviewPdfScreen
import com.example.resumecraft.ui.screens.TemplatesScreen
import com.example.resumecraft.ui.viewmodel.AuthUiState
import com.example.resumecraft.ui.viewmodel.ResumeCraftViewModel
import com.example.ui.theme.ResumeCraftTheme

object Routes {
    const val DASHBOARD = "dashboard"
    const val MY_RESUMES = "my_resumes"
    const val TEMPLATES = "templates"
    const val PROFILE = "profile"
    const val BUILDER = "builder/{resumeId}"
    const val PREVIEW = "preview/{resumeId}"

    fun builder(resumeId: String) = "builder/$resumeId"
    fun preview(resumeId: String) = "preview/$resumeId"
}

private enum class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    HOME(Routes.DASHBOARD, "Home", Icons.Filled.Home),
    RESUMES(Routes.MY_RESUMES, "Resumes", Icons.Filled.Description),
    TEMPLATES(Routes.TEMPLATES, "Templates", Icons.Filled.GridView),
    PROFILE(Routes.PROFILE, "Profile", Icons.Filled.Person)
}

@Composable
fun ResumeCraftRootApp(
    viewModel: ResumeCraftViewModel = viewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val darkTheme = when (settings.themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    ResumeCraftTheme(darkTheme = darkTheme) {
        val context = LocalContext.current
        val activity = remember(context) { context.findActivity() }
        when (authState) {
            AuthUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            AuthUiState.SignedOut -> {
                Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
                    Box(modifier = Modifier.padding(padding)) {
                        AuthScreen(
                            onGoogleSignIn = { viewModel.signInWithGoogle(activity) }
                        )
                    }
                }
            }

            is AuthUiState.Authenticated -> {
                AuthenticatedAppShell(
                    viewModel = viewModel,
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    viewModel: ResumeCraftViewModel,
    snackbarHostState: SnackbarHostState
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val profile by viewModel.studentProfile.collectAsStateWithLifecycle()
    val resumes by viewModel.resumes.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val rewardedAccessState by viewModel.rewardedAccessState.collectAsStateWithLifecycle()
    val adMobRuntimeState by viewModel.adMobManager.runtimeState.collectAsStateWithLifecycle()
    val updaterState by viewModel.updaterState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val showMainNav = currentRoute in setOf(
        Routes.DASHBOARD,
        Routes.MY_RESUMES,
        Routes.TEMPLATES,
        Routes.PROFILE
    )
    val isWideScreen = LocalConfiguration.current.screenWidthDp >= 600

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.DASHBOARD) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openResumePreviewWithAd(resumeId: String) {
        val title = resumes.firstOrNull { it.resumeId == resumeId }?.title ?: "Resume"
        viewModel.adMobManager.showResumeViewAd(
            activity = activity,
            personalizedConsentGranted = settings.personalizedAdsConsent,
            onProceed = { adShown ->
                if (adShown) {
                    viewModel.recordResumeViewAd(title)
                }
                navController.navigate(Routes.preview(resumeId))
            },
            onStatusMessage = { msg -> viewModel.showMessage(msg) }
        )
    }

    fun unlockProTemplate(template: ResumeTemplate, onUnlocked: () -> Unit) {
        viewModel.adMobManager.showRewardedAd(
            activity = activity,
            personalizedConsentGranted = settings.personalizedAdsConsent,
            onRewardEarned = {
                viewModel.recordProTemplateUnlock(template)
                onUnlocked()
            },
            onUnavailable = { msg -> viewModel.showMessage(msg) }
        )
    }

    Row(modifier = Modifier.fillMaxSize()) {
        if (showMainNav && isWideScreen) {
            NavigationRail {
                BottomTab.entries.forEach { tab ->
                    NavigationRailItem(
                        selected = currentRoute == tab.route,
                        onClick = { navigateToTab(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("nav_rail_${tab.name.lowercase()}")
                    )
                }
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (showMainNav && !isWideScreen) {
                    NavigationBar {
                        BottomTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = { navigateToTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_bar_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = Routes.DASHBOARD,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(Routes.DASHBOARD) {
                    DashboardScreen(
                        profile = profile,
                        resumes = resumes,
                        syncState = syncState,
                        adMobManager = viewModel.adMobManager,
                        personalizedAdsConsent = settings.personalizedAdsConsent,
                        onCreateResume = { title, category ->
                            viewModel.createResume(title, category) { created ->
                                navController.navigate(Routes.builder(created.resumeId))
                            }
                        },
                        onOpenResume = { id -> navController.navigate(Routes.builder(id)) },
                        onPreviewResume = { id -> openResumePreviewWithAd(id) },
                        onNavigateResumes = { navigateToTab(Routes.MY_RESUMES) },
                        onNavigateTemplates = { navigateToTab(Routes.TEMPLATES) },
                        onNavigateProfile = { navigateToTab(Routes.PROFILE) },
                        onSyncNow = { viewModel.syncNow() }
                    )
                }

                composable(Routes.MY_RESUMES) {
                    MyResumesScreen(
                        resumes = resumes,
                        onCreateResume = { title, category ->
                            viewModel.createResume(title, category) { created ->
                                navController.navigate(Routes.builder(created.resumeId))
                            }
                        },
                        onEditResume = { id -> navController.navigate(Routes.builder(id)) },
                        onPreviewPdf = { id -> openResumePreviewWithAd(id) },
                        onDuplicateResume = { id -> viewModel.duplicateResume(id) },
                        onRenameResume = { id, newTitle -> viewModel.renameResume(id, newTitle) },
                        onDeleteResume = { id -> viewModel.deleteResume(id) },
                        onResolveConflict = { id, res -> viewModel.resolveConflict(id, res) }
                    )
                }

                composable(Routes.TEMPLATES) {
                    TemplatesScreen(
                        resumes = resumes,
                        styleOptions = settings.styleOptions,
                        adMobManager = viewModel.adMobManager,
                        personalizedAdsConsent = settings.personalizedAdsConsent,
                        onApplyTemplateToResume = { resumeId, templateId ->
                            viewModel.applyTemplate(resumeId, templateId)
                            openResumePreviewWithAd(resumeId)
                        },
                        onCreateWithTemplate = { templateId ->
                            viewModel.createResume("My Resume", ResumeCategory.GENERAL, templateId) { created ->
                                navController.navigate(Routes.builder(created.resumeId))
                            }
                        },
                        onUnlockProTemplateWithAd = { template, onUnlocked ->
                            unlockProTemplate(template, onUnlocked)
                        },
                        onUpdateAccentHex = { viewModel.setPdfAccentOverride(it) },
                        onUpdateFontScale = { viewModel.setPdfFontScale(it) },
                        onToggleShowDividers = { viewModel.setPdfShowDividers(it) },
                        onToggleUseSkillChips = { viewModel.setPdfUseSkillChips(it) }
                    )
                }

                composable(Routes.PROFILE) {
                    ProfileSettingsScreen(
                        profile = profile,
                        settings = settings,
                        syncState = syncState,
                        rewardedAccessState = rewardedAccessState,
                        adMobConfig = viewModel.adMobManager.config,
                        adMobRuntimeState = adMobRuntimeState,
                        updaterState = updaterState,
                        onUpdateDisplayName = { viewModel.updateDisplayName(it) },
                        onThemeChange = { viewModel.setThemePreference(it) },
                        onPersonalizedAdsChange = { viewModel.setPersonalizedAdsConsent(it) },
                        onSyncNow = { viewModel.syncNow() },
                        onClearLocalCache = { viewModel.clearLocalCache() },
                        onConnectGitHubRepo = { viewModel.connectGitHubRepository(it) },
                        onResetGitHubRepo = { viewModel.resetGitHubRepositoryToDefault() },
                        onCheckForUpdates = { viewModel.checkForAppUpdate() },
                        onDownloadUpdate = { viewModel.downloadAndVerifyUpdate(it) },
                        onInstallApk = { apkFile ->
                            runCatching {
                                context.startActivity(viewModel.updater.buildInstallIntent(context, apkFile))
                            }.onFailure {
                                viewModel.showMessage("Enable 'Install unknown apps' for My Resume to install updates.")
                            }
                        },
                        onSignOut = { clearCache -> viewModel.signOut(context, clearCache) },
                        onDeleteAccount = { viewModel.deleteAccountAndAllData(context) }
                    )
                }

                composable(
                    route = Routes.BUILDER,
                    arguments = listOf(navArgument("resumeId") { type = NavType.StringType })
                ) { entry ->
                    val resumeId = entry.arguments?.getString("resumeId").orEmpty()
                    val resume = resumes.firstOrNull { it.resumeId == resumeId }
                    if (resume != null) {
                        ResumeBuilderScreen(
                            resume = resume,
                            onSave = { viewModel.saveResume(it) },
                            onPreviewPdf = { id -> openResumePreviewWithAd(id) },
                            onBack = { navController.popBackStack() }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Resume not found.")
                        }
                    }
                }

                composable(
                    route = Routes.PREVIEW,
                    arguments = listOf(navArgument("resumeId") { type = NavType.StringType })
                ) { entry ->
                    val resumeId = entry.arguments?.getString("resumeId").orEmpty()
                    val resume = resumes.firstOrNull { it.resumeId == resumeId }
                    if (resume != null) {
                        ResumePreviewPdfScreen(
                            resume = resume,
                            styleOptions = settings.styleOptions,
                            adMobManager = viewModel.adMobManager,
                            personalizedAdsConsent = settings.personalizedAdsConsent,
                            onSwitchTemplate = { newTemplateId ->
                                viewModel.applyTemplate(resume.resumeId, newTemplateId)
                            },
                            onUnlockProTemplateWithAd = { template, onUnlocked ->
                                unlockProTemplate(template, onUnlocked)
                            },
                            onRecordDownloadAd = { label -> viewModel.recordResumeDownloadAd(label) },
                            onUpdateAccentHex = { viewModel.setPdfAccentOverride(it) },
                            onUpdateFontScale = { viewModel.setPdfFontScale(it) },
                            onToggleShowDividers = { viewModel.setPdfShowDividers(it) },
                            onToggleUseSkillChips = { viewModel.setPdfUseSkillChips(it) },
                            onMessage = { viewModel.showMessage(it) },
                            onBack = { navController.popBackStack() }
                        )
                    } else {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Resume not found.")
                        }
                    }
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
