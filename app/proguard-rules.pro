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

# The Rust core is reached through JNA, which finds classes, fields and callbacks by name.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class uniffi.iris_ffi.** { *; }
-dontwarn java.awt.**
