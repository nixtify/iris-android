package com.anisync.android.presentation.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.anisync.android.R
import com.anisync.android.presentation.settings.components.InfoNotice
import com.anisync.android.util.launchUrl

/**
 * Data class representing an open source library.
 */
private data class OpenSourceLibrary(
    val name: String,
    val version: String,
    val license: String,
    val url: String? = null
)

// What the app really ships (see app/build.gradle.kts). Native libraries, models and projects Iris is based on are listed under "Based on".
// Keep versions in sync with gradle/libs.versions.toml when bumping dependencies.
private val libraries = listOf(
    OpenSourceLibrary(name = "ONNX Runtime", version = "1.28.0", license = "MIT License", url = "https://onnxruntime.ai"),
    OpenSourceLibrary(name = "SQLite", version = "3.46.0", license = "Public domain", url = "https://sqlite.org"), // built into the core
    OpenSourceLibrary(name = "rusqlite", version = "0.32.1", license = "MIT License", url = "https://github.com/rusqlite/rusqlite"),
    OpenSourceLibrary(name = "exp4j", version = "0.4.8", license = "Apache License 2.0", url = "https://github.com/fasseg/exp4j"),
    OpenSourceLibrary(name = "AndroidX Biometric", version = "", license = "Apache License 2.0", url = "https://developer.android.com/jetpack/androidx/releases/biometric"),
    OpenSourceLibrary(name = "AndroidX WebKit", version = "1.14.0", license = "Apache License 2.0", url = "https://developer.android.com/jetpack/androidx/releases/webkit"),
    OpenSourceLibrary(
        name = "Kotlin",
        version = "2.2.21",
        license = "Apache License 2.0",
        url = "https://kotlinlang.org"
    ),
    OpenSourceLibrary(
        name = "Jetpack Compose (BOM)",
        version = "2026.04.01",
        license = "Apache License 2.0",
        url = "https://developer.android.com/jetpack/compose"
    ),
    OpenSourceLibrary(
        name = "Material 3",
        version = "1.5.0-alpha18",
        license = "Apache License 2.0",
        url = "https://m3.material.io"
    ),
    OpenSourceLibrary(
        name = "Hilt (Dagger)",
        version = "2.59.2",
        license = "Apache License 2.0",
        url = "https://dagger.dev/hilt"
    ),
    OpenSourceLibrary(
        name = "Coil",
        version = "2.7.0",
        license = "Apache License 2.0",
        url = "https://coil-kt.github.io/coil"
    ),
    OpenSourceLibrary(
        name = "Navigation Compose",
        version = "2.9.8",
        license = "Apache License 2.0",
        url = "https://developer.android.com/jetpack/compose/navigation"
    ),
    OpenSourceLibrary(
        name = "kotlinx.serialization",
        version = "1.11.0",
        license = "Apache License 2.0",
        url = "https://github.com/Kotlin/kotlinx.serialization"
    ),
    OpenSourceLibrary(
        name = "kotlinx-collections-immutable",
        version = "0.4.0",
        license = "Apache License 2.0",
        url = "https://github.com/Kotlin/kotlinx.collections.immutable"
    ),
    OpenSourceLibrary(
        name = "MaterialKolor",
        version = "4.1.1",
        license = "Apache License 2.0",
        url = "https://github.com/jordond/materialkolor"
    ),
    OpenSourceLibrary(
        name = "JSoup",
        version = "1.22.2",
        license = "MIT License",
        url = "https://jsoup.org"
    ),
    OpenSourceLibrary(
        name = "JetBrains Markdown",
        version = "0.7.18",
        license = "Apache License 2.0",
        url = "https://github.com/JetBrains/markdown"
    ),
    OpenSourceLibrary(
        name = "OkHttp",
        version = "4.12.0",
        license = "Apache License 2.0",
        url = "https://square.github.io/okhttp"
    ),
    OpenSourceLibrary(
        name = "Reorderable",
        version = "3.1.0",
        license = "Apache License 2.0",
        url = "https://github.com/Calvin-LL/Reorderable"
    ),
    OpenSourceLibrary(
        name = "Security Crypto",
        version = "1.1.0",
        license = "Apache License 2.0",
        url = "https://developer.android.com/jetpack/androidx/releases/security"
    ),
    OpenSourceLibrary(
        name = "KSP",
        version = "2.3.2",
        license = "Apache License 2.0",
        url = "https://github.com/google/ksp"
    )
)

/**
 * Open Source Licenses screen.
 * Displays a list of third-party libraries and their licenses.
 */
@Composable
fun OpenSourceLicensesScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    SettingsScreenScaffold(
        title = stringResource(R.string.settings_open_source_licenses),
        onBackClick = onBackClick,
        modifier = modifier
    ) {
        Text(
            text = stringResource(R.string.settings_oss_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        SettingsGroup {
            libraries.forEach { library ->
                SettingsItem(
                    title = library.name,
                    subtitle = listOf(library.version, library.license).filter { it.isNotBlank() }.joinToString(" - "),
                    onClick = { library.url?.let(context::launchUrl) }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        InfoNotice()
    }
}
