package app.iris.skills

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import app.iris.assistant.ChatCard
import app.iris.log.IrisLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Finds people in the phone's contacts for "call X". Reads only while asked; nothing is stored or sent. */
class ContactsService(private val context: Context) {
    val permitted: Boolean get() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    private data class Row(val contactId: Long, val name: String, val number: String, val type: Int, val label: String?, val photo: String?)

    /** The display names of all contacts (empty without permission). They go to the core alone, which hides them from the online AI ([app.iris.agent.HiddenNames]). */
    fun names(): List<String> {
        if (!permitted) return emptyList()
        val out = linkedSetOf<String>()
        try {
            context.contentResolver.query(ContactsContract.Contacts.CONTENT_URI, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext() && out.size < 20_000) c.getString(0)?.trim()?.takeIf { it.length >= 2 }?.let { out += it }
            }
        } catch (_: SecurityException) { return emptyList() }
        return out.toList()
    }

    /** Numbers of contacts whose name resembles [query] (fuzzy: speech recognition garbles names), best matches first. */
    suspend fun find(query: String): List<ChatCard.Contacts.Entry> = similar(query, entries())

    /** Every number of every contact, each number once per contact. */
    suspend fun entries(): List<ChatCard.Contacts.Entry> = withContext(Dispatchers.IO) {
        val rows = mutableListOf<Row>()
        try {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.CONTACT_ID, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE,
                    ContactsContract.CommonDataKinds.Phone.LABEL, ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext() && rows.size < 20_000) {
                    val number = c.getString(2).orEmpty()
                    if (number.isBlank()) continue
                    rows += Row(c.getLong(0), c.getString(1).orEmpty(), number, c.getInt(3), c.getString(4), c.getString(5))
                }
            }
        } catch (e: SecurityException) {
            IrisLog.w("Contacts", "no permission")
            return@withContext emptyList()
        }
        rows.groupBy { it.contactId }.values.flatMap { list ->
            PhoneNumbers.distinct(list) { it.number }.map { ChatCard.Contacts.Entry(it.name, it.number, typeLabel(it.type, it.label), it.photo) }
        }
    }

    private fun typeLabel(type: Int, custom: String?): String? = when (type) {
        ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE -> "Mobil"
        ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Privat"
        ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "Arbeit"
        ContactsContract.CommonDataKinds.Phone.TYPE_CUSTOM -> custom
        else -> null
    }

    val canCallDirectly: Boolean get() = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

    /**
     * Places the call right away when Android's CALL_PHONE permission was given (the user said "call X", which is the request); otherwise the
     * dialer opens with the number filled in. Returns how it went: DIRECT, DIALER or FAILED.
     */
    fun call(number: String): CallResult {
        val granted = canCallDirectly
        var directFailed = false
        if (granted) {
            try {
                context.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return CallResult.DIRECT
            } catch (e: SecurityException) { directFailed = true; IrisLog.w("Contacts", "call not allowed, using dialer") } catch (e: Exception) { directFailed = true; IrisLog.w("Contacts", "call failed: ${e.javaClass.simpleName}") }
        }
        return fallback(granted, directFailed, dial(number))
    }

    /** DIRECT: the call was placed. DIALER: no call permission (never granted, denied or revoked), the dialer opened. DIALER_ERROR: permission is there but the direct call failed, the dialer opened. */
    enum class CallResult { DIRECT, DIALER, DIALER_ERROR, FAILED }

    companion object {
        /** Those of [entries] whose name resembles [query], best matches first. */
        fun similar(query: String, entries: List<ChatCard.Contacts.Entry>): List<ChatCard.Contacts.Entry> =
            FuzzyTitle.rank(query, entries.map { it.name }.distinct(), limit = 3).flatMap { name -> entries.filter { it.name == name } }.take(6)

        /** What happened after the direct call was not placed. Pure, so the outcomes are tested. */
        fun fallback(permissionGranted: Boolean, directFailed: Boolean, dialerOpened: Boolean): CallResult = when {
            !dialerOpened -> CallResult.FAILED
            permissionGranted && directFailed -> CallResult.DIALER_ERROR
            else -> CallResult.DIALER
        }
    }

    /** Opens the dialer with the number filled in. Iris does not place the call by itself: you press call. */
    fun dial(number: String): Boolean = try {
        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: Exception) { IrisLog.w("Contacts", "dialer not opened: ${e.javaClass.simpleName}"); false }
}
