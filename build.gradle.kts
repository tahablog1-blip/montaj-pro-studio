import com.android.build.api.dsl.LibraryExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}

val sdkCompile = libs.versions.compileSdk.get().toInt()
val sdkCompileMinor = libs.versions.compileSdkMinor.get().toInt()
val sdkMin = libs.versions.minSdk.get().toInt()

// Shared settings for every Android library module.
subprojects {
    pluginManager.withPlugin("com.android.library") {
        extensions.configure<LibraryExtension> {
            compileSdk {
                version = release(sdkCompile) { minorApiLevel = sdkCompileMinor }
            }
            defaultConfig {
                minSdk = sdkMin
                testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            }
            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            lint {
                // Media3 editing APIs are opted into explicitly per file.
                abortOnError = true
            }
        }
    }
}
