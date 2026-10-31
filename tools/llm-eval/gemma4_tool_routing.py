import json, re, time, litert_lm
from litert_lm import Engine, Backend, Tool, Message
data = json.load(open("/home/user/iris/dicio/app/build/iris-prompts.json"))
expected = {
 "Wie wird das Wetter in Köln?":"get_weather","Kannst du mir sagen, wie das Wetter in Köln wird?":"get_weather",
 "Stell mir einen Wecker auf 7 Uhr 30.":"set_alarm","Weck mich morgen früh.":None,"Wie spät ist es?":"get_time",
 "Mach die Taschenlampe an.":"flashlight","Spiel das nächste Lied.":"media_control","Öffne die Kamera.":"open_app",
 "Was kostet 17 mal 23?":"calculate","Welche Termine habe ich morgen?":"get_calendar_events",
 "Setz Milch auf meine Einkaufsliste in Tasks.":"add_task","Erzähl mir kurz, warum der Himmel blau ist.":None,
 "Hallo, wie geht's dir?":None,"Stell einen Timer auf zehn Minuten.":"set_timer","Mach mal Licht.":"flashlight",
 "Brauche ich heute einen Regenschirm?":"get_weather","Schreib auf: Zahnarzt anrufen.":"add_note",
 "Navigier mich nach Hamburg.":"navigate","Mach die Musik aus.":"media_control","Was ist 15 Prozent von 80?":"calculate",
}
class T(Tool):
    def __init__(self, desc): self.desc = desc
    def get_tool_description(self): return self.desc
    def execute(self, param): return "unused"
def tools_of(system):
    if "<tools>" not in system: return []
    block = system.split("<tools>\n")[1].split("\n</tools>")[0]
    out = []
    for l in block.split("\n"):
        out.append(T(json.loads(l)))
    return out
def rules_of(system):
    r = system.split("\n\n# Tools")[0]
    return r.replace("Passt eines der Tools unten zur Anfrage, MUSST du es aufrufen und antwortest dann NUR mit dem Tool-Aufruf, ohne eigenen Text. ","Passt eine deiner Funktionen zur Anfrage, rufe sie auf. ").replace("Nach dem Tool-Ergebnis antwortest du dem Nutzer in deinem Stil.","")
eng = Engine("/tmp/llmtest/gemma/gemma-4-E2B-it.litertlm", backend=Backend.CPU(), max_num_tokens=4096)
ok = tot = 0; secs = 0
for d in data:
    q = d["q"]; tools = tools_of(d["system"])
    t = time.time()
    with eng.create_conversation(messages=[{"role":"system","content":rules_of(d["system"])}], tools=tools, automatic_tool_calling=False, max_output_tokens=120) as c:
        r = c.send_message(q)
    secs += time.time() - t
    msg = r if isinstance(r, dict) else getattr(r, "__dict__", r)
    calls = []
    try:
        tc = r.get("tool_calls") if isinstance(r, dict) else getattr(r, "tool_calls", None)
        calls = [(x["function"]["name"] if isinstance(x, dict) else x.name) for x in (tc or [])]
    except Exception as e: calls = ["ERR %s" % e]
    text = ""
    try:
        cont = r.get("content") if isinstance(r, dict) else getattr(r, "content", "")
        text = cont if isinstance(cont, str) else " ".join(str(x) for x in cont)
    except Exception: text = str(r)[:200]
    call = calls[0] if calls else None
    exp = expected[q]; good = call == exp; ok += good; tot += 1
    print(f"[{'OK ' if good else 'BAD'}] {q} offered={d['tools']} -> {calls} | {text.strip()[:140]!r}  ({time.time()-t:.1f}s)", flush=True)
print(f"\nRESULT {ok}/{tot}; avg {secs/tot:.1f}s per request (CPU, this machine)")
