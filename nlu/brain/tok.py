"""Unigram tokenizer over a PRUNED piece table, used identically in training (here) and in the app (Kotlin Tokenizer.kt).
Input text is NFKC-normalised and lower-cased, split on whitespace; every word gets the '▁' prefix and is segmented by Viterbi (best total score)."""
import json, unicodedata

SPECIAL = ["<s>", "<pad>", "</s>", "<unk>"]


def norm(text: str) -> str:
    return " ".join(unicodedata.normalize("NFKC", text).lower().split())


class Unigram:
    def __init__(self, pieces):          # pieces: list of [piece, score]; ids = list index
        self.pieces = pieces
        self.id = {p: i for i, (p, _) in enumerate(pieces)}
        self.score = [s for _, s in pieces]
        self.maxlen = max(len(p) for p, _ in pieces)
        self.unk = self.id["<unk>"]

    @classmethod
    def load(cls, path):
        return cls(json.load(open(path, encoding="utf-8")))

    def encode_word(self, w):
        s = "▁" + w; n = len(s)
        best = [-1e18] * (n + 1); back = [0] * (n + 1); best[0] = 0.0
        for i in range(n):
            if best[i] <= -1e17: continue
            for j in range(i + 1, min(n, i + self.maxlen) + 1):
                pid = self.id.get(s[i:j])
                if pid is None: continue
                v = best[i] + self.score[pid]
                if v > best[j]: best[j] = v; back[j] = i
            # unknown single character: allowed as <unk> with a heavy penalty so known pieces win
            if best[i] - 100.0 > best[i + 1]: best[i + 1] = best[i] - 100.0; back[i + 1] = i
        ids = []; j = n
        while j > 0:
            i = back[j]; ids.append(self.id.get(s[i:j], self.unk)); j = i
        return ids[::-1]

    def encode(self, text):
        ids = []
        for w in norm(text).split(): ids += self.encode_word(w)
        return ids
