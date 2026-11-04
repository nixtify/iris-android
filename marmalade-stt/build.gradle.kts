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

// Native sources (pinned git submodules, see .gitmodules). Override with
// -Piris.marmaladesttThirdParty=/path to build against a checkout kept elsewhere.
val thirdParty: File = (project.findProperty("iris.marmaladesttThirdParty") as String?)?.let(::File)
    ?: file("third_party")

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

    defaultConfig {
        externalNativeBuild {
            cmake {
                val prefixMapRoot = rootProject.layout.projectDirectory.asFile.absolutePath
                cFlags += listOf("-ffile-prefix-map=$prefixMapRoot=.")
                cppFlags += listOf("-ffile-prefix-map=$prefixMapRoot=.")
                arguments += listOf(
                    "-DTHIRD_PARTY_DIR=${thirdParty.absolutePath}",
                    "-DORT_DIR=${layout.buildDirectory.dir("onnxruntime").get().asFile.absolutePath}",
                    "-DANDROID_STL=c++_static",
                    "-DCMAKE_BUILD_TYPE=Release",
                    "-DCMAKE_SHARED_LINKER_FLAGS=-Wl,-z,max-page-size=16384 -Wl,--build-id=none",
                )
                targets += listOf("sherpa-onnx-jni", "marmalade-cpu")
            }
        }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    ndkVersion = "26.3.11579264"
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

// ONNX Runtime headers and libonnxruntime.so come from the Maven AAR; unpack them for CMake (ORT_DIR).
val onnxRuntimeAar: Configuration by configurations.creating
dependencies { add(onnxRuntimeAar.name, "com.microsoft.onnxruntime:onnxruntime-android:$onnxRuntimeVersion@aar") }
val unpackOnnxRuntime = tasks.register<Copy>("unpackOnnxRuntime") {
    from({ zipTree(onnxRuntimeAar.singleFile) }) { include("headers/**", "jni/*/libonnxruntime.so") }
    into(layout.buildDirectory.dir("onnxruntime"))
}
tasks.configureEach { if (name.startsWith("configureCMake") || name.startsWith("buildCMake")) dependsOn(unpackOnnxRuntime) }
