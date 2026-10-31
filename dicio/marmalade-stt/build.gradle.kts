plugins {
    alias(libs.plugins.com.android.library)
    alias(libs.plugins.org.jetbrains.kotlin.android)
    alias(libs.plugins.org.jetbrains.kotlin.plugin.compose)
    alias(libs.plugins.com.google.devtools.ksp)
    alias(libs.plugins.com.google.dagger.hilt.android)
}
android {
    namespace = "app.marmalade.stt"
    compileSdk = 36
    defaultConfig {
        minSdk = 28
        ndk { abiFilters += "arm64-v8a" }
        buildConfigField("String", "VERSION_NAME", "\"Iris-test\"")
        buildConfigField("int", "VERSION_CODE", "1")
        buildConfigField("String", "FLAVOR", "\"fdroid\"")
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
    sourceSets {
        getByName("main") {
            res.srcDir("../../marmalade-stt/app/src/main/res")
            assets.srcDir("../../marmalade-stt/app/src/main/assets")
        }
    }
    packaging { resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/LICENSE*", "META-INF/NOTICE*") }
}
dependencies {
    api("androidx.core:core-ktx:1.15.0")
    api("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    api("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    api("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    api("androidx.activity:activity-compose:1.9.3")
    api(platform(libs.compose.bom))
    api("androidx.compose.ui:ui")
    api("androidx.compose.ui:ui-graphics")
    api("androidx.compose.ui:ui-tooling-preview")
    api("androidx.compose.material3:material3")
    api("androidx.compose.material:material-icons-extended")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    api("com.google.dagger:hilt-android:2.57.2")
    ksp("com.google.dagger:hilt-android-compiler:2.57.2")
    api("androidx.datastore:datastore-preferences:1.1.1")
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    api("androidx.navigation:navigation-compose:2.8.5")
    api("androidx.hilt:hilt-navigation-compose:1.2.0")
    api("com.microsoft.onnxruntime:onnxruntime-android:1.28.0")
    api(project(":textproc"))
    api(project(":marmalade-ui"))
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21); freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api") } }

