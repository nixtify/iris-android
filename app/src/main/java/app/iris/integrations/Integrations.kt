package app.iris.integrations

import android.content.Context
import android.util.AtomicFile
import androidx.annotation.VisibleForTesting
import app.iris.log.IrisLog
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.ProviderException
import java.text.Normalizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.stypox.dicio.iris.provider.SecretStore

/** What came of adding or changing an integration. */
sealed interface Kept {
    data class Done(val id: String) : Kept
    data class BadAddress(val fault: ServerAddress.Fault) : Kept
    data object BadToken : Kept
    /** Another integration has this address already. A request could not tell whose token it takes. */
    data object Twice : Kept
    /** The storage or the phone's key store failed. */
    data object NotWritten : Kept
}

/** An integration with what is known about its token. The token itself does not leave [Integrations] this way. */
data class Listed(val integration: Integration, val token: TokenState)

/**
 * The MCP servers the user set up. They live in one file that is private to the app: it moves to a new phone with the user, but does not go
 * into the cloud backup (res/xml/data_extraction_rules.xml). Tokens are encrypted with a key that never leaves this phone, each bound to its
 * server, and nothing but [IntegrationHttp] reads them. Nothing here is for the main thread, except watching [all].
 */
class Integrations internal constructor(private val file: AtomicFile, private val secrets: SecretStore, private val clock: () -> Long) {
    /** [token] is the encrypted one. */
    @Serializable private data class Entry(val integration: Integration, val token: String? = null)
    @Serializable private data class Stored(val version: Int, val entries: List<Entry>)

    private var entries: List<Entry>? = null
    private val entered = mutableMapOf<String, Int>()
    private val _all = MutableStateFlow<List<Listed>?>(null)
    /** Null until [load] read the file. */
    val all: StateFlow<List<Listed>?> = _all

    @Synchronized fun load(): List<Listed> { entries(); return _all.value.orEmpty() }

    fun get(id: String): Integration? = load().firstOrNull { it.integration.id == id }?.integration

    /** Adds a server; it has no actions before its first check. */
    @Synchronized fun add(name: String, address: String, token: String, app: KnownApp? = null): Kept {
        val url = when (val read = ServerAddress.read(address)) { is ServerAddress.Fine -> read.url; is ServerAddress.Faulty -> return Kept.BadAddress(read.fault) }
        if (entries().any { it.integration.url == url }) return Kept.Twice
        val clean = if (token.isBlank()) null else readToken(token) ?: return Kept.BadToken
        val new = Integration(newId(name), name.trim(), url, app = app?.id, with = app?.with.orEmpty())
        return sealing { write(entries() + Entry(new, clean?.let { seal(new, it) }), new.id) }.also(::count)
    }

    /** Changes name and address. A blank [token] keeps the old one, but only for the server it was entered for. With [app] it becomes that app. */
    @Synchronized fun edit(id: String, name: String, address: String, token: String, app: KnownApp? = null): Kept {
        val url = when (val read = ServerAddress.read(address)) { is ServerAddress.Fine -> read.url; is ServerAddress.Faulty -> return Kept.BadAddress(read.fault) }
        val old = entry(id) ?: return Kept.NotWritten
        if (entries().any { it !== old && it.integration.url == url }) return Kept.Twice
        val same = ServerAddress.sameServer(old.integration.url, url)
        val clean = if (token.isBlank()) (if (same) open(old) else null) else readToken(token) ?: return Kept.BadToken
        val new = old.integration.copy(name = name.trim()).movedTo(url).let { if (app == null) it else it.copy(app = app.id, with = app.with) }
        // a token that can no longer be opened stays as it is, so that the page goes on asking for it
        return sealing { replace(old, Entry(new, clean?.let { seal(new, it) } ?: old.token.takeIf { same })) }.also(::count)
    }
    private fun count(kept: Kept) { if (kept is Kept.Done) entered[kept.id] = entered(kept.id) + 1 }

    /** What the user decided about the actions [names]. */
    fun use(id: String, use: Use, names: Set<String>): Boolean = update(id) { it.use(use, names) }
    fun switch(id: String, on: Boolean): Boolean = update(id) { it.copy(on = on) }

    /** Counts how often the address or the token of the server was entered. A check notes it before it asks. */
    @Synchronized fun entered(id: String): Int = entered[id] ?: 0

    /** What a check found that was begun at [since]. The answer to an older address or token is dropped: it says nothing about the new one. */
    @Synchronized fun checked(id: String, found: List<IntegrationTool>, since: Int = entered(id)): Boolean = since == entered(id) && update(id) { it.checked(found, clock()) }

    /** A check failed. The actions stay: an app that is closed has not lost them. */
    @Synchronized fun failed(id: String, fault: CheckFault, since: Int = entered(id)): Boolean = since == entered(id) && update(id) { it.copy(checkedAt = clock(), fault = fault) }

    /** An action of the server was carried out. */
    fun used(id: String): Boolean = update(id) { it.copy(usedAt = clock()) }

    /** Removes the server and its token. */
    @Synchronized fun remove(id: String): Boolean = write(entries().filterNot { it.integration.id == id }, id) is Kept.Done

    /** The server that exactly this address belongs to, and its token. Several servers can run on one host, so the host alone says nothing. */
    @Synchronized internal fun at(url: String): Pair<Integration, String?>? = entries().firstOrNull { it.integration.url == url }?.let { it.integration to open(it) }

    @Synchronized private fun update(id: String, change: (Integration) -> Integration): Boolean =
        entry(id)?.let { replace(it, it.copy(integration = change(it.integration))) } is Kept.Done

    private fun entries(): List<Entry> = entries ?: read().also { entries = it; show(it) }
    private fun entry(id: String) = entries().firstOrNull { it.integration.id == id }
    private fun replace(old: Entry, new: Entry) = write(entries().map { if (it === old) new else it }, new.integration.id)

    private fun show(now: List<Entry>) {
        _all.value = now.map { Listed(it.integration, if (it.token == null) TokenState.NONE else if (open(it) == null) TokenState.LOST else TokenState.KEPT) }
    }

    /** The phone's key store can fail. Then nothing is kept: a server without the token that was typed would only look set up. */
    private inline fun sealing(write: () -> Kept): Kept = try { write() } catch (e: GeneralSecurityException) { unsealed(e) } catch (e: ProviderException) { unsealed(e) }
    private fun unsealed(e: Exception): Kept {
        IrisLog.w(TAG, "a token was not encrypted: ${e.javaClass.simpleName}")
        return Kept.NotWritten
    }

    private fun seal(integration: Integration, token: String) = secrets.encrypt(token, place(integration))
    private fun open(entry: Entry): String? = entry.token?.let { secrets.decrypt(it, place(entry.integration)) }
    /** A token that was moved to another entry of the file does not open there. */
    private fun place(integration: Integration) = "integration\n${integration.id}\n${integration.url}"

    private fun write(now: List<Entry>, id: String): Kept {
        val text = JSON.encodeToString(Stored(VERSION, now))
        try {
            file.baseFile.parentFile?.mkdirs()
            val out = file.startWrite()
            try { out.write(text.encodeToByteArray()); file.finishWrite(out) } catch (e: IOException) { file.failWrite(out); throw e }
        } catch (e: IOException) {
            IrisLog.w(TAG, "integrations were not written: ${e.javaClass.simpleName}")
            return Kept.NotWritten
        }
        entries = now
        show(now)
        return Kept.Done(id)
    }

    private fun read(): List<Entry> = try {
        // not asked whether it exists: after a write that was cut off, Android 9 and 10 have only the copy, and reading brings it back
        JSON.decodeFromString<Stored>(file.readFully().decodeToString()).entries
    } catch (_: FileNotFoundException) { emptyList() } catch (e: SerializationException) { unread(e) } catch (e: IOException) { unread(e) }

    /** Put aside, so that the next write does not take away what could still be repaired. */
    private fun unread(e: Exception): List<Entry> {
        IrisLog.w(TAG, "integrations were not read: ${e.javaClass.simpleName}")
        file.baseFile.renameTo(File(file.baseFile.path + ".broken"))
        return emptyList()
    }

    /** The name without what the core does not take: "metrolist", and for a second one "metrolist2". */
    private fun newId(name: String): String {
        val plain = Normalizer.normalize(name.lowercase(), Normalizer.Form.NFD).filter { it in 'a'..'z' || it in '0'..'9' }.dropWhile { it.isDigit() }.take(16).ifEmpty { "server" }
        val taken = entries().map { it.integration.id }.toSet()
        return (sequenceOf(plain) + generateSequence(2) { it + 1 }.map { "$plain$it" }).first { it !in taken }
    }

    companion object {
        private const val TAG = "Integrations"
        private const val VERSION = 1
        private val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        @Volatile private var instance: Integrations? = null

        fun of(context: Context): Integrations = instance ?: synchronized(this) {
            instance ?: Integrations(AtomicFile(File(context.applicationContext.filesDir, "integrations.json")), SecretStore.keystore(), System::currentTimeMillis).also { instance = it }
        }

        /** The app starts anew. */
        @VisibleForTesting internal fun reset() { instance = null }
    }
}
