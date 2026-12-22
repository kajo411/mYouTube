import java.io.File
import java.util.Properties

plugins {
    id("com.android.application")
}

val appDisplayName = rootProject.file("app-name.txt")
    .takeIf { it.isFile }
    ?.readText()
    ?.trim()
    ?.replace(Regex("\\s+"), " ")
    ?.take(40)
    ?.takeIf { it.isNotBlank() }
    ?: "mYouTube"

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
    namespace = "com.kajo.myoutube"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kajo.myoutube"
        minSdk = 23
        targetSdk = 34
        versionCode = 2
        versionName = "0.1.0-beta.1"
        manifestPlaceholders["appName"] = appDisplayName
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
        getByName("release") {
            isMinifyEnabled = false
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
    implementation("androidx.webkit:webkit:1.12.1")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.core:core-ktx:1.15.0")
}
