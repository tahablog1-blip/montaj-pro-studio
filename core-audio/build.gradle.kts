plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.montajpro.audio"
}

dependencies {
    implementation(project(":core"))
    api(libs.media3.common)
    implementation(libs.coroutines.android)
}
