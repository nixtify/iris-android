package app.iris.skills

import android.content.Context
import androidx.annotation.VisibleForTesting
import app.iris.skills.StoredLogin.Companion.anotherLogin
import com.anisync.android.R
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.stypox.dicio.iris.provider.SecretStore

/** Why a CalDAV request did not work, in terms the user can act on. */
enum class TaskFailure { SETUP, LOGIN, NETWORK, REFUSED, RESPONSE }

internal fun TaskFailure.text(context: Context, locale: Locale): String = context.localized(locale).getString(when (this) {
    TaskFailure.SETUP -> R.string.task_server_none
    TaskFailure.LOGIN -> R.string.task_server_login
    TaskFailure.NETWORK -> R.string.task_server_network
    TaskFailure.REFUSED -> R.string.task_server_refused
    TaskFailure.RESPONSE -> R.string.task_server_response
})

sealed interface TaskResult<out T> {
    data class Ok<T>(val value: T) : TaskResult<T>
    data class Failed(val failure: TaskFailure) : TaskResult<Nothing>
}

/**
 * Tasks on your own CalDAV server (Nextcloud, Radicale, Baikal, the server Tasks.org syncs with). Iris speaks plain
 * CalDAV: it adds a to-do with a PUT and lists open ones with a REPORT. Credentials stay on this phone, encrypted with an
 * Android Keystore key, and go only to the server address you entered. The separate TasksOrg adapter reads the installed
 * app locally; this optional adapter writes to a server the task app may also sync with.
 */
class CalDavTasks(private val context: Context) {
    private val secrets by lazy { SecretStore.keystore() }
    private fun prefs() = context.applicationContext.getSharedPreferences("iris-tasks", Context.MODE_PRIVATE)
    private val http by lazy { clientForTests ?: OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).followRedirects(false).build() }

    val url: String get() = prefs().getString("url", "").orEmpty()
    val user: String get() = prefs().getString("user", "").orEmpty()
    private fun password(): String? = prefs().getString("password", null)?.let { secrets.decrypt(it) }?.takeIf { it.isNotEmpty() }
    val configured: Boolean get() = url.isNotBlank() && user.isNotBlank() && password() != null

    /** @throws IllegalArgumentException when the address is not an https collection URL or a field is empty. */
    fun save(collectionUrl: String, user: String, password: String) {
        val clean = collectionUrl.trim().trimEnd('/') + "/"
        val parsed = clean.toHttpUrlOrNull()
        require(parsed != null && parsed.isHttps) { "url" }
        require(user.isNotBlank() && user.length <= 200 && user.none { it.isISOControl() }) { "user" }
        require(password.isNotEmpty() && password.length <= 300) { "password" }
        prefs().edit().putString("url", clean).putString("user", user.trim()).putString("password", secrets.encrypt(password)).anotherLogin(prefs()).apply()
    }

    fun clear() { prefs().edit().clear().anotherLogin(prefs()).apply() }

    internal val login: StoredLogin get() = StoredLogin(prefs())

    private fun auth(builder: Request.Builder) = builder.header("Authorization", Credentials.basic(user, password().orEmpty(), Charsets.UTF_8))

    /** A real request to the collection; Ok means the server answered as CalDAV and accepted the login. */
    suspend fun check(): TaskResult<Unit> {
        if (!configured) return TaskResult.Failed(TaskFailure.SETUP)
        val req = auth(Request.Builder().url(url).method("PROPFIND", "".toRequestBody()).header("Depth", "0")).build()
        return execute(req) { code, _ -> if (code in 200..299) TaskResult.Ok(Unit) else fail(code) }
    }

    /** Adds a to-do. Ok means the server said it created it (201/204); nothing else counts as saved. */
    suspend fun add(title: String, due: LocalDate? = null): TaskResult<Unit> {
        if (!configured) return TaskResult.Failed(TaskFailure.SETUP)
        val uid = UUID.randomUUID().toString()
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").format(Instant.now().atOffset(ZoneOffset.UTC))
        val ics = buildString {
            append("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:-//Iris//Tasks//EN\r\nBEGIN:VTODO\r\n")
            append("UID:$uid\r\nDTSTAMP:$stamp\r\nCREATED:$stamp\r\nSUMMARY:${TodoText.escape(title)}\r\n")
            if (due != null) append("DUE;VALUE=DATE:${due.format(DateTimeFormatter.BASIC_ISO_DATE)}\r\n")
            append("STATUS:NEEDS-ACTION\r\nEND:VTODO\r\nEND:VCALENDAR\r\n")
        }
        val req = auth(Request.Builder().url(url + uid + ".ics").header("If-None-Match", "*")
            .put(ics.toRequestBody("text/calendar; charset=utf-8".toMediaType()))).build()
        return execute(req) { code, _ -> if (code == 201 || code == 204) TaskResult.Ok(Unit) else fail(code) }
    }

    /** The open to-dos. */
    suspend fun open(): TaskResult<List<ServerTask>> {
        if (!configured) return TaskResult.Failed(TaskFailure.SETUP)
        val body = """<?xml version="1.0" encoding="utf-8"?>
<c:calendar-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:prop><c:calendar-data/></d:prop>
<c:filter><c:comp-filter name="VCALENDAR"><c:comp-filter name="VTODO"><c:prop-filter name="STATUS"><c:text-match negate-condition="yes">COMPLETED</c:text-match></c:prop-filter></c:comp-filter></c:comp-filter></c:filter></c:calendar-query>"""
        val req = auth(Request.Builder().url(url).method("REPORT", body.toRequestBody("application/xml; charset=utf-8".toMediaType())).header("Depth", "1")).build()
        return execute(req) { code, text ->
            if (code != 207) fail(code)
            else TaskResult.Ok(TodoText.parse(text))
        }
    }

    private fun fail(code: Int): TaskResult.Failed = TaskResult.Failed(
        when (code) { 401 -> TaskFailure.LOGIN; 403, 405, 409, 412, 415 -> TaskFailure.REFUSED; else -> TaskFailure.RESPONSE }
    )

    private suspend fun <T> execute(request: Request, handle: (Int, String) -> TaskResult<T>): TaskResult<T> = suspendCancellableCoroutine { c ->
        val call = http.newCall(request)
        val login = login; val version = login.version
        c.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) { if (c.isActive) c.resume(TaskResult.Failed(TaskFailure.NETWORK)) }
            override fun onResponse(call: Call, response: Response) {
                val r = response.use { res -> handle(res.code, res.body?.string().orEmpty().take(1_000_000)) }
                // a server that has a fault of its own says nothing about the login
                if (response.code < 500) login.heard(refused = r is TaskResult.Failed && r.failure == TaskFailure.LOGIN, version)
                if (c.isActive) c.resume(r)
            }
        })
    }

    companion object {
        /** Tests put the task server here. */
        @VisibleForTesting internal var clientForTests: OkHttpClient? = null
    }
}
