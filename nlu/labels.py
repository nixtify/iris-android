"""Label refinement: the first data used coarser labels. Sub-functions (flashlight on/off, music actions, tasks, anime) get their own label,
because the app must be able to act on them. Applied when data files are loaded, so old files stay valid."""
import re

def remap(label: str, text: str) -> str:
    t = text.lower()
    if label == "flashlight":
        return "flashlight_off" if re.search(r"\b(aus|off|of|oh|ausmachen|ausschalten|abschalten|ausmach)\b", t) else "flashlight_on"
    if label == "music_control":
        if re.search(r"\b(vorig|vorherig|zurück|previous|last song|back)", t): return "music_previous"
        if re.search(r"\b(nächst|next|skip|überspring|spring)", t) and "spiel weiter" not in t: return "music_next"
        if re.search(r"\b(pause|pausier|stopp|stop|halt|aus\b|anhalten)", t): return "music_pause"
        return "music_play"
    if label == "tasks":
        return "tasks_create" if re.search(r"(neue aufgabe|new task|add a task|create|erstell|hinzu|erinner|aufgabe anleg)", t) else "tasks_list"
    if label == "anime":
        if re.search(r"hinterher|behind", t): return "anime_behind"
        if re.search(r"nächst|next|als nächstes", t): return "anime_next"
        if re.search(r"zeig mir|show me|tell me about|erzähl", t): return "anime_title"
        return "anime_airing"
    return label


# --- smalltalk sub-labels -----------------------------------------------------------------------------------------------------
# The app answers each of these with its own canned reply (chat/LocalChat.kt ChatKind), so the network must tell them apart.
# `smalltalk` itself stays for other short phatic talk Iris answers with a generic reply.
SMALLTALK = [
    ("smalltalk_insult", r"\b(dumm|doof|blöd|scheiß|scheiss|idiot|arsch|fuck|stupid|dumb|hate you|hasse dich|shut up|halt die|halt's maul|useless|nutzlos|loser|trottel|crap|damn you|suck)"),
    ("smalltalk_love", r"(ich liebe dich|i love you|ich hab dich lieb|ich mag dich|i like you|will you marry|heirate)"),
    ("smalltalk_compliment", r"(du bist (so |echt |wirklich |ziemlich |sehr )?(toll|super|klasse|nett|cool|schlau|gut|der beste|die beste|genial|klug|lustig|hilfreich|großartig|grossartig)|you('re| are) (so |really |very )?(great|awesome|smart|good|nice|the best|amazing|helpful|funny|cool|brilliant)|gut gemacht|well done|good job|nice work|bravo|gute arbeit|great job)"),
    ("smalltalk_farewell", r"(tschüss|tschuss|tschau|ciao|\bbye\b|auf wiedersehen|wiedersehen|bis (später|morgen|bald|dann|gleich|demnächst)|see you|gute nacht|good night|night night|schlaf gut|sleep well|schönen (tag|abend|feierabend) noch|have a (nice|good|great)|talk to you later|bin weg|mach's gut|take care|gotta go|muss los)"),
    ("smalltalk_thanks", r"\b(danke|dankeschön|vielen dank|thanks|thank you|thx|merci|cheers|appreciate|schätzen)"),
    ("smalltalk_howareyou", r"(wie geht|wie läuft|wie fühlst|how are you|how's it going|how is it going|how have you been|how do you feel|ergangen|was geht\b|what's up|whats up|what's new|was gibt es neues|alles klar|wie war dein tag|how was your day|what are you up to|was machst du|what are you doing|na wie|na du|wie sieht's aus bei dir)"),
    ("smalltalk_identity", r"(wer bist du|who are you|wie heißt du|what's your name|what is your name|stell dich vor|introduce yourself|bist du ein|are you (a |an )?(robot|human|bot|real|ai|person)|who (made|created|built) you|wer hat dich|wie alt bist du|how old are you|woher kommst du|where are you from|was bist du|what are you\b)"),
    ("smalltalk_help", r"(was kannst du|what can you do|wie kannst du (mir )?helfen|how can you help|hilf mir|help me|\bhilfe\b|what are your (features|abilities)|was sind deine funktionen|zeig mir was du kannst)"),
    ("smalltalk_feeling_bad", r"(ich bin (so |echt |total |heute |ziemlich )?(müde|traurig|gelangweilt|genervt|gestresst|erschöpft|schlecht drauf|down|krank)|mir ist (langweilig|schlecht|nicht gut)|i('m| am) (so |really |very )?(tired|sad|bored|stressed|exhausted|sick|upset|down)|i feel (bad|sad|terrible|tired|awful)|schlechte laune|bad day|schlechten tag|langweilig|\bbored\b|überfordert)"),
    ("smalltalk_feeling_good", r"(mir geht('s| es) (gut|super|prima|toll)|ich bin (so |echt |total |sehr )?(glücklich|gut drauf|gut gelaunt|fröhlich|froh)|i('m| am) (so |really |very )?(fine|good|great|happy|well|excited)|i feel (good|great|happy|fine|amazing)|gute laune|good mood|bin gut drauf|alles bestens)"),
    ("smalltalk_greeting", r"^(h?ä+h*m*\s+|uh+\s+)?(hallo|hi|hey|moin|servus|grüß|gruss|guten (morgen|tag|abend)|morgen|hello|howdy|greetings|good (morning|afternoon|evening)|sei gegrüßt|hola|yo\b|huhu|tach)"),
]
import re as _re
_SM = [(l, _re.compile(p)) for l, p in SMALLTALK]


def refine_smalltalk(label: str, text: str) -> str:
    if label != "smalltalk": return label
    t = text.lower().strip()
    for l, rx in _SM:
        if rx.search(t): return l
    return "smalltalk"
