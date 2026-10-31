// No plugin versions here: the standalone root build.gradle.kts declares
// them, and an app that includes this module supplies its own.
plugins {
    alias(libs.plugins.com.android.library)
    alias(libs.plugins.org.jetbrains.kotlin.android)
    alias(libs.plugins.org.jetbrains.kotlin.plugin.compose)
}

android {
    namespace = "app.marmalade.ui"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    // The versions marmalade-tts-android 1.3.0 ships with.
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")
}

android.sourceSets.getByName("main").java.srcDir("../../marmalade-stt/third_party/marmalade-ui-android/marmalade-ui/src/main/java")
android.sourceSets.getByName("main").res.srcDir("../../marmalade-stt/third_party/marmalade-ui-android/marmalade-ui/src/main/res")

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17); freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api") } }
