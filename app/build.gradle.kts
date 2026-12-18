import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Release signing is read from an untracked file or the environment. Never commit keys or passwords.
val signingFile = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.isFile) file.inputStream().use { load(it) }
}

fun secret(key: String, variable: String): String? = signingFile.getProperty(key) ?: System.getenv(variable)

android {
    namespace = "com.montajpro.studio"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }

    defaultConfig {
        applicationId = "com.montajpro.studio"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 25
        versionName = "0.25.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += listOf("ar", "en")
    }

    // The player detector's native library is large, so each kind of processor gets its own APK:
    // arm64 for phones of recent years, 32-bit arm for old ones, x86_64 for the emulator.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    // Compressed inside the APK, the native libraries make a much smaller download.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    val storePath = secret("storeFile", "MONTAJ_KEYSTORE")
    signingConfigs {
        if (storePath != null) {
            create("release") {
                storeFile = rootProject.file(storePath)
                storePassword = secret("storePassword", "MONTAJ_KEYSTORE_PASSWORD")
                keyAlias = secret("keyAlias", "MONTAJ_KEY_ALIAS")
                keyPassword = secret("keyPassword", "MONTAJ_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Shrinking stays off until the shrunk build has passed the acceptance tests.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    lint {
        abortOnError = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":core-ai"))
    implementation(project(":core-ui"))
    implementation(project(":core-media"))
    implementation(project(":core-rendering"))
    implementation(project(":core-audio"))
    implementation(project(":core-data"))
    implementation(project(":feature-home"))
    implementation(project(":feature-import"))
    implementation(project(":feature-editor"))
    implementation(project(":feature-football"))
    implementation(project(":feature-tactics"))
    implementation(project(":feature-export"))
    implementation(project(":feature-settings"))
    implementation(project(":feature-templates"))
    implementation(project(":feature-quran"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.appcompat)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.navigation.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.viewmodel.compose)
    implementation(libs.hilt.work)
    implementation(libs.work.runtime)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.test.runner)
    androidTestImplementation(libs.test.ext.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}
