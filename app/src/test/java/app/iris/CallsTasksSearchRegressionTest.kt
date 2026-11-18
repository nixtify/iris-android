package app.iris

import app.iris.skills.ContactsService
import app.iris.skills.TaskCommands
import app.iris.skills.TaskCreatePlan
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import org.stypox.dicio.iris.actions.SearchProvider
import org.stypox.dicio.iris.actions.SearchRoute

/** Regression cases for #22 (tasks), #23 (direct calls) and #27 (browser search routing). Invented data only. */
class CallsTasksSearchRegressionTest : StringSpec({
    // ---- #23: the outcome of a call request is reported as it happened
    "a placed direct call is only reported by the call path, never by the fallback" {
        ContactsService.fallback(permissionGranted = true, directFailed = false, dialerOpened = true) shouldBe ContactsService.CallResult.DIALER
    }
    "no permission (never asked, denied or revoked) opens the dialer and says the permission is missing" {
        ContactsService.fallback(permissionGranted = false, directFailed = false, dialerOpened = true) shouldBe ContactsService.CallResult.DIALER
    }
    "permission granted but the direct call failed is reported as an error, not as a missing permission" {
        ContactsService.fallback(permissionGranted = true, directFailed = true, dialerOpened = true) shouldBe ContactsService.CallResult.DIALER_ERROR
    }
    "when not even the dialer opens, the call has failed" {
        ContactsService.fallback(false, false, false) shouldBe ContactsService.CallResult.FAILED
        ContactsService.fallback(true, true, false) shouldBe ContactsService.CallResult.FAILED
    }

    // ---- #22: Tasks.org first, CalDAV when it is absent, share sheet last
    "Tasks.org takes precedence over a configured CalDAV server" {
        TaskCreatePlan.decide(tasksOrgInstalled = true, caldavConfigured = true) shouldBe TaskCreatePlan.TASKS_ORG_HANDOVER
        TaskCreatePlan.decide(true, false) shouldBe TaskCreatePlan.TASKS_ORG_HANDOVER
    }
    "CalDAV is used when Tasks.org is not installed" {
        TaskCreatePlan.decide(false, true) shouldBe TaskCreatePlan.CALDAV
    }
    "with neither, the task goes to the share sheet" {
        TaskCreatePlan.decide(false, false) shouldBe TaskCreatePlan.SHARE_SHEET
    }
    "changing, completing or deleting a task is recognised so it is never answered as success" {
        listOf(
            "Markiere die Aufgabe Müll rausbringen in Tasks als erledigt", "Lösche die Aufgabe Einkaufen in Tasks",
            "Mark the task buy milk as completed in Tasks", "Delete my task call the plumber in Tasks", "Rename the task in Tasks.org",
        ).forEach { TaskCommands.editsExisting(it) shouldBe true }
    }
    "listing and adding tasks are not edits" {
        listOf("Welche Aufgaben habe ich in Tasks", "Show my tasks in Tasks.org", "Add a task water the plants in Tasks", "Meine Aufgaben")
            .forEach { TaskCommands.editsExisting(it) shouldBe false }
    }

    // ---- #27: browser search URLs and route precedence
    "every provider encodes the query" {
        val query = "köln & bier=1+2/x"
        val encoded = "k%C3%B6ln+%26+bier%3D1%2B2%2Fx"
        val prefixes = mapOf(
            SearchProvider.DUCKDUCKGO to "https://duckduckgo.com/?q=", SearchProvider.GOOGLE to "https://www.google.com/search?q=",
            SearchProvider.BING to "https://www.bing.com/search?q=", SearchProvider.BRAVE to "https://search.brave.com/search?q=",
            SearchProvider.STARTPAGE to "https://www.startpage.com/sp/search?query=", SearchProvider.ECOSIA to "https://www.ecosia.org/search?q=",
            SearchProvider.QWANT to "https://www.qwant.com/?q=",
        )
        SearchProvider.entries.toSet() shouldBe prefixes.keys
        prefixes.forEach { (provider, prefix) -> provider.url(query) shouldBe prefix + encoded }
    }
    "a provider named in the sentence wins, with and without the online AI" {
        listOf(true, false).forEach { ai ->
            SearchRoute.decide("search with DuckDuckGo for cats", "en", "cats", ai, SearchProvider.BING) shouldBe
                SearchRoute.Browser("cats", SearchProvider.DUCKDUCKGO)
            SearchRoute.decide("suche bei Google nach Katzenfutter", "de", null, ai, null) shouldBe
                SearchRoute.Browser("Katzenfutter", SearchProvider.GOOGLE)
        }
    }
    "an unnamed search goes to the online AI only when it is allowed" {
        SearchRoute.decide("search for cats", "en", "cats", true, SearchProvider.BING) shouldBe SearchRoute.OnlineAi("cats")
    }
    "without the online AI an unnamed search opens the saved browser engine, or the phone default" {
        SearchRoute.decide("search for cats", "en", "cats", false, SearchProvider.BING) shouldBe SearchRoute.Browser("cats", SearchProvider.BING)
        SearchRoute.decide("search for cats", "en", "cats", false, null) shouldBe SearchRoute.Browser("cats", null)
    }
})
