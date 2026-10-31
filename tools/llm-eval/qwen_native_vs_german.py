import sys, time, json, re, torch
from transformers import AutoTokenizer, AutoModelForCausalLM
torch.set_num_threads(4)
name = "Qwen/Qwen2.5-1.5B-Instruct"
tok = AutoTokenizer.from_pretrained(name)
model = AutoModelForCausalLM.from_pretrained(name, dtype=torch.bfloat16)
dump = open("/home/user/iris/dicio/app/build/iris-system-prompt.txt").read()
tools = [json.loads(l) for l in dump.split("<tools>\n")[1].split("\n</tools>")[0].split("\n")]
EOS = tok.convert_tokens_to_ids("<|im_end|>")

def gen(prompt, maxnew=120):
    ids = tok(prompt, return_tensors="pt")
    t = time.time()
    with torch.no_grad():
        o = model.generate(**ids, max_new_tokens=maxnew, do_sample=False, eos_token_id=EOS)
    return tok.decode(o[0][ids.input_ids.shape[1]:]).replace("<|im_end|>", "").strip(), time.time()-t, ids.input_ids.shape[1]

def native(system, user, tool_subset=None, shots=None):
    msgs = [{"role": "system", "content": system}] + (shots or []) + [{"role": "user", "content": user}]
    return tok.apply_chat_template(msgs, tools=tool_subset or tools, tokenize=False, add_generation_prompt=True)

SYS_MIN = "Du bist Iris, ein deutschsprachiger Sprachassistent auf einem Android-Handy. Antworte kurz auf Deutsch. Für Wetter, Uhrzeit, Wecker, Timer, Apps, Musik, Taschenlampe, Rechnen, Kalender, Notizen und Aufgaben MUSST du das passende Tool aufrufen. Erfinde niemals Werte."
SYS_FULL = dump.split("# Werkzeuge")[0].strip()  # persona + rules (without tool block)

tests = [
  ("Wie wird das Wetter in Köln?", {"get_weather"}),
  ("Kannst du mir sagen, wie das Wetter in Köln wird?", {"get_weather"}),
  ("Stell mir einen Wecker auf 7 Uhr 30.", {"set_alarm"}),
  ("Weck mich morgen früh.", set()),
  ("Wie spät ist es?", {"get_time"}),
  ("Mach die Taschenlampe an.", {"flashlight"}),
  ("Spiel das nächste Lied.", {"media_control"}),
  ("Öffne die Kamera.", {"open_app"}),
  ("Was kostet 17 mal 23?", {"calculate"}),
  ("Welche Termine habe ich morgen?", {"get_calendar_events"}),
  ("Setz Milch auf meine Einkaufsliste in Tasks.", {"add_task"}),
  ("Erzähl mir kurz, warum der Himmel blau ist.", set()),
  ("Hallo, wie geht's dir?", set()),
]
SHOTS = [
  {"role":"user","content":"Wie ist das Wetter in Hamburg?"},
  {"role":"assistant","content":"<tool_call>\n{\"name\": \"get_weather\", \"arguments\": {\"city\": \"Hamburg\"}}\n</tool_call>"},
  {"role":"user","content":"<tool_response>\n{\"tool\":\"get_weather\",\"ok\":true,\"result\":\"Aktuelles Wetter in Hamburg: Bewölkt, 9 Grad\"}\n</tool_response>"},
  {"role":"assistant","content":"In Hamburg ist es bewölkt bei 9 Grad."},
]
def run(label, build):
    ok = 0; toks = 0; secs = 0
    print(f"\n===== {label}", flush=True)
    for q, exp in tests:
        out, s, n = gen(build(q)); toks = n; secs += s
        calls = set(re.findall(r'"name"\s*:\s*"([a-z_]+)"', out)) if "<tool_call>" in out else set()
        good = calls == exp; ok += good
        print(f"[{'OK ' if good else 'BAD'}] {q} -> {sorted(calls)} | {out[:110]!r}", flush=True)
    print(f"--> {label}: {ok}/{len(tests)} correct, prompt={toks} tokens, avg {secs/len(tests):.1f}s", flush=True)

which = sys.argv[1:]
if "v1" in which: run("V1 native tool block + minimal German system", lambda q: native(SYS_MIN, q))
if "v2" in which: run("V2 V1 + one few-shot exchange", lambda q: native(SYS_MIN, q, shots=SHOTS))
if "v3" in which:
    def sub(q):
        # keyword tool retrieval: only the tools that can plausibly be needed
        kw = {"get_weather":["wetter","regen","temperatur","grad"],"set_alarm":["wecker","weck"],"get_time":["spät","uhrzeit","datum","wie viel uhr","welcher tag"],
              "flashlight":["taschenlampe","lampe"],"media_control":["lied","musik","song","pause","weiter","nächste","vorherige","abspielen"],
              "open_app":["öffne","starte","app"],"calculate":["mal","plus","minus","geteilt","rechne","kostet","wurzel","prozent"],
              "get_calendar_events":["termin","kalender"],"add_task":["aufgabe","task","einkaufsliste","erinner"],"add_note":["notiz","merk"]}
        ql = q.lower(); pick = [t for t in tools if any(k in ql for k in kw.get(t["function"]["name"], []))]
        return native(SYS_MIN, q, tool_subset=pick or None) if pick else tok.apply_chat_template([{"role":"system","content":SYS_MIN},{"role":"user","content":q}], tokenize=False, add_generation_prompt=True)
    run("V3 V1 + keyword tool retrieval", sub)
