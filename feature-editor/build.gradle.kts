plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.montajpro.feature.editor"
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(project(":core"))
    implementation(project(":core-ui"))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.hilt.viewmodel.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.coroutines.android)
    implementation(project(":core-media"))
    implementation(project(":core-audio"))
    implementation(project(":core-ai"))
    implementation(project(":core-rendering"))
    implementation(project(":feature-timeline"))
    implementation(project(":feature-text"))
    implementation(project(":feature-effects"))
    implementation(project(":feature-football"))
    implementation(project(":feature-audio"))
    implementation(project(":feature-import"))
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.video)
    implementation(libs.camera.view)
}
