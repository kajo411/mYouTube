import java.io.File
import java.util.Properties

plugins { id("com.android.application") }

val localSigning = Properties().apply {
    val localFile = rootProject.file("keystore.properties")
    if (localFile.exists()) localFile.inputStream().use { load(it) }
}
val releaseStoreFile = System.getenv("SIGNING_KEYSTORE_FILE") ?: localSigning.getProperty("storeFile")
val releaseStorePassword = System.getenv("SIGNING_STORE_PASSWORD") ?: localSigning.getProperty("storePassword")
val releaseKeyAlias = System.getenv("SIGNING_KEY_ALIAS") ?: localSigning.getProperty("keyAlias")
val releaseKeyPassword = System.getenv("SIGNING_KEY_PASSWORD") ?: localSigning.getProperty("keyPassword")

android {
    namespace = "com.kajo.myoutube"
    compileSdk = 37
    compileSdkExtension = 2
    defaultConfig {
        applicationId = "com.kajo.myoutube"
        minSdk = 24
        targetSdk = 34
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 2
        versionName = System.getenv("VERSION_NAME") ?: "0.1.0-beta.1"
    }

    // GeckoView ships native libraries for multiple ABIs. Only package ARM64
    // for the current target device so unused native engines are not shipped.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }
    signingConfigs {
        if (!releaseStoreFile.isNullOrBlank() && !releaseStorePassword.isNullOrBlank() &&
            !releaseKeyAlias.isNullOrBlank() && !releaseKeyPassword.isNullOrBlank()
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
            if (signingConfigs.findByName("release") != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation("org.mozilla.geckoview:geckoview:161.0.20261130185826")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.media:media:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("com.github.QWEA0:liquidglass:v2.0.11")
}
