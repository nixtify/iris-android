package org.stypox.dicio.iris.dialogue

import java.text.Normalizer
import java.util.Locale

/** Conservative complete-name/token matching. No single short substring may select a contact. */
object ContactRanking {
    private fun words(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).lowercase(Locale.ROOT)
        .replace(Regex("\\p{M}+"), "").replace("ß", "ss").split(Regex("[^\\p{L}\\p{N}]+" )).filter { it.isNotEmpty() }
    fun score(name: String, query: String): Int? {
        val n = words(name); val q = words(query)
        if (n.isEmpty() || q.isEmpty()) return null
        if (n == q) return 0
        if (q.all { it in n }) return 10 + (n.size-q.size).coerceAtLeast(0)
        if (q.all { word -> word.length >= 3 && n.any { it.startsWith(word) } }) return 30 + (n.size-q.size).coerceAtLeast(0)
        val a=n.joinToString(" "); val b=q.joinToString(" ")
        if (a.length < 4 || b.length < 4 || kotlin.math.abs(a.length-b.length) > 1) return null
        var row=IntArray(b.length+1) { it }
        a.forEachIndexed { i,c -> val next=IntArray(b.length+1);next[0]=i+1
            b.forEachIndexed { j,d -> next[j+1]=minOf(next[j]+1,row[j+1]+1,row[j]+if(c==d)0 else 1) };row=next }
        return if (row.last() == 1) 60 else null
    }
}
