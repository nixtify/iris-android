package app.iris.lumo

/** Main and overlay may briefly overlap; one stopping must not pause the other. No timer or service. */
class ForegroundHosts {
    private val hosts = mutableSetOf<Any>()
    @Synchronized fun start(owner: Any): Boolean = hosts.add(owner) && hosts.size == 1
    @Synchronized fun stop(owner: Any): Boolean = hosts.remove(owner) && hosts.isEmpty()
}

object IrisCloudForeground {
    private val hosts = ForegroundHosts()
    fun start(owner: Any) { if (hosts.start(owner)) org.stypox.dicio.iris.lumo.LumoSession.onForeground() }
    fun stop(owner: Any) { if (hosts.stop(owner)) org.stypox.dicio.iris.lumo.LumoSession.onBackground() }
}
