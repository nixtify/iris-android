package org.stypox.dicio.iris.nlu

import app.iris.assistant.Clarifier
import app.iris.skills.Polite
import app.iris.skills.SpokenLanguage
import io.kotest.core.spec.style.StringSpec
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import kotlin.random.Random

/**
 * Writes what the Kotlin language helpers make of a corpus, as golden lines for the Rust core (`core/crates/iris-nlu/tests/golden`).
 * Runs only with IRIS_NLU_DUMP=<directory>; it is the reference the Rust port is checked against before the Kotlin code goes.
 */
class NluGoldenDump : StringSpec({
    val out = System.getenv("IRIS_NLU_DUMP")
    if (out != null) "dump the language helpers" {
        val root = File("..").canonicalFile
        val labelled = File(root, "nlu/data").listFiles()!!.filter { it.name.endsWith(".tsv") }.sorted().flatMap { f ->
            f.readLines().mapNotNull { l -> l.split('\t').takeIf { it.size >= 2 }?.let { it[0].trim() to it[1].trim() } }
        }.filter { it.second.isNotEmpty() }
        val specs = File(root, "core/specs").listFiles()!!.filter { it.name.endsWith(".spec") }.sorted()
            .flatMap { it.readLines() }.filter { it.startsWith("> ") }.map { "" to it.removePrefix("> ").trim() }
        val extra = listOf(
            "", "   ", "über morgen", "Über welche Stunde", "ÜBER", "Öffne die Kamera", "Ärger heute", "um halb acht", "um viertel vor neun", "um 6 30",
            "um 25 Uhr", "um 7 Uhr oder 8 Uhr", "um 7 oder um 7", "am 31.02.", "am 29.02.2028", "am 12. November 2027", "November 12th", "on March 3rd, 2027",
            "in den nächsten 3 Stunden", "in the next 200 hours", "die nächsten 5 tage", "in 3 Tagen", "vor 2 Tagen", "3 days ago", "letzten Montag", "last week",
            "am Wochenende", "this weekend", "nächste Woche", "diese Woche", "gestern abend", "morgen früh", "heute nachmittag", "tonight", "jetzt", "am 5",
            "am Freitag den 13.", "timer für 1 stunde 30 minuten und 20 sekunden", "zehn minuten", "einundzwanzig uhr", "twenty five minutes", "Wetter in Bad Homburg vor der Höhe morgen",
            "ich bin in Köln, wie ist das wetter in Paris", "wetter hier", "weather in new york or boston", "Wetter für mich", "uh ähm kannst du bitte das Wetter sagen",
            "Hey Iris, could you please play some jazz", "whether today", "feather tomorrow", "3 plus nein", "ruf Mama an", "call my mom please", "navigiere mich zur Arbeit",
            "open the app Spotify", "search for cheap flights", "merk dir dass der Schlüssel im Flur liegt", "erstelle eine Aufgabe namens Müll", "play where I stopped",
            "noch eine Folge von One Piece", "Folge 12 von Bleach gesehen", "alle Anime heute", "alle meine Anime", "Stell einen Timer mit dem Namen Pizza auf 10 Minuten",
            "Termin morgen um 15 Uhr mit dem Titel Zahnarzt", "Was sind meine aktiven Wecker?", "Wann klingelt mein nächster Wecker", "welche Wecker habe ich",
        ).map { "" to it }
        val corpus = (labelled + specs + extra).distinctBy { it.first + "\t" + it.second }
        val todays = listOf(LocalDate.of(2026, 11, 6), LocalDate.of(2026, 12, 30), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 11, 8))
        val dir = File(out).also { it.mkdirs() }

        fun slot(s: DateSlot?): Any = s?.let { JSONObject().put("date", it.date.toString()).put("period", it.period.name).put("hours", it.hours ?: JSONObject.NULL).put("days", it.days) } ?: JSONObject.NULL
        fun routed(r: RoutedIntent?): Any = r?.let {
            JSONObject().put("kind", it.kind.name).put("date", slot(it.date)).put("place", it.place ?: JSONObject.NULL).put("time", it.time?.toString() ?: JSONObject.NULL)
                .put("duration", it.duration?.seconds ?: JSONObject.NULL).put("clarification", it.clarification?.name ?: JSONObject.NULL)
                .put("advice", JSONArray(it.advice.map { a -> a.name }.sorted())).put("timer_name", it.timerName ?: JSONObject.NULL)
        } ?: JSONObject.NULL
        fun nul(v: Any?): Any = v ?: JSONObject.NULL

        File(dir, "text.jsonl").printWriter().use { w ->
            for ((label, text) in corpus) {
                val n = Normalizer.normalize(text)
                val t = TimeExtractor.extract(n)
                val o = JSONObject().put("text", text).put("normalized", n)
                    .put("duration", nul(DurationExtractor.extract(n)?.seconds))
                    .put("time", JSONObject().put("time", nul(t.time?.toString())).put("rest", t.rest).put("invalid", t.invalid).put("ambiguous", t.ambiguous))
                    .put("dates", JSONArray(todays.map { d ->
                        val e = DateExtractor.extract(n, d)
                        val te = TimeExtractor.extract(e.rest)
                        val p = PlaceExtractor.resolve(te.rest)
                        JSONObject().put("today", d.toString()).put("slot", slot(e.slot)).put("rest", e.rest).put("invalid", e.invalid)
                            .put("place", nul(p.place)).put("place_unclear", p.needsClarification)
                    }))
                    .put("clean", NetCommands.clean(text))
                    .put("call", nul(SlotReader.callTarget(text))).put("destination", nul(SlotReader.destination(text))).put("app", SlotReader.appName(text))
                    .put("search", SlotReader.searchQuery(text)).put("fact", nul(SlotReader.fact(text))).put("task", nul(SlotReader.taskTitle(text)))
                    .put("music", nul(SlotReader.musicQuery(text))).put("tomorrow", SlotReader.wantsTomorrow(text))
                    .put("anime", JSONObject().put("everything", AnimeSlots.wantsEverything(text)).put("episode", nul(AnimeSlots.episode(text)))
                        .put("one_more", AnimeSlots.isOneMore(text)).put("title", nul(AnimeSlots.titleGuess(text)))
                        .put("range", AnimeSlots.range(text, todays[0]).let { r -> JSONObject().put("from", r.from.toString()).put("to", r.toExclusive.toString()) }))
                    .put("question", Fallback.isQuestion(text)).put("words", Fallback.wordCount(text))
                    .put("router", JSONObject().put("de", routed(IntentRouter.route(text, "de", todays[0]))).put("en", routed(IntentRouter.route(text, "en", todays[0]))))
                    .put("lang", JSONObject().put("de", SpokenLanguage.detect(text, "de")).put("en", SpokenLanguage.detect(text, "en")))
                    .put("polite", Polite.clean(text))
                val labels = (listOfNotNull(label.takeIf { it in SlotReader.typedLabels }) + listOf("weather", "alarm_set", "timer_set", "calendar_query", "calendar_create")).distinct()
                o.put("routed", JSONObject().also { r -> for (l in labels) r.put(l, routed(SlotReader.routed(l, text, todays[0]))) })
                w.println(o.toString())
            }
        }

        // The fallback plan and the clarification offers: rankings as the network gives them, drawn at random but reproducibly.
        val labels = listOf("weather", "time", "date", "alarm_set", "alarm_next", "alarm_list", "timer_set", "timer_query", "timer_cancel", "calendar_query", "calendar_create",
            "school_room", "school_next_lesson", "school_timetable", "anime_next", "anime_airing", "music_play", "music_pause", "lyrics", "song_recognize", "call", "navigation",
            "open_app", "search_web", "joke", "battery", "flashlight_on", "none", "smalltalk_greeting", "smalltalk_thanks", "tasks_create", "memory_remember", "op_list")
        val rnd = Random(20261115)
        val texts = corpus.map { it.second }
        File(dir, "fallback.jsonl").printWriter().use { w ->
            repeat(6000) {
                val n = 1 + rnd.nextInt(3)
                var left = 1f
                val top = List(n) { i ->
                    val p = if (i == n - 1 && rnd.nextBoolean()) left else (rnd.nextFloat() * left)
                    left -= p
                    Prediction(labels[rnd.nextInt(labels.size)], (Math.round(p * 1000) / 1000f))
                }.sortedByDescending { it.probability }
                val text = texts[rnd.nextInt(texts.size)]
                val last = if (rnd.nextInt(3) == 0) labels[rnd.nextInt(labels.size)] else null
                val heads = if (rnd.nextBoolean()) mapOf("date" to "tomorrow", "nav" to "after") else emptyMap()
                val plan = Fallback.plan(top, text, last)
                val planJson = when (plan) {
                    is Fallback.Plan.Run -> JSONObject().put("plan", "run").put("label", plan.label)
                    is Fallback.Plan.Clarify -> JSONObject().put("plan", "clarify").put("first", plan.first).put("second", plan.second)
                    is Fallback.Plan.Suggest -> JSONObject().put("plan", "suggest").put("labels", JSONArray(plan.labels))
                    Fallback.Plan.Knowledge -> JSONObject().put("plan", "knowledge")
                    Fallback.Plan.Fragment -> JSONObject().put("plan", "fragment")
                    Fallback.Plan.Unknown -> JSONObject().put("plan", "unknown")
                }
                val messages = JSONObject()
                for (de in listOf(true, false)) for (online in listOf(true, false)) messages.put("${if (de) "de" else "en"}_${online}", Fallback.message(plan, de, online, last))
                val offers = JSONObject()
                for (de in listOf(true, false)) offers.put(if (de) "de" else "en", JSONArray(Clarifier.offers(top, text, de, heads, todays[0]).map { o ->
                    JSONObject().put("display", o.display).put("label", o.label).put("text", o.text).put("heads", JSONObject(o.heads)).put("day", o.day.toString())
                }))
                w.println(JSONObject().put("top", JSONArray(top.map { JSONObject().put("label", it.label).put("p", it.probability.toDouble()) }))
                    .put("text", text).put("last", nul(last)).put("heads", JSONObject(heads))
                    .put("plan", planJson).put("messages", messages).put("offers", offers).put("ambiguous", Clarifier.ambiguous(top)).toString())
            }
        }
    }
})
