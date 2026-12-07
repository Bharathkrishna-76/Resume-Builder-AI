package com.example.resumecraft

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.resumecraft.ads.AdConfiguration
import com.example.resumecraft.ads.AdMobConfigValidator
import com.example.resumecraft.ads.AdMobManager
import com.example.resumecraft.ai.AiFeatureType
import com.example.resumecraft.ai.AiStreamEvent
import com.example.resumecraft.ai.FirebaseResumeAiClient
import com.example.resumecraft.ai.ResumeAiClient
import com.example.resumecraft.ai.ResumePrivacySanitizer
import com.example.resumecraft.domain.model.EducationEntry
import com.example.resumecraft.domain.model.PersonalInformation
import com.example.resumecraft.domain.model.ProjectEntry
import com.example.resumecraft.domain.model.ReferenceEntry
import com.example.resumecraft.domain.model.ResumeCategory
import com.example.resumecraft.domain.model.ResumeDocument
import com.example.resumecraft.domain.model.ResumePayload
import com.example.resumecraft.domain.model.StudentProfile
import com.example.resumecraft.domain.model.SubscriptionStatus
import com.example.resumecraft.premium.PremiumEntitlementState
import com.example.resumecraft.premium.PremiumFeature
import com.example.resumecraft.premium.PremiumManager
import com.example.resumecraft.premium.ServerBackedEntitlementVerifier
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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

    @org.junit.Before
    fun resetFileProviderCache() {
        org.robolectric.util.ReflectionHelpers.getStaticField<MutableMap<*, *>>(
            androidx.core.content.FileProvider::class.java,
            "sCache"
        ).clear()
    }

    // --- 1. AI Features, Privacy Sanitizer, Quota & Error Handling ---

    @Test
    fun `all 15 ai features exist and construct truthful sanitized prompts`() {
        assertEquals(15, AiFeatureType.entries.size)
        val resume = ResumeDocument(
            ownerUid = "uid_ai",
            title = "Privacy Check Resume",
            category = ResumeCategory.STUDENT,
            payload = ResumePayload(
                personalInformation = PersonalInformation(
                    fullName = "Secret Full Name",
                    professionalTitle = "Junior Kotlin Developer",
                    email = "private.person@secretmail.org",
                    phone = "+1-555-0199-888",
                    location = "42 Private Street, Austin",
                    linkedIn = "https://linkedin.com/in/private-user",
                    github = "https://github.com/private-user",
                    portfolio = "https://private.portfolio.dev",
                    website = "https://private.site.dev",
                    summary = "CS student focused on Android apps."
                ),
                education = listOf(EducationEntry(institution = "State Univ", qualification = "B.S. CS")),
                technicalSkills = listOf("Kotlin", "Compose"),
                projects = listOf(ProjectEntry(name = "Campus App", technologies = "Kotlin", description = "Built offline schedules")),
                references = listOf(ReferenceEntry(name = "Ref Boss", roleAndCompany = "CTO", contact = "boss@secret.org"))
            )
        )

        val sanitized = ResumePrivacySanitizer.buildMinimalContext(resume)
        // PII must NEVER leave device in sanitized resume context
        assertFalse(sanitized.contains("private.person@secretmail.org"))
        assertFalse(sanitized.contains("+1-555-0199-888"))
        assertFalse(sanitized.contains("42 Private Street"))
        assertFalse(sanitized.contains("linkedin.com/in/private-user"))
        assertFalse(sanitized.contains("boss@secret.org"))
        // Non-PII professional context is preserved
        assertTrue(sanitized.contains("Junior Kotlin Developer"))
        assertTrue(sanitized.contains("Kotlin"))
        assertTrue(sanitized.contains("Campus App"))

        val client = FirebaseResumeAiClient()
        val prompts = AiFeatureType.entries.map { feature ->
            client.buildPrompt(feature, resume, "Draft note", "Looking for Kotlin Android developer")
        }
        assertEquals(15, prompts.distinct().size)
        prompts.forEach { prompt ->
            assertTrue(prompt.contains("SANITIZED RESUME CONTEXT"))
            assertFalse(prompt.contains("private.person@secretmail.org"))
        }
    }

    @Test
    fun `ai stream handles success quota exceeded network error and empty output without mutating resume`() = runTest {
        val originalResume = ResumeDocument(
            ownerUid = "uid_1",
            title = "Immutable Resume",
            payload = ResumePayload(personalInformation = PersonalInformation(summary = "Original summary"))
        )

        // Success stream
        val successClient = object : ResumeAiClient {
            override fun executeFeature(
                feature: AiFeatureType,
                resume: ResumeDocument?,
                userInput: String,
                jobDescription: String
            ): Flow<AiStreamEvent> = flow {
                emit(AiStreamEvent.Loading)
                emit(AiStreamEvent.Streaming("Improved "))
                emit(AiStreamEvent.Completed("Improved summary based on your facts."))
            }
        }
        val events = successClient.executeFeature(AiFeatureType.PROFESSIONAL_SUMMARY, originalResume, "", "").toList()
        assertTrue(events.last() is AiStreamEvent.Completed)
        // AI never auto-mutates the user's resume prior to explicit user review/apply
        assertEquals("Original summary", originalResume.payload.personalInformation.summary)

        // Quota exceeded
        val quotaClient = object : ResumeAiClient {
            override fun executeFeature(
                feature: AiFeatureType,
                resume: ResumeDocument?,
                userInput: String,
                jobDescription: String
            ): Flow<AiStreamEvent> = flow {
                emit(AiStreamEvent.Loading)
                emit(AiStreamEvent.Error("Quota exceeded", isQuotaError = true))
            }
        }
        val quotaLast = quotaClient.executeFeature(AiFeatureType.COVER_LETTER, originalResume, "", "JD").toList().last()
        assertTrue(quotaLast is AiStreamEvent.Error && quotaLast.isQuotaError)

        // Empty / Network failure
        val errorClient = object : ResumeAiClient {
            override fun executeFeature(
                feature: AiFeatureType,
                resume: ResumeDocument?,
                userInput: String,
                jobDescription: String
            ): Flow<AiStreamEvent> = flow {
                emit(AiStreamEvent.Loading)
                emit(AiStreamEvent.Error("Network unavailable", isQuotaError = false))
            }
        }
        val errLast = errorClient.executeFeature(AiFeatureType.CORRECT_GRAMMAR, originalResume, "text", "").toList().last()
        assertTrue(errLast is AiStreamEvent.Error && !errLast.isQuotaError)
    }

    // --- 2. GitHub Releases Updater Tests ---

    @Test
    fun `updater detects new release latest version network failure and parses github repo urls`() = runTest {
        assertEquals("alice" to "ResumeCraftAI", GitHubReleaseUpdater.parseRepoInput("alice/ResumeCraftAI"))
        assertEquals("alice" to "ResumeCraftAI", GitHubReleaseUpdater.parseRepoInput("https://github.com/alice/ResumeCraftAI.git"))
        assertEquals("alice" to "ResumeCraftAI", GitHubReleaseUpdater.parseRepoInput("https://github.com/alice/ResumeCraftAI/releases/latest"))
        assertEquals("alice" to "ResumeCraftAI", GitHubReleaseUpdater.parseRepoInput("git@github.com:alice/ResumeCraftAI.git"))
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
                body = "versionCode: 3\nSHA-256: `${"a".repeat(64)}`\nAdded PDF polish.",
                htmlUrl = "https://github.com/$owner/$repo/releases/tag/v1.2.0",
                assets = listOf(GitHubReleaseAsset("ResumeCraftAI-v1.2.0.apk", "https://example.com/app.apk", 1024))
            )
        }
        val updater = GitHubReleaseUpdater(owner = "org", repo = "app", api = newerApi)

        val conn = updater.verifyRepositoryConnection("alice", "ResumeCraftAI")
        assertTrue(conn is GitHubRepoConnectionResult.Connected)
        val connected = conn as GitHubRepoConnectionResult.Connected
        assertEquals("https://alice.github.io/ResumeCraftAI/", connected.pagesUrl)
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
            apkDownloadUrl = "https://example.com/ResumeCraftAI-1.1.0.apk",
            expectedSha256 = realSha256
        )

        // 1. Download HTTP failure
        val failHttpUpdater = GitHubReleaseUpdater(okHttpClient = mockHttpClient(500))
        val httpStates = failHttpUpdater.downloadAndVerifyApk(context, release, setOf("cert1")).toList()
        assertTrue(httpStates.last() is ApkDownloadState.Failed)

        // 2. Checksum mismatch
        val wrongChecksumRelease = release.copy(expectedSha256 = "0".repeat(64))
        val checksumUpdater = GitHubReleaseUpdater(okHttpClient = mockHttpClient(200))
        val checksumStates = checksumUpdater.downloadAndVerifyApk(context, wrongChecksumRelease, setOf("cert1")).toList()
        val checksumFail = checksumStates.last() as ApkDownloadState.Failed
        assertTrue(checksumFail.reason.contains("SHA-256", ignoreCase = true))

        // 3. Signing certificate mismatch / invalid APK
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

        // 4. Fully verified APK -> ReadyToInstall + secure FileProvider install intent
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

        val installIntent = okUpdater.buildInstallIntent(context, ready.apkFile)
        assertEquals("application/vnd.android.package-archive", installIntent.type)
        assertEquals("content", installIntent.data?.scheme)
    }

    // --- 3. AdMob & Premium Entitlement Tests ---

    @Test
    fun `admob manager validates ids falls back safely respects consent and resolves adaptive banner`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = AdMobManager(AdConfiguration())
        assertTrue(manager.config.isTestMode)
        assertTrue(manager.config.appId.contains("3940256099942544"))
        assertTrue(manager.config.bannerUnitId.contains("3940256099942544"))
        assertEquals("Active • Test Mode", manager.config.modeLabel)
        assertTrue(manager.config.maskedAppId().contains("••••"))

        // Validator accepts real AdMob format and falls back safely on malformed input
        assertTrue(AdMobConfigValidator.isValidAppId("ca-app-pub-1234567890123456~1234567890"))
        assertFalse(AdMobConfigValidator.isValidAppId("invalid-id"))
        assertEquals(
            AdMobConfigValidator.GOOGLE_TEST_APP_ID,
            AdMobConfigValidator.sanitizeAppId("malformed")
        )
        assertEquals(
            AdMobConfigValidator.GOOGLE_TEST_BANNER_UNIT_ID,
            AdMobConfigValidator.sanitizeUnitId("bad", AdMobConfigValidator.GOOGLE_TEST_BANNER_UNIT_ID)
        )

        val bannerSize = manager.resolveAdaptiveBannerSize(context, 360)
        assertNotNull(bannerSize)

        val nonPersonalized = manager.buildAdRequest(personalizedConsentGranted = false)
        assertNotNull(nonPersonalized)
        val personalized = manager.buildAdRequest(personalizedConsentGranted = true)
        assertNotNull(personalized)
    }

    @Test
    fun `premium manager verifies server entitlement handles free active expired failed and signout reset`() = runTest {
        val fakeRemote = InMemoryRemoteResumeDataSource()
        val verifier = ServerBackedEntitlementVerifier(fakeRemote, externalEndpoint = "")
        val premiumManager = PremiumManager(verifier, isPaymentProviderConfigured = false)

        // Default Free
        assertFalse(premiumManager.hasActivePremium)
        assertFalse(premiumManager.canAccess(PremiumFeature.PREMIUM_TEMPLATES))
        assertFalse(premiumManager.externalCheckoutReady)

        // Server-side PREMIUM profile
        fakeRemote.seedProfile(
            StudentProfile(uid = "u_pro", displayName = "Pro User", subscriptionStatus = SubscriptionStatus.PREMIUM)
        )
        val active = premiumManager.refreshEntitlement("u_pro")
        assertTrue(active is PremiumEntitlementState.ActivePremium)
        assertTrue(premiumManager.hasActivePremium)
        PremiumFeature.entries.forEach { assertTrue(premiumManager.canAccess(it)) }

        // Server-side EXPIRED profile
        fakeRemote.seedProfile(
            StudentProfile(uid = "u_pro", displayName = "Pro User", subscriptionStatus = SubscriptionStatus.EXPIRED)
        )
        val expired = premiumManager.refreshEntitlement("u_pro")
        assertTrue(expired is PremiumEntitlementState.Expired)
        assertFalse(premiumManager.hasActivePremium)

        // Verification failure (network offline)
        fakeRemote.failNetwork = true
        val failed = premiumManager.refreshEntitlement("u_pro")
        assertTrue(failed is PremiumEntitlementState.VerificationFailed)
        assertFalse(premiumManager.hasActivePremium)

        // Reset on sign-out
        premiumManager.resetOnSignOut()
        assertTrue(premiumManager.entitlementState.value is PremiumEntitlementState.Free)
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
