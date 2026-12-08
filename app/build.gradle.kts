import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

// Auto-config resolver: checks Gradle properties -> Environment variables -> .env -> .git/config -> safe defaults
val localEnvProps = Properties().apply {
  val envFile = rootProject.file(".env")
  if (envFile.exists()) {
    envFile.inputStream().use { load(it) }
  }
}

fun resolveConfig(key: String, defaultValue: String): String {
  val fromProp = (project.findProperty(key) as? String)?.trim()
  if (!fromProp.isNullOrEmpty()) return fromProp
  val fromEnv = System.getenv(key)?.trim()
  if (!fromEnv.isNullOrEmpty()) return fromEnv
  val fromDotEnv = localEnvProps.getProperty(key)?.trim()?.removeSurrounding("\"")
  if (!fromDotEnv.isNullOrEmpty()) return fromDotEnv
  return defaultValue
}

fun detectGitHubRepoPair(): Pair<String, String> {
  // 1. GitHub Actions automatically provides GITHUB_REPOSITORY="owner/repo"
  val ghRepoEnv = System.getenv("GITHUB_REPOSITORY")?.trim()
  if (!ghRepoEnv.isNullOrEmpty() && ghRepoEnv.contains("/")) {
    val parts = ghRepoEnv.split("/", limit = 2)
    if (parts[0].isNotBlank() && parts[1].isNotBlank()) {
      return parts[0].trim() to parts[1].trim()
    }
  }
  // 2. Auto-detect from local .git/config origin remote URL when connected to GitHub
  val gitConfigFile = rootProject.file(".git/config")
  if (gitConfigFile.exists()) {
    val content = runCatching { gitConfigFile.readText() }.getOrDefault("")
    val regex = Regex("""github\.com[:/]([A-Za-z0-9_.\-]+)/([A-Za-z0-9_.\-]+?)(?:\.git)?(?:\s|$)""")
    val match = regex.find(content)
    if (match != null) {
      return match.groupValues[1] to match.groupValues[2]
    }
  }
  return "resumecraft-ai" to "resumecraft-android"
}

val (autoGitHubOwner, autoGitHubRepo) = detectGitHubRepoPair()
val resolvedGitHubOwner = resolveConfig("GITHUB_OWNER", autoGitHubOwner)
val resolvedGitHubRepo = resolveConfig("GITHUB_REPO", autoGitHubRepo)

// Google official AdMob Test IDs (used safely by default & in debug builds)
val testAdMobAppId = "ca-app-pub-3940256099942544~3347511713"
val testAdMobBannerId = "ca-app-pub-3940256099942544/6300978111"
val testAdMobNativeId = "ca-app-pub-3940256099942544/2247696110"
val testAdMobInterstitialId = "ca-app-pub-3940256099942544/1033173712"
val testAdMobRewardedId = "ca-app-pub-3940256099942544/5224354917"

val resolvedAdMobAppId = resolveConfig("ADMOB_APP_ID", testAdMobAppId)
  .takeIf { Regex("""^ca-app-pub-\d{16}~\d{10}$""").matches(it) } ?: testAdMobAppId
val resolvedAdMobBannerId = resolveConfig("ADMOB_BANNER_UNIT_ID", testAdMobBannerId)
  .takeIf { Regex("""^ca-app-pub-\d{16}/\d{10}$""").matches(it) } ?: testAdMobBannerId
val resolvedAdMobNativeId = resolveConfig("ADMOB_NATIVE_UNIT_ID", testAdMobNativeId)
  .takeIf { Regex("""^ca-app-pub-\d{16}/\d{10}$""").matches(it) } ?: testAdMobNativeId
val resolvedAdMobInterstitialId = resolveConfig("ADMOB_INTERSTITIAL_UNIT_ID", testAdMobInterstitialId)
  .takeIf { Regex("""^ca-app-pub-\d{16}/\d{10}$""").matches(it) } ?: testAdMobInterstitialId
val resolvedAdMobRewardedId = resolveConfig("ADMOB_REWARDED_UNIT_ID", testAdMobRewardedId)
  .takeIf { Regex("""^ca-app-pub-\d{16}/\d{10}$""").matches(it) } ?: testAdMobRewardedId
val resolvedAdMobEnabled = resolveConfig("ADMOB_ENABLED", "true").equals("true", ignoreCase = true)

fun String.escapeBuildConfig(): String = replace("\\", "\\\\").replace("\"", "\\\"")

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.resumecraft.qvxrkn"
    minSdk = 24
    targetSdk = 36
    versionCode = resolveConfig("APP_VERSION_CODE", "1").toIntOrNull()?.coerceAtLeast(1) ?: 1
    versionName = resolveConfig("APP_VERSION_NAME", "1.0.0")

    manifestPlaceholders["admobAppId"] = resolvedAdMobAppId

    buildConfigField("String", "GITHUB_OWNER", "\"${resolvedGitHubOwner.escapeBuildConfig()}\"")
    buildConfigField("String", "GITHUB_REPO", "\"${resolvedGitHubRepo.escapeBuildConfig()}\"")
    buildConfigField("String", "ADMOB_APP_ID", "\"${resolvedAdMobAppId.escapeBuildConfig()}\"")
    buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"${resolvedAdMobBannerId.escapeBuildConfig()}\"")
    buildConfigField("String", "ADMOB_NATIVE_UNIT_ID", "\"${resolvedAdMobNativeId.escapeBuildConfig()}\"")
    buildConfigField("String", "ADMOB_INTERSTITIAL_UNIT_ID", "\"${resolvedAdMobInterstitialId.escapeBuildConfig()}\"")
    buildConfigField("String", "ADMOB_REWARDED_UNIT_ID", "\"${resolvedAdMobRewardedId.escapeBuildConfig()}\"")
    buildConfigField("boolean", "ADMOB_ENABLED", resolvedAdMobEnabled.toString())

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Always protect AdMob policy in debug builds by forcing Google's official test IDs
      manifestPlaceholders["admobAppId"] = testAdMobAppId
      buildConfigField("String", "ADMOB_APP_ID", "\"$testAdMobAppId\"")
      buildConfigField("String", "ADMOB_BANNER_UNIT_ID", "\"$testAdMobBannerId\"")
      buildConfigField("String", "ADMOB_NATIVE_UNIT_ID", "\"$testAdMobNativeId\"")
      buildConfigField("String", "ADMOB_INTERSTITIAL_UNIT_ID", "\"$testAdMobInterstitialId\"")
      buildConfigField("String", "ADMOB_REWARDED_UNIT_ID", "\"$testAdMobRewardedId\"")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.play.services.ads)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.androidx.work.testing)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}
