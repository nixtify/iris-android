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
