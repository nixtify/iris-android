package org.stypox.dicio.iris.memory

import android.content.Context

/**
 * What this build of Iris is made of, written at the top of the exported conversation log so a log can be matched to the exact APK, network
 * model and engines that produced it. No personal data: versions, sizes, switches and engine ids only.
 */
object VersionInfo {
    fun block(context: Context, stt: String?, tts: String?, trackerContract: Int?): String {
        val pm = context.packageManager
        val info = runCatching { pm.getPackageInfo(context.packageName, 0) }.getOrNull()
        val model = runCatching {
            val size = context.assets.openFd("nlu/intent-model.txt").use { it.length }
            val header = context.assets.open("nlu/intent-model.txt").bufferedReader().use { it.readLine().orEmpty() }
            "$header, ${"%.1f".format(size / 1_048_576.0)} MB"
        }.getOrDefault("unknown")
        fun perm(p: String) = androidx.core.content.ContextCompat.checkSelfPermission(context, p) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val tracker = app.iris.skills.TrackerService(context)
        return buildString {
            append("## Versions\n")
            append("- App: ").append(info?.versionName ?: "?").append(" (build #").append(com.anisync.android.BuildConfig.BUILD_NUMBER).append(", code ").append(info?.longVersionCode ?: 0).append(")\n")
            append("- Network: ").append(model).append('\n')
            append("- Mode: ").append(if (org.stypox.dicio.iris.nlu.NluPrefs.netOnly(context)) "network first" else "legacy keyword rules").append('\n')
            append("- Speech recognition (STT): ").append(stt ?: "unknown").append('\n')
            append("- Voice output (TTS): ").append(tts ?: "unknown").append('\n')
            append("- Anime tracker: ").append(tracker.authority()?.removeSuffix(".tracker") ?: "none").append(", contract v").append(trackerContract ?: 1)
                .append(", read ").append(if (tracker.permitted) "allowed" else "no").append(", changes ").append(if (tracker.writeEnabled && tracker.writePermitted) "allowed" else "off").append('\n')
            append("- Permissions: contacts ").append(perm(android.Manifest.permission.READ_CONTACTS)).append(", direct call ").append(perm(android.Manifest.permission.CALL_PHONE))
                .append(", calendar ").append(perm(android.Manifest.permission.READ_CALENDAR)).append('\n')
            append("- Online AI consent: ").append(org.stypox.dicio.iris.provider.IrisCloudPreferences.openRouterConsent(context)).append("\n\n")
        }
    }
}
