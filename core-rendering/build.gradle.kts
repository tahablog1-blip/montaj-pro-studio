plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.montajpro.rendering"
}

dependencies {
    implementation(project(":core"))
    implementation(project(":core-audio"))
    api(libs.media3.common)
    api(libs.media3.exoplayer)
    api(libs.media3.effect)
    api(libs.media3.transformer)
    implementation(libs.coroutines.android)
    implementation(libs.onnxruntime.android)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
}
