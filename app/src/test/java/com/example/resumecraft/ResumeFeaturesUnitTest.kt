package com.example.resumecraft

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.resumecraft.ads.AdMobConfig
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.domain.model.PersonalInformation
import com.example.resumecraft.domain.model.PresetSentenceSection
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumePayload
import com.example.resumecraft.domain.model.ResumePresets
import com.example.resumecraft.domain.model.TemplateCatalog
import com.example.resumecraft.premium.AdAccessAction
import com.example.resumecraft.premium.RewardedAccessManager
import com.example.resumecraft.updater.ApkDownloadState
import com.example.resumecraft.updater.ApkIntegrityVerifier
import com.example.resumecraft.updater.AppReleaseInfo
import com.example.resumecraft.updater.GitHubReleaseAsset
import com.example.resumecraft.updater.GitHubReleaseDto
import com.example.resumecraft.updater.GitHubReleaseUpdater
import com.example.resumecraft.updater.GitHubReleasesApi
import com.example.resumecraft.updater.GitHubRepoConnectionResult
import com.example.resumecraft.updater.GitHubRepoMetadataDto
import com.example.resumecraft.updater.UpdateCheckResult
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ResumeFeaturesUnitTest {

    @Before
    fun resetFileProviderCache() {
        org.robolectric.util.ReflectionHelpers.getStaticField<MutableMap<*, *>>(
            androidx.core.content.FileProvider::class.java,
            "sCache"
        ).clear()
    }

    // --- 1. Offline Pre-Written Career Phrases & Skill Packs ---

    @Test
    fun `prewritten sentence library covers all resume sections and categories offline`() {
        PresetSentenceSection.entries.forEach { section ->
            val items = ResumePresets.sentencesFor(section)
            assertTrue("Expected presets for $section", items.isNotEmpty())
            items.forEach { item ->
                assertTrue(item.text.length >= 30)
                assertTrue(item.tag.isNotBlank())
            }
        }

        // Career Objectives exist for every single user category
        ResumeCategory.entries.forEach { cat ->
            val objectives = ResumePresets.sentencesFor(PresetSentenceSection.CAREER_OBJECTIVE, cat)
            assertTrue("Expected career objective for $cat", objectives.isNotEmpty())
        }

        // Skill packs provide technical, core, and soft skills
        assertTrue(ResumePresets.skillPacks.size >= 5)
        ResumePresets.skillPacks.forEach { pack ->
            assertTrue(pack.technicalSkills.isNotEmpty())
            assertTrue(pack.coreSkills.isNotEmpty())
            assertTrue(pack.softSkills.isNotEmpty())
        }
    }

    // --- 2. GitHub Releases Updater Tests ---

    @Test
    fun `updater detects new release latest version network failure and parses github repo urls`() = runTest {
        assertEquals("alice" to "MyResume", GitHubReleaseUpdater.parseRepoInput("alice/MyResume"))
        assertEquals("alice" to "MyResume", GitHubReleaseUpdater.parseRepoInput("https://github.com/alice/MyResume.git"))
        assertEquals("alice" to "MyResume", GitHubReleaseUpdater.parseRepoInput("https://github.com/alice/MyResume/releases/latest"))
        assertEquals("alice" to "MyResume", GitHubReleaseUpdater.parseRepoInput("git@github.com:alice/MyResume.git"))
        assertEquals(null, GitHubReleaseUpdater.parseRepoInput("not-a-valid-repo"))

        val newerApi = object : GitHubReleasesApi {
            override suspend fun getRepository(owner: String, repo: String) = GitHubRepoMetadataDto(
                fullName = "$owner/$repo",
                htmlUrl = "https://github.com/$owner/$repo",
                defaultBranch = "main",
                hasPages = true
            )

            override suspend fun getLatestRelease(owner: String, repo: String) = GitHubReleaseDto(
                tagName = "v1.2.0",
                body = "versionCode: 3\nSHA-256: `${"a".repeat(64)}`\nAdded 10 unique PDF layouts.",
                htmlUrl = "https://github.com/$owner/$repo/releases/tag/v1.2.0",
                assets = listOf(GitHubReleaseAsset("MyResume-v1.2.0.apk", "https://example.com/app.apk", 1024))
            )
        }
        val updater = GitHubReleaseUpdater(owner = "org", repo = "app", api = newerApi)

        val conn = updater.verifyRepositoryConnection("alice", "MyResume")
        assertTrue(conn is GitHubRepoConnectionResult.Connected)
        val connected = conn as GitHubRepoConnectionResult.Connected
        assertEquals("https://alice.github.io/MyResume/", connected.pagesUrl)
        assertTrue(connected.hasPages)

        val updateRes = updater.checkForUpdate(installedVersionCode = 1, installedVersionName = "1.0.0")
        assertTrue(updateRes is UpdateCheckResult.UpdateAvailable)
        val release = (updateRes as UpdateCheckResult.UpdateAvailable).release
        assertEquals(3, release.versionCode)
        assertEquals("a".repeat(64), release.expectedSha256)

        val upToDateRes = updater.checkForUpdate(installedVersionCode = 5, installedVersionName = "1.2.0")
        assertTrue(upToDateRes is UpdateCheckResult.UpToDate)

        val failingApi = object : GitHubReleasesApi {
            override suspend fun getRepository(owner: String, repo: String): GitHubRepoMetadataDto {
                throw IOException("No internet")
            }

            override suspend fun getLatestRelease(owner: String, repo: String): GitHubReleaseDto {
                throw IOException("No internet")
            }
        }
        val unavail = GitHubReleaseUpdater(api = failingApi).checkForUpdate(1, "1.0.0")
        assertTrue(unavail is UpdateCheckResult.Unavailable)
        assertTrue(GitHubReleaseUpdater(api = failingApi).verifyRepositoryConnection("a", "b") is GitHubRepoConnectionResult.Failed)

        assertTrue(GitHubReleaseUpdater.compareSemVer("1.10.0", "1.2.0") > 0)
        assertEquals(0, GitHubReleaseUpdater.compareSemVer("v1.0.0", "1.0.0"))
    }

    @Test
    fun `updater rejects checksum mismatch signature mismatch download failure and accepts verified apk`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeApkBytes = "FAKE_SIGNED_APK_PAYLOAD".toByteArray()
        val realSha256 = MessageDigest.getInstance("SHA-256").digest(fakeApkBytes)
            .joinToString("") { "%02x".format(it) }

        fun mockHttpClient(httpCode: Int, bytes: ByteArray = fakeApkBytes): OkHttpClient =
            OkHttpClient.Builder()
                .addInterceptor(Interceptor { chain ->
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(httpCode)
                        .message(if (httpCode == 200) "OK" else "Error")
                        .body(bytes.toResponseBody("application/vnd.android.package-archive".toMediaType()))
                        .build()
                })
                .build()

        val release = AppReleaseInfo(
            tagName = "v1.1.0",
            versionCode = 2,
            versionName = "1.1.0",
            releaseNotes = "Bug fixes",
            htmlUrl = "https://github.com/org/repo/releases/tag/v1.1.0",
            apkDownloadUrl = "https://example.com/MyResume-1.1.0.apk",
            expectedSha256 = realSha256
        )

        val failHttpUpdater = GitHubReleaseUpdater(okHttpClient = mockHttpClient(500))
        val httpStates = failHttpUpdater.downloadAndVerifyApk(context, release, setOf("cert1")).toList()
        assertTrue(httpStates.last() is ApkDownloadState.Failed)

        val wrongChecksumRelease = release.copy(expectedSha256 = "0".repeat(64))
        val checksumUpdater = GitHubReleaseUpdater(okHttpClient = mockHttpClient(200))
        val checksumStates = checksumUpdater.downloadAndVerifyApk(context, wrongChecksumRelease, setOf("cert1")).toList()
        val checksumFail = checksumStates.last() as ApkDownloadState.Failed
        assertTrue(checksumFail.reason.contains("SHA-256", ignoreCase = true))

        val badSigVerifier = object : ApkIntegrityVerifier {
            override fun computeFileSha256(file: File): String = realSha256
            override fun verifyApkPackageAndSignature(
                context: Context,
                apkFile: File,
                expectedPackageName: String,
                installedCertSha256Set: Set<String>
            ): Result<Unit> = Result.failure(SecurityException("Signing certificate mismatch"))
        }
        val badSigUpdater = GitHubReleaseUpdater(okHttpClient = mockHttpClient(200), verifier = badSigVerifier)
        val badSigStates = badSigUpdater.downloadAndVerifyApk(context, release, setOf("cert1")).toList()
        assertTrue((badSigStates.last() as ApkDownloadState.Failed).reason.contains("certificate", ignoreCase = true))

        val goodVerifier = object : ApkIntegrityVerifier {
            override fun computeFileSha256(file: File): String = realSha256
            override fun verifyApkPackageAndSignature(
                context: Context,
                apkFile: File,
                expectedPackageName: String,
                installedCertSha256Set: Set<String>
            ): Result<Unit> = Result.success(Unit)
        }
        val okUpdater = GitHubReleaseUpdater(okHttpClient = mockHttpClient(200), verifier = goodVerifier)
        val okStates = okUpdater.downloadAndVerifyApk(context, release, setOf("cert1")).toList()
        val ready = okStates.last() as ApkDownloadState.ReadyToInstall
        assertEquals(realSha256, ready.sha256)
        assertTrue(ready.apkFile.exists())
        assertTrue(ready.apkFile.name.startsWith("MyResume-"))

        val installIntent = okUpdater.buildInstallIntent(context, ready.apkFile)
        assertEquals("application/vnd.android.package-archive", installIntent.type)
        assertEquals("content", installIntent.data?.scheme)
    }

    // --- 3. AdMob & Ad-Supported Access Tests (Zero Payments) ---

    @Test
    fun `admob manager validates interstitial rewarded banner ids and respects consent`() {
        val manager = AdMobManager(AdMobConfig())
        assertTrue(manager.config.isTestMode)
        assertTrue(manager.config.appId.contains(AdMobConfig.TEST_PUBLISHER_PREFIX))
        assertTrue(manager.config.bannerUnitId.contains(AdMobConfig.TEST_PUBLISHER_PREFIX))
        assertTrue(manager.config.interstitialUnitId.contains(AdMobConfig.TEST_PUBLISHER_PREFIX))
        assertTrue(manager.config.rewardedUnitId.contains(AdMobConfig.TEST_PUBLISHER_PREFIX))

        assertTrue(AdMobConfig.isValidAppId("ca-app-pub-1234567890123456~1234567890"))
        assertFalse(AdMobConfig.isValidAppId("invalid-id"))
        assertTrue(AdMobConfig.isValidAdUnitId("ca-app-pub-1234567890123456/1234567890"))
        assertFalse(AdMobConfig.isValidAdUnitId("bad-unit"))

        val nonPersonalized = manager.buildAdRequest(personalizedConsentGranted = false)
        assertNotNull(nonPersonalized)
        val personalized = manager.buildAdRequest(personalizedConsentGranted = true)
        assertNotNull(personalized)
    }

    @Test
    fun `rewarded access manager tracks view download and pro template ads without payments`() {
        val accessManager = RewardedAccessManager()

        val classic = TemplateCatalog.byId("classic_ats")
        assertFalse(accessManager.requiresAdForTemplate(classic))

        val executive = TemplateCatalog.byId("executive_professional")
        assertTrue(accessManager.requiresAdForTemplate(executive))

        accessManager.recordAdAccess(AdAccessAction.RESUME_VIEW, "My First Resume")
        accessManager.recordAdAccess(AdAccessAction.RESUME_DOWNLOAD, "Download PDF")
        accessManager.recordAdAccess(AdAccessAction.PRO_TEMPLATE, executive.name)

        val state = accessManager.accessState.value
        assertEquals(3, state.totalAdsCompletedThisSession)
        assertEquals(1, state.resumeViewsWithAd)
        assertEquals(1, state.resumeDownloadsWithAd)
        assertEquals(1, state.proTemplatesUnlocked)
        // Pro template still requires ad on every subsequent use (zero permanent payment state)
        assertTrue(accessManager.requiresAdForTemplate(executive))

        accessManager.resetOnSignOut()
        assertEquals(0, accessManager.accessState.value.totalAdsCompletedThisSession)
        assertEquals(null, accessManager.accessState.value.lastEvent)
    }

    // --- 4. Domain Validation & Categories ---

    @Test
    fun `resume validation checks required fields and supports all 5 user categories`() {
        assertEquals(5, ResumeCategory.entries.size)

        val invalidDoc = ResumeDocument(
            title = "   ",
            payload = ResumePayload(
                personalInformation = PersonalInformation(fullName = "", email = "not-an-email")
            )
        )
        val errors = invalidDoc.validateForSave()
        assertEquals(3, errors.size)

        val validDoc = ResumeDocument(
            title = "Graduate Resume",
            payload = ResumePayload(
                personalInformation = PersonalInformation(
                    fullName = "Rohan Das",
                    email = "rohan@example.com",
                    summary = "CS graduate."
                )
            )
        )
        assertTrue(validDoc.validateForSave().isEmpty())
        assertTrue(validDoc.completionPercent() in 1..100)
    }
}
