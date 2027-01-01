import com.android.build.api.variant.FilterConfiguration
import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

fun propOrEnv(name: String, defaultValue: String): String {
    val fromProp = project.findProperty(name)?.toString()?.trim()
    if (!fromProp.isNullOrEmpty()) return fromProp
    val fromEnv = System.getenv(name)?.trim()
    if (!fromEnv.isNullOrEmpty()) return fromEnv
    return defaultValue
}

val appDisplayName = propOrEnv("APP_NAME", "TeleTube")
val appId = propOrEnv("APP_ID", "com.teletube.app")
val baseVersionCode = propOrEnv("VERSION_CODE", "30").toIntOrNull()?.coerceAtLeast(1) ?: 30
val appVersionName = propOrEnv("VERSION_NAME", "3.0.0")
val updateManifestUrl = propOrEnv("UPDATE_MANIFEST_URL", "")
val distributionBaseUrl = propOrEnv("DISTRIBUTION_BASE_URL", "")
val telegramApiId = propOrEnv("TELEGRAM_API_ID", "0").toIntOrNull()?.coerceAtLeast(0) ?: 0
val telegramApiHash = propOrEnv("TELEGRAM_API_HASH", "")

val keystoreProperties = Properties().apply {
    val localKeystoreFile = rootProject.file("keystore.properties")
    if (localKeystoreFile.exists()) {
        FileInputStream(localKeystoreFile).use { load(it) }
    }
}

val releaseStorePath = System.getenv("KEYSTORE_FILE")
    ?: keystoreProperties.getProperty("storeFile")
val releaseStorePassword = System.getenv("KEYSTORE_PASSWORD")
    ?: keystoreProperties.getProperty("storePassword")
val releaseKeyAlias = System.getenv("KEY_ALIAS")
    ?: keystoreProperties.getProperty("keyAlias")
val releaseKeyPassword = System.getenv("KEY_PASSWORD")
    ?: keystoreProperties.getProperty("keyPassword")
val hasReleaseSigning = !releaseStorePath.isNullOrBlank() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    file(releaseStorePath).exists()
val allowDebugSigningFallback = propOrEnv("ALLOW_DEBUG_SIGNING", "false").equals("true", ignoreCase = true)

fun escapeBuildConfig(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.teletube.app"
    compileSdk = 35

    defaultConfig {
        applicationId = appId
        minSdk = 26
        targetSdk = 35
        versionCode = baseVersionCode
        versionName = appVersionName

        resValue("string", "app_name", appDisplayName)
        buildConfigField("String", "APP_DISPLAY_NAME", "\"${escapeBuildConfig(appDisplayName)}\"")
        buildConfigField("int", "BASE_VERSION_CODE", "$baseVersionCode")
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"${escapeBuildConfig(updateManifestUrl)}\"")
        buildConfigField("String", "DISTRIBUTION_BASE_URL", "\"${escapeBuildConfig(distributionBaseUrl)}\"")
        buildConfigField("int", "TELEGRAM_API_ID", "$telegramApiId")
        buildConfigField("String", "TELEGRAM_API_HASH", "\"${escapeBuildConfig(telegramApiHash)}\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStorePath!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = when {
                hasReleaseSigning -> signingConfigs.getByName("release")
                allowDebugSigningFallback -> signingConfigs.getByName("debug")
                else -> null
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

val abiVersionOffsets = mapOf(
    "armeabi-v7a" to 1,
    "arm64-v8a" to 2,
    "x86" to 3,
    "x86_64" to 4
)

base {
    val safeName = appDisplayName.replace(Regex("[^A-Za-z0-9._-]"), "")
    archivesName.set("${safeName}-v${appVersionName}")
}

androidComponents {
    onVariants(selector().all()) { variant ->
        variant.outputs.forEach { output ->
            val abiName = output.filters
                .find { it.filterType == FilterConfiguration.FilterType.ABI }
                ?.identifier
            val offset = if (abiName != null) abiVersionOffsets[abiName] ?: 0 else 0
            output.versionCode.set(baseVersionCode * 10 + offset)
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil.compose)

    // Built-in Media3 ExoPlayer & background playback session
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.ui)

    // Encrypted storage for TDLib database key & local metadata
    implementation(libs.androidx.security.crypto)

    // Prebuilt multi-ABI TDLib (MTProto phone + OTP login, search, streaming, 2 GB files)
    implementation(libs.tdlib.core)
    implementation(libs.tdlib.ktx)

    // On-device extraction, conversion, and accelerated download engine
    implementation(libs.youtubedl.library)
    implementation(libs.youtubedl.ffmpeg)
    implementation(libs.youtubedl.aria2c)
}
