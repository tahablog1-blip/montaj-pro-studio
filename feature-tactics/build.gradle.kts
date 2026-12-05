plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.montajpro.feature.tactics"
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.hilt.viewmodel.compose)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.coroutines.android)
    implementation(libs.media3.common)
    implementation(libs.media3.transformer)
    implementation(project(":core"))
    implementation(project(":core-ai"))
    implementation(project(":core-ui"))
    implementation(project(":core-media"))
    implementation(project(":core-rendering"))
    // The preview player, its surface and the ordered saving are the editor's own.
    implementation(project(":feature-editor"))
}
