@file:Suppress("UnstableApiUsage")

import com.android.build.api.artifact.ArtifactTransformationRequest
import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.BuiltArtifactsLoader
import com.android.build.api.variant.FilterConfiguration
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.FileInputStream
import java.util.Properties
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.dagger.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

// Map unique integers to each architecture for dynamic version codes
val abiCodes = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2, "x86" to 3, "x86_64" to 4)
// Optional targeted local build; default distribution outputs stay unchanged.
val irisBuildAbis = providers.gradleProperty("iris.abis").orNull?.split(',')?.map { it.trim() }?.distinct()?.sorted()?.also { requested ->
    require(requested.isNotEmpty() && requested.all { it in abiCodes }) { "Unsupported iris.abis value" }
}
// The ABIs of this build: the APKs, the core's library and the check of both.
val apkAbis = irisBuildAbis ?: abiCodes.keys.sorted()

abstract class RenameApksTask : DefaultTask() {
    @get:InputDirectory
    abstract val inputApkFolder: DirectoryProperty

    @get:OutputDirectory
    abstract val outputApkFolder: DirectoryProperty

    @get:Input
    abstract val appName: Property<String>

    @get:Input
    abstract val flavorSuffix: Property<String>

    @get:Input
    abstract val buildTypeName: Property<String>

    @get:Input
    abstract val fallbackVersionName: Property<String>

    @get:Internal
    abstract val apkTransformationRequest: Property<ArtifactTransformationRequest<RenameApksTask>>

    @TaskAction
    fun renameApks() {
        apkTransformationRequest.get().submit(this) { builtArtifact ->
            val sourceFile = builtArtifact.path.toFile()
            val abi =
                builtArtifact.filters
                    .firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }
                    ?.identifier ?: "universal"
            val versionName = builtArtifact.versionName ?: fallbackVersionName.get()
            val renamedFileName =
                "${appName.get()}${flavorSuffix.get()}-v${versionName}-${abi}-${buildTypeName.get()}.apk"
            val outputFile = outputApkFolder.file(renamedFileName).get().asFile
            sourceFile.copyTo(outputFile, overwrite = true)
            outputFile
        }
    }
}

/**
 * Every APK must carry two native libraries, and neither is missed before the app runs: the Rust core (libiris_ffi.so), and ONNX Runtime
 * (libonnxruntime.so), which the core's Brain loads by itself and nothing else in the app uses. It must have them for exactly the ABIs it
 * is built for: Android picks the ABI by the folders of the APK, so one that only a dependency brings gives a device an app without a core.
 */
abstract class VerifyNativeLibrariesTask : DefaultTask() {
    @get:InputDirectory
    abstract val apkFolder: DirectoryProperty

    @get:Internal
    abstract val artifactsLoader: Property<BuiltArtifactsLoader>

    /** The ABIs of this build: one APK each, and the universal APK has them all. */
    @get:Input
    abstract val abis: ListProperty<String>

    /** What the phone or emulator can run, when Android Studio builds for it: only the APK it takes is there then. Empty otherwise. */
    @get:Input
    abstract val deviceAbis: ListProperty<String>

    @get:OutputFile
    abstract val stamp: RegularFileProperty

    @TaskAction
    fun verify() {
        val apks = artifactsLoader.get().load(apkFolder.get())?.elements.orEmpty().associate { apk ->
            File(apk.outputFile) to apk.filters.firstOrNull { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
        }
        val built = apks.values.filterNotNull().toSet()
        val device = deviceAbis.get()
        val without = if (device.isEmpty()) abis.get() - built else device.takeIf { null !in apks.values && it.none(built::contains) }.orEmpty()
        check(without.isEmpty()) { "No APK for ${without.joinToString()} in ${apkFolder.get().asFile}" }
        val report = apks.entries.sortedBy { it.key.name }.map { (apk, abi) ->
            val wanted = (if (abi == null) abis.get() else listOf(abi)).toSet()
            ZipFile(apk).use { zip ->
                val found = zip.entries().asSequence().map { it.name }.filter { it.startsWith("lib/") && it.endsWith(".so") }.map { it.split('/')[1] }.toSet()
                val foreign = found - wanted
                check(foreign.isEmpty()) { "${apk.name} has libraries for ${foreign.sorted().joinToString()}, which the core is not built for: leave them out in packaging.jniLibs." }
                val missing = wanted.sorted().flatMap { a -> LIBRARIES.map { "lib/$a/$it" } }.filter { zip.getEntry(it) == null }
                check(missing.isEmpty()) { "${apk.name} lacks ${missing.joinToString()}: the core or its Brain cannot load. libiris_ffi.so comes from the irisCore task, libonnxruntime.so from the onnxruntime-android dependency." }
                "${apk.name}: ${LIBRARIES.joinToString(" and ")} for ${wanted.sorted().joinToString()}"
            }
        }
        stamp.get().asFile.writeText(report.joinToString("\n"))
    }

    private companion object { val LIBRARIES = listOf("libiris_ffi.so", "libonnxruntime.so") }
}

android {
    namespace = "com.anisync.android"
    ndkVersion = "26.3.11579264" // same NDK as the speech modules, so native libs get stripped
    compileSdk = 37

    defaultConfig {
        applicationId = "app.iris"
        minSdk = 28
        targetSdk = 37
        versionCode = 130
        versionName = "1.3.0"
        // Filen fork: one running number per delivered APK (bumped by hand), shown in the exported conversation log.
        buildConfigField("String", "BUILD_NUMBER", "\"${file("build-number.txt").readText().trim()}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        resValue("string", "app_name", "Iris")
    }

    // Strip AGP-injected dependency-metadata signing block so F-Droid's
    // Binaries reproducibility check accepts the upstream-signed APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // Split configuration to create a separate APK for each ABI
    splits {
        abi {
            isEnable = true
            reset()
            include(*apkAbis.toTypedArray())
            isUniversalApk =
                irisBuildAbis == null // Full distributions also include a universal APK.
        }
    }

    // Automatically handle Version Code math for ABI splits
    androidComponents {
        onVariants { variant ->
            variant.outputs.forEach { output ->
                val abiFilter =
                    output.filters.find { it.filterType == FilterConfiguration.FilterType.ABI }?.identifier
                val baseAbiCode = abiCodes[abiFilter]
                if (baseAbiCode != null) {
                    // E.g., if versionCode is 1, arm64 (2) becomes 12.
                    // This ensures the device always prefers the optimized split over the universal APK.
                    output.versionCode.set((output.versionCode.get() ?: 0) * 10 + baseAbiCode)
                }
            }

            val channelFlavor = variant.productFlavors.firstOrNull { it.first == "channel" }?.second
            val flavorSuffixValue =
                channelFlavor
                    ?.takeIf { it != "stable" }
                    ?.let { "-$it" }
                    ?: ""
            val versionNameFallback = variant.outputs.firstOrNull()?.versionName?.orNull ?: "unknown"
            val variantNameTitle =
                variant.name.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }

            val renameApksTask = tasks.register<RenameApksTask>("rename${variantNameTitle}Apks") {
                appName.set("Iris")
                flavorSuffix.set(flavorSuffixValue)
                buildTypeName.set(variant.buildType)
                fallbackVersionName.set(versionNameFallback)
            }

            val renameRequest =
                variant.artifacts
                    .use(renameApksTask)
                    .wiredWithDirectories(
                        RenameApksTask::inputApkFolder,
                        RenameApksTask::outputApkFolder,
                    ).toTransformMany(SingleArtifact.APK)

            renameApksTask.configure {
                apkTransformationRequest.set(renameRequest)
            }

            val nativeLibrariesCheck = tasks.register<VerifyNativeLibrariesTask>("verify${variantNameTitle}NativeLibraries") {
                apkFolder.set(variant.artifacts.get(SingleArtifact.APK))
                artifactsLoader.set(variant.artifacts.getBuiltArtifactsLoader())
                abis.set(apkAbis)
                deviceAbis.set(providers.gradleProperty("android.injected.build.abi").map { given -> given.split(',').map { it.trim() }.filter { it.isNotEmpty() } }.orElse(emptyList()))
                stamp.set(layout.buildDirectory.file("intermediates/native-libraries-check/${variant.name}.txt"))
            }
            tasks.matching { it.name == "assemble$variantNameTitle" }.configureEach { dependsOn(nativeLibrariesCheck) }
        }
    }

    signingConfigs {
        create("release") {
            val keystorePropertiesFile = rootProject.file("keystore.properties")
            if (keystorePropertiesFile.exists()) {
                val keystoreProperties = Properties()
                keystoreProperties.load(FileInputStream(keystorePropertiesFile))
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            } else {
                storeFile = file(System.getenv("KEYSTORE_FILE") ?: "release.keystore")
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("Boolean", "IS_DEBUG_BUILD", "false")
            buildConfigField("Boolean", "FULL_LOGS", "false")
            signingConfig = signingConfigs.getByName("release")
            vcsInfo { include = false }
        }
        // "Performance + full logs": optimised like a release build (R8, resource shrinking, not
        // debuggable, so Compose runs at release speed) with every Iris log line switched on. This is the
        // build for testing on a device. With the release key at hand (CI previews) it is signed with it, so
        // previews and releases update each other; locally it falls back to the debug key.
        create("perf") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            isDebuggable = false
            signingConfig = signingConfigs.getByName(if (System.getenv("KEY_ALIAS").isNullOrBlank()) "debug" else "release")
            buildConfigField("Boolean", "IS_DEBUG_BUILD", "true")
            buildConfigField("Boolean", "FULL_LOGS", "true")
            versionNameSuffix = "-perf"
            resValue("string", "app_name", "Iris")
        }
        // Installs beside Stable with its own UID, data, providers and component settings.
        create("v2beta") {
            initWith(getByName("perf"))
            matchingFallbacks += listOf("release")
            applicationIdSuffix = ".v2beta"
            versionNameSuffix = "-v2beta"
            resValue("string", "app_name", "Iris V2 Beta")
        }
        debug {
            versionNameSuffix = "-debug"
            isDebuggable = true
            buildConfigField("Boolean", "FULL_LOGS", "true")
            resValue("string", "app_name", "Iris Debug")
            if (providers.gradleProperty("iris.uiInspection").orNull == "true") {
                applicationIdSuffix = ".uiinspection"
                versionNameSuffix = "-uiinspection"
                resValue("string", "app_name", "Iris UI Preview")
            }
            buildConfigField("Boolean", "IS_DEBUG_BUILD", "true")
        }
    }

    // Set up Product Flavors
    flavorDimensions += "channel"

    productFlavors {
        create("stable") {
            dimension = "channel"
            isDefault = true
        }

        create("preview") {
            dimension = "channel"
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            // This renames the app on the phone's home screen so you can tell them apart!
            resValue("string", "app_name", "Iris Preview")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // The UI tests leave memory behind outside the heap, about 350 MB per class and up to 2 GB, which no collection frees. In a
        // single process that passed 4.7 GB within six minutes. A new one begins after this many classes.
        unitTests.all { it.forkEvery = 8 }
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // JNA brings ABIs Android no longer has. The universal APK would carry them, without the core and without ONNX Runtime.
        jniLibs {
            excludes += listOf("lib/armeabi/**", "lib/mips/**", "lib/mips64/**")
        }
    }

    lint {
        // Weblate owns the translated locales and they land incomplete by design, so a string
        // missing from one of them is never a defect in this repo.
        disable += "MissingTranslation"
        // Every layout here is a RemoteViews widget, and RemoteViews inflates a plain ImageView.
        // app:tint would resolve to nothing, so android:tint is the only one that paints.
        disable += "UseAppTint"
    }

    // Ships the exported Room schemas into the androidTest APK. Without them MigrationTestHelper
    // fails on FileNotFoundException before it ever reaches a migration, which is why the migration
    // tests have never actually guarded anything. They matter here more than in most projects,
    // because DatabaseModule still builds with fallbackToDestructiveMigration, so a missing
    // migration wipes user data instead of crashing.
}

tasks.withType<Test>().configureEach {
    // Every JVM test can reach the Rust core (the language readers and the network live there): its desktop library, built by
    // core/build-android.sh, and ONNX Runtime for the network.
    systemProperty("jna.library.path", rootProject.file("core/target/debug").absolutePath)
    dependsOn("ortHostLib")
    systemProperty("iris.ortLib", layout.buildDirectory.file("ort-host/libonnxruntime.so").get().asFile.absolutePath)
    if (providers.gradleProperty("iris.uiTests").orNull == "true") {
        // Every JUnit 4 test, which is every test that needs Android; the Kotest ones run without this property. There is no list of
        // names on purpose: a class that was missing in it would run nowhere.
        useJUnit()
        systemProperty("iris.screenshotDir", layout.buildDirectory.dir("reports/ui").get().asFile.absolutePath); System.getProperty("iris.only")?.let { systemProperty("iris.only", it) }
        // One way to draw for all tests. Each way has its own copy of the app's classes, and the Rust core calls back into the copy that was
        // loaded last: with two of them in a process, tests of the one would answer the core of the other.
        systemProperty("robolectric.graphicsMode", "NATIVE")
        systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
        // Preserve the developer environment's proxy and CA configuration in the test worker.
        listOf("http.proxyHost", "http.proxyPort", "https.proxyHost", "https.proxyPort", "http.nonProxyHosts", "javax.net.ssl.trustStore").forEach { name ->
            System.getProperty(name)?.let { systemProperty(name, it) }
        }
    } else useJUnitPlatform()
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}



dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.hilt.android)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.runtime)
    implementation(libs.androidx.compose.material3)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.material3.adaptive.navigation.suite)
    implementation(libs.androidx.material3.adaptive)
    implementation(libs.androidx.material3.adaptive.layout)
    implementation(libs.androidx.material3.adaptive.navigation)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.svg)
    implementation(libs.coil.network.okhttp)
    implementation(libs.materialkolor)
    implementation(libs.jsoup)
    implementation(libs.jetbrains.markdown)
    implementation(libs.kotlinx.coroutines.android)
    // The Iris Brain runs on ONNX Runtime: the core loads libonnxruntime.so from this AAR (checked by verify<Variant>NativeLibraries).
    // Speech recognition and voice output are NOT part of this app: the system's or another app's services, chosen in Settings.
    implementation(libs.onnxruntime.android)
    // The Rust core (core/) is called through UniFFI's generated Kotlin, which uses JNA.
    implementation("net.java.dev.jna:jna:5.17.0@aar")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("net.objecthunter:exp4j:0.4.8")
    implementation(libs.security.crypto)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.reorderable)
    implementation(libs.okhttp)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.biometric.compose)

    testImplementation(libs.junit)
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation("net.java.dev.jna:jna:5.17.0") // the desktop JNA, for tests that load the Rust core
    testImplementation("org.json:json:20240303") // JVM unit tests need a real org.json
    testImplementation("io.kotest:kotest-runner-junit5:6.0.3")
    testImplementation("io.kotest:kotest-assertions-core:6.0.3")
    testImplementation("io.kotest:kotest-property:6.0.3")
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
    debugImplementation(libs.leakcanary)
}


// A distributable assistant beta must carry its trained Brain, not just tokenizer metadata.
val verifyBetaBrain by tasks.registering {
    doLast {
        val model = file("src/main/assets/brain/brain.onnx")
        check(model.isFile && model.length() > 1024) {
            "Release blocked: src/main/assets/brain/brain.onnx is missing. The irisCore task copies it from core/models/brain; run the build through Gradle."
        }
    }
}
// A build that is handed to people must carry the trained network: release builds stop without it.
tasks.matching { it.name == "preStableV2betaBuild" || it.name == "prePreviewV2betaBuild" || it.name == "preStableReleaseBuild" }.configureEach { dependsOn(verifyBetaBrain) }

// The JVM tests that run the core's network need ONNX Runtime for the desktop: the native library of the desktop build of the version the
// app ships (1.28), taken out of the Maven jar. The core loads it from the path in `iris.ortLib`.
val ortDesktop: Configuration by configurations.creating { isCanBeConsumed = false; isTransitive = false }
dependencies { add(ortDesktop.name, "com.microsoft.onnxruntime:onnxruntime:${libs.versions.onnxruntime.get()}") }
val ortHostLib = tasks.register<Copy>("ortHostLib") {
    from({ zipTree(ortDesktop.singleFile) }) {
        include("ai/onnxruntime/native/linux-x64/libonnxruntime.so")
        eachFile { path = name }
        includeEmptyDirs = false
    }
    into(layout.buildDirectory.dir("ort-host"))
}

// The Rust core (git submodule `core`, repository madebycli/iris-core): native library and Kotlin bindings are generated into app/src/main.
val irisCore = tasks.register<Exec>("irisCore") {
    val core = rootProject.file("core")
    val jniLibs = file("src/main/jniLibs")
    // everything the library is built from: the features (modules) and the persona packs are compiled in, prompt texts and database
    // schemas included. What only the core's tests read is left out.
    inputs.files(fileTree(core) {
        include("crates/**", "lang/**", "modules/**", "personas/**", "models/brain/*")
        include("Cargo.toml", "Cargo.lock", "build-android.sh")
        exclude("crates/**/tests/**", "crates/**/tests.rs", "crates/**/*_tests.rs", "crates/*/examples/**")
    })
    // Gradle does not follow environment variables: without this a build for another ABI would count as done.
    inputs.property("abis", apkAbis)
    outputs.dir(jniLibs)
    outputs.dir("src/main/java/uniffi")
    outputs.dir("src/main/assets/brain") // the trained network, copied from the core
    outputs.file(core.resolve("target/debug/libiris_ffi.so")) // the desktop library the JVM tests load
    val ndk = System.getenv("ANDROID_NDK_HOME") ?: (System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: rootProject.file("local.properties").takeIf { it.exists() }?.readLines()?.firstOrNull { it.startsWith("sdk.dir=") }?.substringAfter("="))?.let { File(it, "ndk") }?.listFiles()?.filter { it.isDirectory }?.maxByOrNull { it.name }?.absolutePath
    if (ndk != null) environment("ANDROID_NDK_HOME", ndk)
    environment("IRIS_ABIS", apkAbis.joinToString(" "))
    // A library left from an earlier build does not fit the new bindings.
    doFirst { jniLibs.listFiles().orEmpty().forEach { abi -> abi.resolve("libiris_ffi.so").delete() } }
    commandLine("bash", core.resolve("build-android.sh").absolutePath, file("src/main").absolutePath)
}
tasks.named("preBuild") { dependsOn(irisCore) }
