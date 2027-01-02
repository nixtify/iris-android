package app.iris.capabilities

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** An invented capability: it does what the test says. */
internal class ExampleCapability(
    override val action: String,
    override val limit: Duration = 20.seconds,
    override val endsWithTurn: Boolean = false,
    override val opensApp: Boolean = false,
    private val looks: suspend () -> Prepared = { Prepared.Ready() },
    private val work: suspend (HostArgs) -> HostResult = { HostResult.Ok() },
) : Capability {
    override suspend fun run(args: HostArgs) = work(args)
    override suspend fun prepare(args: HostArgs) = looks()
}
