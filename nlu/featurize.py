"""The feature definition, shared by training (Python) and the app (Kotlin, IntentClassifier.kt). Keep both in step.

normalize: lowercase, every character that is not a letter or digit becomes a space, runs of spaces collapse.
features per sentence: for each word w, character n-grams (n = 2..5) of " w " (padded with one space each side);
the word itself as "w:<word>"; and word pairs as "b:<w1>_<w2>".
"""
import re

_NON = re.compile(r"[^0-9a-zäöüßà-ÿ]+")


def normalize(text: str) -> str:
    return _NON.sub(" ", text.lower()).strip()


def features(text: str):
    words = normalize(text).split(" ")
    words = [w for w in words if w]
    out = []
    for w in words:
        s = " " + w + " "
        for n in range(2, 6):
            for i in range(len(s) - n + 1):
                out.append(s[i:i + n])
        out.append("w:" + w)
    for a, b in zip(words, words[1:]):
        out.append("b:" + a + "_" + b)
    return out
