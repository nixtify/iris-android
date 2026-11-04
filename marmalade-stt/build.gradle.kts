// Marmalade STT engine (Iris port). Engine packages only: no Marmalade UI, IME or recognition service.
// Source: marmalade-stt (see UPSTREAM notes in docs/PORT_PLAN.md). Native code (sherpa-onnx) is built
// from pinned submodules under marmalade-stt/third_party.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

val onnxRuntimeVersion = "1.28.0"

android {
    namespace = "app.marmalade.stt"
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
    api("androidx.datastore:datastore-preferences:1.1.1")
    api(libs.kotlinx.serialization.json)
    api("com.microsoft.onnxruntime:onnxruntime-android:$onnxRuntimeVersion")
}
