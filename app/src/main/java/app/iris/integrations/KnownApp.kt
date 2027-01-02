package app.iris.integrations

/**
 * An app whose server Iris knows how to set up. This is only what the user would otherwise have to find out and type: how the model uses the
 * app comes from its server, as with any other.
 */
enum class KnownApp(
    val id: String, val label: String,
    /** The installed app, the released one first. */
    val packages: List<String>,
    /** Where to get it. */
    val home: String,
    val port: Int, private val path: String,
    /** Modules of the core that its actions are offered along with. */
    val with: List<String>,
    /** The actions that are on at first. The app has more than one request has room for; the user can switch on every other one. */
    private val first: Set<String>,
) {
    /** https://github.com/MetrolistGroup/Metrolist/blob/main/docs/remote-api.md, read on 2 January 2027. */
    METROLIST(
        "metrolist", "Metrolist", listOf("com.metrolist.music", "com.metrolist.music.debug"), "https://github.com/MetrolistGroup/Metrolist/releases", 8765, "/mcp", listOf("music"),
        setOf(
            "search_songs", "play", "playback_control", "now_playing", "add_to_queue", "start_radio", "set_sleep_timer", "like_songs",
            "list_playlists", "get_playlist", "create_playlist", "add_to_playlist",
        ),
    );

    fun address(port: Int): String = "http://${ServerAddress.LOOPBACK}:$port$path"
    fun startsOn(action: String): Boolean = action in first

    companion object { fun of(id: String?): KnownApp? = entries.firstOrNull { it.id == id } }
}
