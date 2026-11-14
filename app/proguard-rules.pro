# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.

# Keep Google Tink classes used by EncryptedSharedPreferences
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
-dontwarn com.google.errorprone.annotations.InlineMe
-dontwarn javax.annotation.Nullable
-dontwarn javax.annotation.concurrent.GuardedBy

# Jsoup optional re2j regex support (not included as a dependency)
-dontwarn com.google.re2j.Matcher
-dontwarn com.google.re2j.Pattern

# Iris: the Lumo WebView bridge is called from JavaScript by name.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class org.stypox.dicio.iris.lumo.** { *; }

# --- Marmalade speech engines (JNI reads fields/classes by name; Room/Hilt generated code) ---
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class ai.onnxruntime.** { *; }
-keep class app.marmalade.stt.speech.** { *; }
-keep class app.marmalade.tts.phonemizer.** { *; }
-keep class app.marmalade.tts.engine.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**
-dontwarn org.osgi.**
-dontwarn org.objectweb.asm.**

# The Rust core is reached through JNA, which finds classes, fields and callbacks by name.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class uniffi.iris_ffi.** { *; }
-dontwarn java.awt.**
