"""The contract between the network and the app. Everything the network decides is declared here; the app reads exactly these heads.

act     what to do: one of the functions (the intents), or a context operation (op_*). Context operations are generic: they work on whatever the
        previous turn left behind, for EVERY function, so a new function never needs its own follow-up code.
heads   small classifiers on the same hidden state that say HOW: which navigation / attribute of a shown list, which kind of timetable question, which list
        status, ... and, for every value a request needs, WHERE it comes from: the sentence (utt), the conversation (ctx) or nowhere (none).
The values themselves (a date, a time, a name, an ordinal) are read by typed parsers in the app; the network decides what the sentence MEANS and which value goes where.
"""
OPS = ["op_repeat", "op_say_again", "op_revise", "op_list", "op_pick", "op_confirm", "op_deny", "op_answer"]

HEADS = {
    "nav": ["none", "after", "before", "first", "last", "nth", "subject", "after_subject"],
    "attr": ["none", "room", "time", "teacher", "length", "subject", "due", "what", "rain", "temp", "clothes", "condition"],
    "tt": ["none", "part_morning", "part_afternoon", "nth", "last", "break", "day_start", "day_end", "longest_day", "shortest_day", "subject_days", "free"],
    "brk": ["none", "big", "first", "second", "third", "lunch"],
    "rel": ["none", "after", "before"],
    "scope": ["none", "mine", "all"],
    "status": ["none", "CURRENT", "PLANNING", "COMPLETED", "PAUSED", "DROPPED"],
    "ep": ["none", "explicit", "one_more"],
    "src_date": ["none", "utt", "ctx"],
    "src_time": ["none", "utt", "ctx"],
    "src_place": ["none", "utt", "ctx"],
    "src_person": ["none", "utt", "ctx"],
    "src_subject": ["none", "utt", "ctx"],          # homework / exams / room of ONE subject: named in the sentence, or the lesson on screen
    "wx": ["none", "week", "next_rain", "next_sun", "rain_days", "sun_days"],   # weather over several days: overview, next rainy / sunny day, all rainy / sunny days
    "fut": ["none", "upcoming", "next"],            # only what is still to come ("does anything still air today"), or just the next one ("my next appointment")
}
