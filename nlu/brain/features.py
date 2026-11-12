"""Input features. Utterance: character n-grams + words + word pairs (nlu/featurize.py). Context: a handful of symbolic tokens describing the conversation state
(what was done last, what is on screen, what Iris is waiting for). Both go into the network; the network learns how they interact. Same definition in Kotlin (brain/Features.kt)."""
import sys, os
sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))
from featurize import features as utterance_features, normalize   # noqa: E402,F401


def context_tokens(ctx: dict) -> list:
    """ctx: last, last2, has (list of value types present in the last request), shown, focus, n, expect, expect_slot, age -> sorted token list."""
    out = []
    for k in ("last", "last2", "shown", "focus", "n", "expect", "expect_slot", "age"):
        v = ctx.get(k)
        if v: out.append(f"{k}={v}")
    for h in ctx.get("has", []) or []:
        out.append(f"has={h}")
    return sorted(out)


NICE = {  # intent -> plain words, so the pretrained language knowledge helps to read the context
    "school_next_lesson": "next lesson", "school_room": "lesson room", "school_timetable": "timetable", "school_homework": "homework", "school_exams": "exams", "school_cancelled": "cancelled lessons", "school_messages": "school messages",
    "weather": "weather", "calendar_query": "calendar", "calendar_create": "new appointment", "day_overview": "day overview", "anime_airing": "anime calendar", "anime_next": "next anime", "anime_behind": "anime behind",
    "flashlight_on": "flashlight on", "flashlight_off": "flashlight off", "music_play": "music playing", "music_pause": "music paused", "alarm_set": "alarm set", "timer_set": "timer set", "call": "call", "navigation": "navigation",
    "lyrics": "lyrics", "song_recognize": "song recognised", "tasks_list": "task list", "tasks_create": "new task", "joke": "joke", "time": "time", "battery": "battery", "search_web": "search", "open_app": "open app",
    "smalltalk_howareyou": "small talk",
}


def compose_context(ctx: dict) -> str:
    """The conversation state as a short text (same in Kotlin Brain.compose). Titles let the network see WHAT is on screen."""
    if not ctx: return "nothing yet"
    parts = []
    if ctx.get("last"): parts.append("last: " + NICE.get(ctx["last"], ctx["last"].replace("_", " ")))
    if ctx.get("last2"): parts.append("before: " + NICE.get(ctx["last2"], ctx["last2"].replace("_", " ")))
    if ctx.get("shown"):
        t = ctx.get("titles") or []
        s = "screen: " + ctx["shown"] + " list" + (": " + ", ".join(t[:8]) if t else "")
        if ctx.get("focus", -1) is not None and ctx.get("focus", -1) >= 0: s += "; focus " + str(ctx["focus"] + 1)
        parts.append(s)
    if ctx.get("expect"): parts.append("waiting: " + ctx["expect"] + (" " + ctx["slot"] if ctx.get("slot") else ""))
    if ctx.get("has"): parts.append("known: " + ", ".join(sorted(ctx["has"])))
    if ctx.get("age", 0) >= 1: parts.append("a while ago")
    return "; ".join(parts) if parts else "nothing yet"


def compose(ctx: dict, text: str):
    """(context text, utterance text); the model input is <s> ctx </s></s> utterance </s>."""
    return compose_context(ctx), text
