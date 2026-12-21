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

// One KSP task at a time. With several running together, a module has come out with no generated
// code and no error, which shows only when one of its screens is opened. tools/check_generated.py
// catches it if it happens all the same.
abstract class OneAtATime : BuildService<BuildServiceParameters.None>

val kspTurn = gradle.sharedServices.registerIfAbsent("kspTurn", OneAtATime::class.java) {
    maxParallelUsages.set(1)
}
subprojects {
    tasks.configureEach {
        if (name.startsWith("ksp") && name.endsWith("Kotlin")) usesService(kspTurn)
    }
}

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
