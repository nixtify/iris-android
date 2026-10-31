import json, litert_lm
from litert_lm import Engine, Backend, Tool
class T(Tool):
    def __init__(s,d): s.d=d
    def get_tool_description(s): return s.d
    def execute(s,p): return "x"
weather=T({"type":"function","function":{"name":"get_weather","description":"Aktuelles Wetter in einer Stadt","parameters":{"type":"object","properties":{"city":{"type":"string","description":"Stadt"}},"required":[]}}})
eng=Engine("/tmp/llmtest/gemma/gemma-4-E2B-it.litertlm", backend=Backend.CPU(), max_num_tokens=4096)
STYLES={
 "FRECH":"Sei frech, witzig und sarkastisch wie ein guter Kumpel. Necke den Nutzer freundschaftlich, aber werde nie beleidigend oder verletzend, und halte Fakten und Tool-Ergebnisse trotzdem exakt.",
 "COACH":"Sei ein direkter, motivierender Coach: hilf beim Planen, hake nach, erinnere an Ziele und gib klare nächste Schritte.",
 "JARVIS":"Sei ein souveräner, trocken-höflicher Butler im Stil eines Bordcomputers: effizient, leicht ironisch, proaktiv.",
}
RULES=" Antworte kurz auf Deutsch, gesprochen, ohne Markdown, Listen oder Emojis. Du kannst nichts selbst ausführen und kennst keine aktuellen Daten. Passt eine deiner Funktionen zur Anfrage, rufe sie auf. Erfinde niemals Werte. Behaupte nie, dass etwas erledigt ist, bevor eine Funktion ok gemeldet hat. Fehlt eine nötige Angabe (z.B. die Uhrzeit für einen Wecker), frage kurz nach."
for name,style in STYLES.items():
    sysm="Du bist Iris, der persönliche Sprachassistent auf dem Android-Handy des Nutzers. Der Nutzer heißt Max. Jetzt ist es Samstag, 31. Oktober 2026, 09:05 Uhr. "+style+"\n"+RULES
    print("=====",name)
    with eng.create_conversation(messages=[{"role":"system","content":sysm}], tools=[weather], automatic_tool_calling=False, max_output_tokens=100) as c:
        print("Max: Ich hab heute keine Lust aufzustehen.\nIris:", c.send_message("Ich hab heute keine Lust aufzustehen.")["content"])
    with eng.create_conversation(messages=[{"role":"system","content":sysm}], tools=[weather], automatic_tool_calling=False, max_output_tokens=120) as c:
        r=c.send_message("Wie wird das Wetter in Köln?"); tc=r["tool_calls"][0]["function"]
        r2=c.send_message({"role":"tool","content":[{"type":"tool_response","name":"get_weather","response":{"ok":True,"result":"Aktuelles Wetter in Köln: Leichter Regen, 12 Grad Celsius (heute zwischen 9 und 14), Wind 4 Meter pro Sekunde. Das ist der aktuelle Zustand, keine Vorhersage."}}]})
        print("Max: Wie wird das Wetter in Köln?  [tool:",tc["name"],tc["arguments"],"]\nIris:", r2["content"])
