// Marmalade TTS engine (Iris port). Engine packages only: no Marmalade UI. The baked-in "seed" voice
// (50 MB) is NOT shipped; voices are downloaded. Native code (espeak-ng) is built from the pinned
// submodule under marmalade-tts/third_party.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

val onnxRuntimeVersion = "1.28.0"

android {
    namespace = "app.marmalade.tts"
    compileSdk = 37
    defaultConfig {
        minSdk = 28
        ndk { abiFilters += "arm64-v8a" }
        buildConfigField("String", "VERSION_NAME", "\"Iris\"")
        buildConfigField("int", "VERSION_CODE", "1")
        buildConfigField("String", "FLAVOR", "\"iris\"")
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    packaging {
        resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21) } }

dependencies {
    api(libs.androidx.core.ktx)
    api(libs.androidx.lifecycle.runtime.ktx)
    api("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    api(libs.hilt.android)
    ksp(libs.hilt.compiler)
    api(libs.androidx.room.runtime)
    api(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    api("androidx.datastore:datastore-preferences:1.1.1")
    api(libs.kotlinx.serialization.json)
    api("com.microsoft.onnxruntime:onnxruntime-android:$onnxRuntimeVersion")
    api("androidx.media:media:1.7.0")
    api("org.apache.commons:commons-compress:1.27.1")
}
