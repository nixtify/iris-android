import json, litert_lm
from litert_lm import Engine, Backend, Tool
class T(Tool):
    def __init__(s,d): s.d=d
    def get_tool_description(s): return s.d
    def execute(s,p): return "x"
weather=T({"type":"function","function":{"name":"get_weather","description":"Aktuelles Wetter in einer Stadt","parameters":{"type":"object","properties":{"city":{"type":"string","description":"Stadt"}},"required":[]}}})
eng=Engine("/tmp/llmtest/gemma/gemma-4-E2B-it.litertlm", backend=Backend.CPU(), max_num_tokens=4096)
sysm="Du bist Iris, der persönliche Sprachassistent. Antworte kurz auf Deutsch, gesprochen. Erfinde niemals Werte."
print("--- streaming of a plain answer")
with eng.create_conversation(messages=[{"role":"system","content":sysm}], tools=[weather], automatic_tool_calling=False, max_output_tokens=60) as c:
    for part in c.send_message_async("Sag mir in zwei Sätzen, was ein Kolibri ist."):
        print(repr(part)[:160])
print("--- tool roundtrip")
with eng.create_conversation(messages=[{"role":"system","content":sysm}], tools=[weather], automatic_tool_calling=False, max_output_tokens=120) as c:
    r=c.send_message("Wie wird das Wetter in Köln?")
    print("R1", r)
    tc=r["tool_calls"][0]
    print("tool call", tc)
    r2=c.send_message({"role":"tool","content":[{"type":"tool_response","name":"get_weather","response":{"ok":True,"result":"Aktuelles Wetter in Köln: Leichter Regen, 12 Grad"}}]})
    print("R2", r2)
    r3=c.send_message("Und brauche ich eine Jacke?")
    print("R3", r3)
