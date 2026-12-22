plugins {
    id("com.android.application")
}

android {
    namespace = "com.kajo.myoutube"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kajo.myoutube"
        minSdk = 23
        targetSdk = 35
        versionCode = 2
        versionName = "0.1.0-beta.1"
    }

    signingConfigs {
        val releaseStoreFile = System.getenv("SIGNING_KEYSTORE_FILE")
        val releaseStorePassword = System.getenv("SIGNING_STORE_PASSWORD")
        val releaseKeyAlias = System.getenv("SIGNING_KEY_ALIAS")
        val releaseKeyPassword = System.getenv("SIGNING_KEY_PASSWORD")

        if (!releaseStoreFile.isNullOrBlank() &&
            !releaseStorePassword.isNullOrBlank() &&
            !releaseKeyAlias.isNullOrBlank() &&
            !releaseKeyPassword.isNullOrBlank()
        ) {
            create("release") {
                storeFile = file(releaseStoreFile)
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
