package app.iris.skills

import android.content.Context
import java.text.Normalizer

/**
 * Finding an installed app from what the speech recogniser wrote down, which for app names is often far off ("Bitte Worden" for Bitwarden, "Honey Zink" for AniSync).
 * Two ways, tried in this order: aliases learned on this phone (the debug speech training saves what was heard for each app), then a sound-alike comparison:
 * both texts are reduced to a rough pronunciation key (vowels merged, voiced and voiceless consonants merged, spaces gone) and compared, together with the ordinary letter comparison.
 * Nothing leaves the phone; a name that matches nothing well enough is reported as not found.
 */
object AppMatch {
    private const val PREFS = "iris-app-aliases"

    private fun clean(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^a-z0-9 ]"), " ").trim().replace(Regex("\\s+"), " ")

    /** A rough pronunciation key, same for texts that sound alike in German or English. */
    fun key(s: String): String {
        var t = clean(s).replace(" ", "")
        t = t.replace("ph", "f").replace("qu", "kv").replace("sch", "s").replace("sh", "s").replace("th", "t").replace("ck", "k").replace("tz", "s")
        t = t.map { c -> when (c) { 'c' -> 'k'; 'z' -> 's'; 'w' -> 'v'; 'y' -> 'a'; 'j' -> 'a'; 'd' -> 't'; 'b' -> 'p'; 'g' -> 'k'; 'e', 'i', 'o', 'u' -> 'a'; else -> c } }.joinToString("")
        t = t.replace(Regex("h(?=[^a-z]|$)"), "").replace("h", "")
        return t.replace(Regex("(.)\\1+"), "$1")
    }

    private fun lev(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1); cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    /** 0..1: how alike the two sound. */
    fun soundScore(a: String, b: String): Double {
        val ka = key(a); val kb = key(b)
        if (ka.isEmpty() || kb.isEmpty()) return 0.0
        return 1.0 - lev(ka, kb).toDouble() / maxOf(ka.length, kb.length)
    }

    /** The best app name for [heard], or null. [threshold] is how alike the best one must be. */
    fun best(heard: String, names: List<String>, threshold: Double = 0.72): String? {
        val scored = names.map { n -> n to maxOf(FuzzyTitle.score(heard, n), soundScore(heard, n) * 0.97) }.sortedByDescending { it.second }
        val top = scored.firstOrNull() ?: return null
        if (top.second < threshold) return null
        // Two apps that sound almost equally alike: no guess.
        if (scored.size > 1 && top.second - scored[1].second < 0.04 && key(top.first) != key(scored[1].first)) return null
        return top.first
    }

    /**
     * The installed [apps] (label and package) that [heard] may mean, best first: what this phone learned for it, then the exact
     * name, then what looks or sounds nearly as alike as the best one. More than one means: ask which.
     */
    fun candidates(context: Context, heard: String, apps: List<Pair<String, String>>): List<Pair<String, String>> {
        val name = alias(context, heard) ?: heard
        val exact = apps.filter { it.first.equals(name, true) }
        if (exact.isNotEmpty()) return exact
        val scored = apps.map { it to maxOf(FuzzyTitle.score(heard, it.first), soundScore(heard, it.first) * .97) }.sortedByDescending { it.second }
        val top = scored.firstOrNull()?.second ?: return emptyList()
        return scored.filter { it.second >= .62 && top - it.second < .07 }.map { it.first }.take(5)
    }

    fun alias(context: Context, heard: String): String? = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(heard), null)

    /** Remembers that [heard] means the app [name] (this phone only). */
    fun learn(context: Context, heard: String, name: String) {
        val k = key(heard)
        if (k.length < 2 || heard.length > 40 || clean(heard) == clean(name)) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(k, name).apply()
    }
}
