package com.anisync.android.overlay

import android.content.Context
import android.os.Build
import android.provider.Settings

/** Plain-text report whether the system treats Iris as the digital assistant. For logs only; no personal data. */
object AssistantStatus {
    fun describe(context: Context): String {
        val role = if (Build.VERSION.SDK_INT >= 29) {
            val roles = context.getSystemService(android.app.role.RoleManager::class.java)
            when {
                roles == null -> "role=unavailable"
                !roles.isRoleAvailable(android.app.role.RoleManager.ROLE_ASSISTANT) -> "role=not-offered"
                roles.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT) -> "role=held-by-iris"
                else -> "role=held-by-other-app"
            }
        } else "role=n/a"
        val service = runCatching { Settings.Secure.getString(context.contentResolver, "voice_interaction_service") }.getOrNull()
        val assistant = runCatching { Settings.Secure.getString(context.contentResolver, "assistant") }.getOrNull()
        fun mine(v: String?) = when { v == null -> "unreadable"; v.isEmpty() -> "none"; v.startsWith(context.packageName + "/") -> "iris"; else -> "other:" + v.substringBefore('/') }
        return "$role voice_interaction_service=${mine(service)} assistant=${mine(assistant)}"
    }
}
