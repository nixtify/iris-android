import json, re, time, torch
from transformers import AutoTokenizer, AutoModelForCausalLM
torch.set_num_threads(4)
name = "Qwen/Qwen2.5-1.5B-Instruct"
tok = AutoTokenizer.from_pretrained(name); model = AutoModelForCausalLM.from_pretrained(name, dtype=torch.bfloat16)
EOS = tok.convert_tokens_to_ids("<|im_end|>")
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
import sys
RULES = {
 "R1": "Du bist Iris, ein deutschsprachiger Sprachassistent auf einem Android-Handy. Jetzt ist es Samstag, 31. Oktober 2026, 09:05 Uhr. Antworte kurz auf Deutsch. Für Wetter, Uhrzeit, Wecker, Timer, Apps, Musik, Taschenlampe, Rechnen, Kalender, Notizen und Aufgaben MUSST du das passende Tool aufrufen. Erfinde niemals Werte.",
 "R2": "Du bist Iris, ein deutschsprachiger Sprachassistent auf einem Android-Handy. Jetzt ist es Samstag, 31. Oktober 2026, 09:05 Uhr. Antworte kurz auf Deutsch. Du kannst nichts selbst ausführen und kennst keine aktuellen Daten. Passt eines der Tools unten zur Anfrage, MUSST du es aufrufen und antwortest NUR mit dem Tool-Aufruf, ohne eigenen Text. Erfinde niemals Werte. Fehlt eine nötige Angabe, frage kurz nach.",
 "R3": "Du bist Iris, die freundliche Sprachassistentin von Max auf einem Android-Handy. Jetzt ist es Samstag, 31. Oktober 2026, 09:05 Uhr. Antworte kurz auf Deutsch. Du kannst nichts selbst ausführen und kennst keine aktuellen Daten. Passt eines der Tools unten zur Anfrage, MUSST du es aufrufen und antwortest NUR mit dem Tool-Aufruf, ohne eigenen Text. Erfinde niemals Werte. Fehlt eine nötige Angabe, frage kurz nach.",
}
NOTOOLS = " Du hast gerade keine Tools. Kann der Nutzer etwas nur über ein Tool erreichen, sage ehrlich, dass du das so nicht kannst."
variant = sys.argv[1]
def system_for(d):
    tail = d["system"][d["system"].find("\n\n# Tools"):] if "# Tools" in d["system"] else ""
    return RULES[variant] + (tail if tail else NOTOOLS)
ok=0; tot=0; secs=0; maxp=0
print("VARIANT", variant, flush=True)
for d in data:
    q=d["q"]; p=f"<|im_start|>system\n{system_for(d)}<|im_end|>\n<|im_start|>user\n{q}<|im_end|>\n<|im_start|>assistant\n"
    ids=tok(p,return_tensors="pt"); maxp=max(maxp,ids.input_ids.shape[1]); t=time.time()
    with torch.no_grad(): o=model.generate(**ids,max_new_tokens=100,do_sample=False,eos_token_id=EOS)
    out=tok.decode(o[0][ids.input_ids.shape[1]:]).replace("<|im_end|>","").strip(); secs+=time.time()-t
    m=re.search(r'<tool_call>\s*(\{.*?\})\s*(?:</tool_call>|$)',out,re.S); call=None; args=None
    if m:
        try: j=json.loads(m.group(1)); call=j.get("name"); args=j.get("arguments")
        except Exception: call="MALFORMED"
    exp=expected[q]; good=(call==exp); ok+=good; tot+=1
    print(f"[{'OK ' if good else 'BAD'}] {q} offered={d['tools']} -> call={call} args={args} | {('' if call else out[:100])!r}",flush=True)
print(f"\nRESULT {ok}/{tot} correct; longest prompt {maxp} tokens; avg {secs/tot:.1f}s per generation (CPU bf16, this machine)")
