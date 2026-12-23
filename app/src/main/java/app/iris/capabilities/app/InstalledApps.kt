package app.iris.capabilities.app

import android.content.Context
import app.iris.assistant.ChatCard
import app.iris.skills.AppMatch
import app.iris.skills.FavoritesService
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** An app the user can open. [choice] names this one and no other, in characters that the core lets through as an argument. */
internal data class InstalledApp(val label: String, val packageName: String, val choice: String)

/** Finds the app a request means. */
internal class InstalledApps @Inject constructor(@ApplicationContext private val context: Context) {
    /**
     * The apps [name] may mean, best first; several mean that the user must say which. A name that is an app's [InstalledApp.choice]
     * means exactly this app: what was offered can be picked without remembering that it was.
     */
    fun find(name: String): List<InstalledApp> {
        val apps = all()
        apps.firstOrNull { it.choice.equals(plain(name), ignoreCase = true) }?.let { return listOf(it) }
        return AppMatch.candidates(context, name, apps.map { it.label to it.packageName }).map { (_, pkg) -> apps.first { it.packageName == pkg } }
    }

    /** [app] with the [InstalledApp.choice] that means it now; null when it is no longer on the phone. */
    fun again(app: InstalledApp): InstalledApp? = all().firstOrNull { it.packageName == app.packageName }

    private fun all(): List<InstalledApp> {
        val sorted = FavoritesService(context).launchableApps().sortedWith(compareBy({ it.first.lowercase() }, { it.second }))
        val names = sorted.map { (label, pkg) -> plain(label).ifEmpty { plain(pkg) }.take(MAX_NAME).trim(*AROUND_A_NAME) }
        val taken = names.mapTo(mutableSetOf()) { it.lowercase() }
        return sorted.zip(names) { (label, pkg), name ->
            // two apps can have the same name (two calendars): each gets a number, so that the bare name still asks which
            val choice = if (names.count { it.equals(name, true) } == 1) name else generateSequence(1) { it + 1 }.map { "$name $it" }.first { taken.add(it.lowercase()) }
            InstalledApp(label, pkg, choice)
        }
    }

    /** The core takes no punctuation inside a name, no quotes around it and at most 60 characters ([MAX_NAME], `app.open` in its module `app`). */
    private fun plain(name: String) = name.replace(NOT_IN_A_NAME, " ").replace(Regex("\\s+"), " ").trim(*AROUND_A_NAME)

    private companion object {
        val NOT_IN_A_NAME = Regex("[\\p{Cntrl}.;:!?<>{}\\[\\]]")
        val AROUND_A_NAME = charArrayOf(' ', '"', '“', '”', '„', '\'')
        /** Leaves room for a number. */
        const val MAX_NAME = 56
    }
}

/** The card to pick from. */
internal fun List<InstalledApp>.chooser() = ChatCard.Apps(map { ChatCard.Apps.Item(it.label, null, it.packageName, null) })
