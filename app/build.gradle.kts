import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
}

val localSigning = Properties().apply {
    val localFile = rootProject.file("keystore.properties")
    if (localFile.exists()) {
        localFile.inputStream().use { load(it) }
    }
}

val releaseStoreFile = System.getenv("SIGNING_KEYSTORE_FILE")
    ?: localSigning.getProperty("storeFile")
val releaseStorePassword = System.getenv("SIGNING_STORE_PASSWORD")
    ?: localSigning.getProperty("storePassword")
val releaseKeyAlias = System.getenv("SIGNING_KEY_ALIAS")
    ?: localSigning.getProperty("keyAlias")
val releaseKeyPassword = System.getenv("SIGNING_KEY_PASSWORD")
    ?: localSigning.getProperty("keyPassword")

android {
    namespace = "app.myoutube"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.myoutube"
        minSdk = 35
        targetSdk = 34
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 2
        versionName = System.getenv("VERSION_NAME") ?: "0.1.0-beta.1"
    }

    signingConfigs {
        if (!releaseStoreFile.isNullOrBlank() &&
            !releaseStorePassword.isNullOrBlank() &&
            !releaseKeyAlias.isNullOrBlank() &&
            !releaseKeyPassword.isNullOrBlank()
        ) {
            create("release") {
                storeFile = File(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            // Beta artifacts may use the debug signing key when release signing is unavailable.
            // Keep these user-facing test APKs optimized as well.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (signingConfigs.findByName("release") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // LibreTube-compatible stream extraction and native Media3 playback.
    implementation("com.github.libre-tube:NewPipeExtractor:894ae97")
    implementation("com.squareup.okhttp3:okhttp:5.3.2")
    implementation("androidx.media3:media3-exoplayer:1.9.2")
    implementation("androidx.media3:media3-exoplayer-dash:1.9.2")
    implementation("androidx.media3:media3-exoplayer-hls:1.9.2")
    implementation("androidx.media3:media3-session:1.9.2")
    implementation("androidx.media3:media3-ui:1.9.2")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.media:media:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
