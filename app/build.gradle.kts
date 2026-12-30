import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Locale
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  // Unused while Room/Moshi KSP processors are commented out; avoids double-compiling Kotlin on every build.
  // alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

fun resolveBuildSecret(name: String): String? {
  fun clean(raw: String?): String? {
    val v = raw?.trim()?.trim('"', '\'')?.trim().orEmpty()
    if (v.isBlank()) return null
    if (v.startsWith("YOUR_", ignoreCase = true) ||
      v.startsWith("PASTE_", ignoreCase = true) ||
      v.equals("null", ignoreCase = true)
    ) return null
    return v
  }
  clean(System.getenv(name))?.let { return it }
  clean(project.findProperty(name)?.toString())?.let { return it }
  val dotEnvFile = rootProject.file(".env")
  if (dotEnvFile.exists()) {
    dotEnvFile.useLines { lines ->
      for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
        val eqIdx = trimmed.indexOf('=')
        if (eqIdx <= 0) continue
        if (trimmed.substring(0, eqIdx).trim() == name) {
          clean(trimmed.substring(eqIdx + 1))?.let { return it }
        }
      }
    }
  }
  return null
}

val versionPropertiesFile = rootProject.file("version.properties")
require(versionPropertiesFile.isFile) { "Missing version.properties at ${versionPropertiesFile.absolutePath}" }
val appVersions = Properties().apply {
  versionPropertiesFile.inputStream().use { load(it) }
}
val appVersionCode = appVersions.getProperty("VERSION_CODE")?.trim()?.toIntOrNull()
  ?: error("VERSION_CODE must be an integer in version.properties")
val appVersionName = appVersions.getProperty("VERSION_NAME")?.trim()?.takeIf { it.isNotEmpty() }
  ?: error("VERSION_NAME must be set in version.properties")
val updatePageUrl = resolveBuildSecret("UPDATE_PAGE_URL")
  ?: System.getenv("GITHUB_REPOSITORY")?.let { repository ->
    val owner = repository.substringBefore('/')
    val name = repository.substringAfter('/', "")
    if (owner.isNotBlank() && name.isNotBlank()) "https://${owner}.github.io/${name}/" else ""
  }.orEmpty()
val escapedUpdatePageUrl = updatePageUrl.replace("\\", "\\\\").replace("\"", "\\\"")

val includeEmulatorAbis = project.findProperty("includeEmulatorAbis")
  ?.toString()?.toBooleanStrictOrNull() ?: false
val enableAbiSplits = project.findProperty("enableAbiSplits")
  ?.toString()?.toBooleanStrictOrNull() ?: false

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.morganchat.kmpzqx"
    minSdk = 26
    targetSdk = 36
    versionCode = appVersionCode
    versionName = appVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    if (!enableAbiSplits) {
      ndk {
        abiFilters += if (includeEmulatorAbis) {
          listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        } else {
          listOf("arm64-v8a", "armeabi-v7a")
        }
      }
    }
    buildConfigField("boolean", "FIREBASE_STORAGE_AUTH", (resolveBuildSecret("FIREBASE_STORAGE_AUTH") == "true").toString())
    buildConfigField("String", "UPDATE_PAGE_URL", "\"$escapedUpdatePageUrl\"")
    buildConfigField(
      "String",
      "PUSH_DISPATCH_URL",
      "\"${(resolveBuildSecret("PUSH_DISPATCH_URL") ?: "https://tjzgdzsasqrqukgmacho.supabase.co/functions/v1/send-push").replace("\\", "\\\\").replace("\"", "\\\"")}\""
    )
  }

  androidResources {
    localeFilters += listOf("en")
  }

  if (enableAbiSplits) {
    splits {
      abi {
        isEnable = true
        reset()
        include("arm64-v8a", "armeabi-v7a")
        // Disabled: AGP's universal split ignores include() and bundles x86/x86_64 (~150 MB).
        isUniversalApk = false
      }
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val permanentKeystore = rootProject.file("app/release.keystore")
      storeFile = if (permanentKeystore.exists()) permanentKeystore else rootProject.file("my-upload-key.jks")
      storePassword = resolveBuildSecret("KEYSTORE_PASSWORD") ?: resolveBuildSecret("STORE_PASSWORD")
      keyAlias = resolveBuildSecret("KEY_ALIAS") ?: "upload"
      keyPassword = resolveBuildSecret("KEY_PASSWORD")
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
      isMinifyEnabled = true
      isShrinkResources = true
      isDebuggable = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      isMinifyEnabled = false
      isShrinkResources = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      if (rootProject.file("debug.keystore").exists()) signingConfig = signingConfigs.getByName("debugConfig")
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
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.systemProperty(
            "robolectric.dependency.repo.url",
            "https://maven-central.storage-download.googleapis.com/maven2/"
        )
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  packaging {
    jniLibs {
      // Keep uncompressed 16 KB page-size compatible packaging for Android 15+ devices.
      useLegacyPackaging = false
      // Guard-exclude optional Agora extensions unused by Morgan (core RTC/codec/ffmpeg libs are retained).
      excludes += setOf(
        "**/libagora_ai_denoise_extension.so",
        "**/libagora_ai_echo_cancellation_extension.so",
        "**/libagora_audio_beauty_extension.so",
        "**/libagora_spatial_audio_extension.so",
        "**/libagora_segmentation_extension.so",
        "**/libagora_face_detection_extension.so",
        "**/libagora_face_capture_extension.so",
        "**/libagora_clear_vision_extension.so",
        "**/libagora_super_resolution_extension.so",
        "**/libagora_content_inspect_extension.so",
        "**/libagora_video_quality_analyzer_extension.so",
        "**/libagora_screen_capture_extension.so",
        "**/libagora_pvc_extension.so",
        "**/libagora_lip_sync_extension.so"
      )
    }
    resources {
      excludes += setOf(
        "**/*.proto",
        "META-INF/*.version",
        "META-INF/proguard/**",
        "META-INF/LICENSE*",
        "META-INF/NOTICE*",
        "META-INF/AL2.0",
        "META-INF/LGPL2.1",
        "DebugProbesKt.bin",
        "kotlin-tooling-metadata.json"
      )
    }
  }
}

composeCompiler {
  stabilityConfigurationFiles.add(project.layout.projectDirectory.file("compose_stability.conf"))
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
  implementation(libs.androidx.camera.camera2)
  implementation(libs.androidx.camera.core)
  implementation(libs.androidx.camera.lifecycle)
  implementation(libs.androidx.camera.video)
  implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation("androidx.core:core-splashscreen:1.0.1")
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation("androidx.lifecycle:lifecycle-process:2.8.7")
  implementation("androidx.profileinstaller:profileinstaller:1.4.1")
  // implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.coil.gif)
  implementation("io.coil-kt:coil-video:2.7.0")
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.database)
  implementation("com.google.firebase:firebase-messaging")
  implementation("androidx.work:work-runtime-ktx:2.9.1")
  implementation("androidx.media3:media3-exoplayer:1.4.1")
  implementation("androidx.media3:media3-ui:1.4.1")
  implementation("androidx.exifinterface:exifinterface:1.3.7")
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.play.services.auth)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation("io.agora.rtc:full-rtc-basic:4.7.1")
  implementation("io.github.cvb941:kchesslib:1.0.5")
  implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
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
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

val maxRepoApkBytes = 90L * 1024L * 1024L

tasks.register("syncRepoApk") {
  group = "distribution"
  description = "Copies the shrunk release APK to releases/morgan-latest.apk (enforces 90 MB GitHub safety limit)."
  mustRunAfter("assembleRelease")
  doLast {
    val releaseDir = layout.buildDirectory.dir("outputs/apk/release").get().asFile
    val candidates = listOf(
      releaseDir.resolve("app-arm64-v8a-release.apk"),
      releaseDir.resolve("app-release.apk")
    )
    val sourceApk = candidates.firstOrNull { it.isFile }
      ?: error("No shrunk release APK found in ${releaseDir.absolutePath}. Run :app:assembleRelease first.")
    val sizeBytes = sourceApk.length()
    val sizeMb = String.format(Locale.US, "%.2f", sizeBytes / (1024.0 * 1024.0))
    if (sizeBytes > maxRepoApkBytes) {
      error(
        "Refusing to copy ${sourceApk.name} ($sizeMb MB) to releases/morgan-latest.apk: " +
          "exceeds 90.00 MB guardrail (GitHub hard limit is 100 MB). Use -PenableAbiSplits=true or publish via GitHub Releases."
      )
    }
    val targetApk = rootProject.layout.projectDirectory.file("releases/morgan-latest.apk").asFile
    targetApk.parentFile.mkdirs()
    sourceApk.copyTo(targetApk, overwrite = true)
    logger.lifecycle("Synced ${sourceApk.name} ($sizeMb MB) -> releases/morgan-latest.apk")
  }
}
