package app.iris.capabilities

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * One thing the phone does for the core (`exec = "host"` in the core's modules). The core has checked the arguments and holds the
 * user's yes where the action needs one. The result is data; the sentence is written by the model, or offline by the assistant.
 *
 * Lookups run at the same time, so a capability keeps nothing between two calls. Each module has its own package and announces its
 * capabilities there; [Capabilities] finds them, there is no list to extend. How to add one: docs/CONTRIBUTING.md.
 */
internal interface Capability {
    /** The action's id in the core, like `battery.show`. */
    val action: String

    /** After this time the answer is `failed`, whatever still runs. */
    val limit: Duration get() = 20.seconds

    /**
     * Whether it may end in the middle when the user ends the turn, because it changes nothing (`risk = "read"` in the core). Without
     * this it is finished first: half an action is worse than a late answer.
     */
    val endsWithTurn: Boolean get() = false

    /** Whether it does something (`risk` is not `read` in the core): then "undo" means it. */
    val acts: Boolean get() = !endsWithTurn

    /** Whether it puts another app on the screen. That is not done while the user is elsewhere: the answer is `not_visible` then. */
    val opensApp: Boolean get() = false

    suspend fun run(args: HostArgs): HostResult

    /**
     * What this call is about, before it happens. An action that needs the user's yes looks up the real thing here, so that the
     * question names it, and [run] then touches only what has exactly that name.
     */
    suspend fun prepare(args: HostArgs): Prepared = Prepared.Ready()
}
