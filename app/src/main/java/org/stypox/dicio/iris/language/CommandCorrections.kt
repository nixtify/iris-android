package org.stypox.dicio.iris.language

import java.text.Normalizer
import java.util.Locale

/** Small closed command vocabulary; no fuzzy rewriting of contacts, titles, queries or locations. */
object CommandCorrections {
    private val vocabulary=setOf("wetter","wecker","timer","kalender","termin","termine","taschenlampe","benachrichtigungen","uhrzeit",
        "morgen","übermorgen","heute","montag","dienstag","mittwoch","donnerstag","freitag","samstag","sonntag",
        "öffne","starte","suche","berechne","erkenne","pausiere","spiele","nächste","nächster","nächstes","vorheriges","lautstärke",
        "weather","alarm","calendar","appointment","tomorrow","today","monday","tuesday","wednesday","thursday","friday","saturday","sunday",
        "notifications","flashlight","calculate","recognize","pause","resume","previous","volume","battery")
    /** Valid command words that merely look like a vocabulary word ("weiter" is one letter from "wetter"). */
    private val protectedWords=setOf("weiter","weit","weiten","pause","stopp","stop","skip","play","leiser","lauter","zurück","nochmal","wieder","wecken","uhren","termin")
    private fun fold(s: String)=Normalizer.normalize(s.lowercase(Locale.ROOT),Normalizer.Form.NFD).replace(Regex("\\p{M}+"),"")
    private val folded=vocabulary.associateWith(::fold)
    fun distanceAtMostOne(a: String,b: String): Boolean {
        if(a==b)return true
        if(kotlin.math.abs(a.length-b.length)>1)return false
        if(a.length==b.length) {
            val changed=a.indices.filter { a[it]!=b[it] }
            return changed.size==1 || changed.size==2 && changed[1]==changed[0]+1 && a[changed[0]]==b[changed[1]] && a[changed[1]]==b[changed[0]]
        }
        val shorter=if(a.length<b.length)a else b;val longer=if(a.length<b.length)b else a
        var i=0;var j=0;var skipped=false
        while(i<shorter.length && j<longer.length) {
            if(shorter[i]==longer[j]) { i++;j++ } else { if(skipped)return false;skipped=true;j++ }
        }
        return true
    }
    fun correct(cleaned: String): String {
        if(cleaned.length>1024)return cleaned
        val words=Regex("\\p{L}+").findAll(cleaned).take(64).toList()
        if(words.isEmpty())return cleaned
        val first=words[0].value.lowercase(Locale.ROOT)
        val titleMarker=Regex("(?i)\\b(?:namens|called|named|titled|mit dem namen|mit dem titel)\\b").find(cleaned)?.range?.first ?: cleaned.length
        val payloadVerb=first in setOf("ruf","rufe","call","dial","öffne","open","starte","launch","suche","search","spiele","spiel","play")
        val protectedFrom=if(payloadVerb)words.getOrNull(1)?.range?.first ?: cleaned.length else titleMarker
        var inPlace=false
        val replacements=mutableListOf<Pair<IntRange,String>>()
        for((i,w) in words.withIndex()) {
            val token=w.value.lowercase(Locale.ROOT)
            if(token in setOf("in","für","for") && !payloadVerb) { inPlace=true;continue }
            if(token in setOf("morgen","heute","tomorrow","today","wie","what","kannst","can"))inPlace=false
            if(w.range.first>=protectedFrom || w.range.first>=titleMarker || inPlace || token.length<4 || token in vocabulary || token in protectedWords)continue
            val tokenFolded=fold(token)
            val candidates=folded.filter { (_,target) -> distanceAtMostOne(tokenFolded,target) }.keys
            if(candidates.size==1)replacements.add(w.range to candidates.single())
        }
        var out=cleaned
        replacements.asReversed().forEach { (range,value) -> out=out.replaceRange(range,value) }
        return out
    }
}
