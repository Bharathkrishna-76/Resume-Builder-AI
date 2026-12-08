package com.example.resumecraft.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Path
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GitHubReleaseAsset(
    val name: String,
    @Json(name = "browser_download_url") val downloadUrl: String,
    val size: Long = 0L
)

@JsonClass(generateAdapter = true)
data class GitHubReleaseDto(
    @Json(name = "tag_name") val tagName: String,
    val name: String? = null,
    val body: String? = null,
    @Json(name = "html_url") val htmlUrl: String = "",
    val assets: List<GitHubReleaseAsset> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GitHubRepoMetadataDto(
    @Json(name = "full_name") val fullName: String,
    @Json(name = "html_url") val htmlUrl: String = "",
    @Json(name = "default_branch") val defaultBranch: String = "main",
    val description: String? = null,
    @Json(name = "has_pages") val hasPages: Boolean = false
)

interface GitHubReleasesApi {
    @Headers("Accept: application/vnd.github+json")
    @GET("repos/{owner}/{repo}")
    suspend fun getRepository(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): GitHubRepoMetadataDto

    @Headers("Accept: application/vnd.github+json")
    @GET("repos/{owner}/{repo}/releases/latest")
    suspend fun getLatestRelease(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): GitHubReleaseDto
}

sealed interface GitHubRepoConnectionResult {
    data class Connected(
        val owner: String,
        val repo: String,
        val htmlUrl: String,
        val defaultBranch: String,
        val pagesUrl: String,
        val hasPages: Boolean
    ) : GitHubRepoConnectionResult

    data class Failed(val reason: String) : GitHubRepoConnectionResult
}

data class AppReleaseInfo(
    val tagName: String,
    val versionCode: Int,
    val versionName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val expectedSha256: String?
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Unavailable(val reason: String) : UpdateCheckResult
}

sealed interface ApkDownloadState {
    data class Downloading(val progressPercent: Int) : ApkDownloadState
    data object Verifying : ApkDownloadState
    data class ReadyToInstall(val apkFile: File, val sha256: String) : ApkDownloadState
    data class Failed(val reason: String) : ApkDownloadState
}

interface ApkIntegrityVerifier {
    fun computeFileSha256(file: File): String
    fun verifyApkPackageAndSignature(
        context: Context,
        apkFile: File,
        expectedPackageName: String,
        installedCertSha256Set: Set<String>
    ): Result<Unit>
}

class AndroidApkIntegrityVerifier : ApkIntegrityVerifier {
    override fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            var read = input.read(buffer)
            while (read != -1) {
                digest.update(buffer, 0, read)
                read = input.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    override fun verifyApkPackageAndSignature(
        context: Context,
        apkFile: File,
        expectedPackageName: String,
        installedCertSha256Set: Set<String>
    ): Result<Unit> {
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return Result.failure(IllegalArgumentException("Downloaded APK file is empty or missing."))
        }
        val pm = context.packageManager
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
        } ?: return Result.failure(IllegalArgumentException("Invalid or corrupted APK archive."))

        if (archiveInfo.packageName != expectedPackageName) {
            return Result.failure(
                SecurityException(
                    "Package ID mismatch: expected $expectedPackageName but got ${archiveInfo.packageName}."
                )
            )
        }

        val apkCerts = extractCertSha256Set(archiveInfo)
        if (installedCertSha256Set.isEmpty() || apkCerts.isEmpty() || apkCerts.intersect(installedCertSha256Set).isEmpty()) {
            return Result.failure(
                SecurityException("Signing certificate mismatch. Refusing to install unverified APK.")
            )
        }
        return Result.success(Unit)
    }

    fun getInstalledSigningCertDigests(context: Context): Set<String> {
        val pm = context.packageManager
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        }
        return extractCertSha256Set(pkgInfo)
    }

    private fun extractCertSha256Set(info: android.content.pm.PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners ?: emptyArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: emptyArray()
        }
        return signatures.map { sig ->
            val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
            digest.joinToString("") { "%02x".format(it) }
        }.toSet()
    }
}

class GitHubReleaseUpdater(
    private val owner: String = BuildConfig.GITHUB_OWNER,
    private val repo: String = BuildConfig.GITHUB_REPO,
    private val api: GitHubReleasesApi = createDefaultApi(),
    private val okHttpClient: OkHttpClient = defaultHttpClient(),
    private val verifier: ApkIntegrityVerifier = AndroidApkIntegrityVerifier()
) {
    /**
     * Verifies a public GitHub repository connection (no Personal Access Token needed)
     * and returns its canonical metadata and GitHub Pages URL.
     */
    suspend fun verifyRepositoryConnection(
        targetOwner: String = owner,
        targetRepo: String = repo
    ): GitHubRepoConnectionResult = withContext(Dispatchers.IO) {
        val cleanOwner = targetOwner.trim()
        val cleanRepo = targetRepo.trim()
        if (cleanOwner.isBlank() || cleanRepo.isBlank()) {
            return@withContext GitHubRepoConnectionResult.Failed("Enter a valid GitHub repository (owner/repo).")
        }
        try {
            val meta = api.getRepository(cleanOwner, cleanRepo)
            val canonicalParts = meta.fullName.split("/", limit = 2)
            val resolvedOwner = canonicalParts.getOrNull(0)?.ifBlank { cleanOwner } ?: cleanOwner
            val resolvedRepo = canonicalParts.getOrNull(1)?.ifBlank { cleanRepo } ?: cleanRepo
            GitHubRepoConnectionResult.Connected(
                owner = resolvedOwner,
                repo = resolvedRepo,
                htmlUrl = meta.htmlUrl.ifBlank { "https://github.com/$resolvedOwner/$resolvedRepo" },
                defaultBranch = meta.defaultBranch,
                pagesUrl = "https://$resolvedOwner.github.io/$resolvedRepo/",
                hasPages = meta.hasPages
            )
        } catch (e: Exception) {
            GitHubRepoConnectionResult.Failed(
                "Could not verify $cleanOwner/$cleanRepo on GitHub: ${e.localizedMessage ?: "Repository not reachable"}"
            )
        }
    }

    suspend fun checkForUpdate(
        installedVersionCode: Int = BuildConfig.VERSION_CODE,
        installedVersionName: String = BuildConfig.VERSION_NAME,
        targetOwner: String = owner,
        targetRepo: String = repo
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val activeOwner = targetOwner.trim().ifBlank { owner }
        val activeRepo = targetRepo.trim().ifBlank { repo }
        try {
            val dto = api.getLatestRelease(activeOwner, activeRepo)
            val parsedVersionName = dto.tagName.removePrefix("v").trim()
            val parsedCode = extractVersionCode(dto.body, parsedVersionName)
            val apkAsset = dto.assets.firstOrNull {
                it.name.startsWith("MyResume", ignoreCase = true) && it.name.endsWith(".apk", ignoreCase = true)
            } ?: dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            val expectedSha = extractSha256FromNotes(dto.body)

            val releaseInfo = AppReleaseInfo(
                tagName = dto.tagName,
                versionCode = parsedCode,
                versionName = parsedVersionName,
                releaseNotes = dto.body?.ifBlank { "No release notes provided." } ?: "No release notes provided.",
                htmlUrl = dto.htmlUrl,
                apkDownloadUrl = apkAsset?.downloadUrl,
                expectedSha256 = expectedSha
            )

            val isNewer = parsedCode > installedVersionCode ||
                compareSemVer(parsedVersionName, installedVersionName) > 0

            if (isNewer && releaseInfo.apkDownloadUrl != null) {
                UpdateCheckResult.UpdateAvailable(releaseInfo)
            } else {
                UpdateCheckResult.UpToDate(installedVersionName)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Unavailable(
                "Could not reach GitHub Releases ($activeOwner/$activeRepo): ${e.localizedMessage ?: "Network unavailable"}"
            )
        }
    }

    fun downloadAndVerifyApk(
        context: Context,
        release: AppReleaseInfo,
        installedCerts: Set<String>
    ): Flow<ApkDownloadState> = flow {
        val url = release.apkDownloadUrl
        if (url.isNullOrBlank()) {
            emit(ApkDownloadState.Failed("No APK asset attached to release ${release.tagName}."))
            return@flow
        }

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updatesDir, "MyResume-${release.versionName}.apk")

        try {
            emit(ApkDownloadState.Downloading(0))
            val request = Request.Builder().url(url).build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(ApkDownloadState.Failed("Download failed with HTTP ${response.code}."))
                    return@flow
                }
                val body = response.body
                    ?: run {
                        emit(ApkDownloadState.Failed("Empty APK response body."))
                        return@flow
                    }
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(8192)
                        var read = input.read(buffer)
                        while (read != -1) {
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            if (totalBytes > 0) {
                                val pct = ((downloadedBytes * 100) / totalBytes).toInt().coerceIn(0, 100)
                                emit(ApkDownloadState.Downloading(pct))
                            }
                            read = input.read(buffer)
                        }
                    }
                }
            }

            emit(ApkDownloadState.Verifying)
            val actualSha = verifier.computeFileSha256(apkFile)
            val expectedSha = release.expectedSha256?.trim()?.lowercase()
            if (expectedSha != null && actualSha.lowercase() != expectedSha) {
                apkFile.delete()
                emit(ApkDownloadState.Failed("SHA-256 checksum mismatch. Downloaded APK was rejected."))
                return@flow
            }

            val sigResult = verifier.verifyApkPackageAndSignature(
                context = context,
                apkFile = apkFile,
                expectedPackageName = context.packageName,
                installedCertSha256Set = installedCerts
            )
            if (sigResult.isFailure) {
                apkFile.delete()
                emit(
                    ApkDownloadState.Failed(
                        sigResult.exceptionOrNull()?.message ?: "APK signature verification failed."
                    )
                )
                return@flow
            }

            emit(ApkDownloadState.ReadyToInstall(apkFile, actualSha))
        } catch (e: Exception) {
            runCatching { apkFile.delete() }
            emit(ApkDownloadState.Failed(e.localizedMessage ?: "APK download failed."))
        }
    }.flowOn(Dispatchers.IO)

    fun buildInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    companion object {
        /**
         * Parses user-supplied GitHub URLs or slugs into an (owner, repo) pair.
         * Supports:
         * - "owner/repo"
         * - "https://github.com/owner/repo"
         * - "https://github.com/owner/repo.git"
         * - "https://github.com/owner/repo/releases"
         * - "git@github.com:owner/repo.git"
         */
        fun parseRepoInput(raw: String): Pair<String, String>? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null

            val urlRegex = Regex("""(?:https?://)?(?:www\.)?github\.com[:/]([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+?)(?:\.git)?(?:/.*)?$""", RegexOption.IGNORE_CASE)
            urlRegex.find(trimmed)?.let { match ->
                val owner = match.groupValues[1]
                val repo = match.groupValues[2]
                if (owner.isNotBlank() && repo.isNotBlank()) return owner to repo
            }

            val slugRegex = Regex("""^([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+?)(?:\.git)?$""")
            slugRegex.find(trimmed)?.let { match ->
                val owner = match.groupValues[1]
                val repo = match.groupValues[2]
                if (owner.isNotBlank() && repo.isNotBlank()) return owner to repo
            }
            return null
        }

        fun extractSha256FromNotes(notes: String?): String? {
            if (notes.isNullOrBlank()) return null
            val match = Regex("(?:SHA-?256[:\\s`]+)([a-fA-F0-9]{64})").find(notes)
            return match?.groupValues?.getOrNull(1)?.lowercase()
        }

        fun extractVersionCode(notes: String?, versionName: String): Int {
            val fromNotes = notes?.let {
                Regex("versionCode[:\\s`]+(\\d+)", RegexOption.IGNORE_CASE)
                    .find(it)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }
            if (fromNotes != null) return fromNotes
            val parts = versionName.split(".").mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
            return when (parts.size) {
                3 -> parts[0] * 10000 + parts[1] * 100 + parts[2]
                2 -> parts[0] * 100 + parts[1]
                1 -> parts[0]
                else -> 0
            }
        }

        fun compareSemVer(a: String, b: String): Int {
            val pa = a.removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val pb = b.removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
            val maxLen = maxOf(pa.size, pb.size)
            for (i in 0 until maxLen) {
                val va = pa.getOrElse(i) { 0 }
                val vb = pb.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()

        private fun createDefaultApi(): GitHubReleasesApi {
            val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
            return Retrofit.Builder()
                .baseUrl("https://api.github.com/")
                .client(defaultHttpClient())
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(GitHubReleasesApi::class.java)
        }
    }
}
