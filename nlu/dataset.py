"""Assembles the training rows. Used by train.py (final model) and rounds.py (walk-forward evaluation)."""
import glob, importlib.util, os, collections, zlib
from featurize import normalize
from labels import remap, refine_smalltalk
from curated_good import GOOD as BASE_GOOD
from curated_extra import EXTRA
from degrade import bad_variants

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
D = os.path.join(ROOT, "nlu/data/")


def read(name):
    path = os.path.join(D, name)
    if not os.path.exists(path): return []
    out = []
    for l in open(path, encoding="utf-8"):
        l = l.rstrip("\n")
        if l and "\t" in l:
            a, b = l.split("\t", 1); out.append((refine_smalltalk(remap(a, b), b), b))
    return out


def load_rounds():
    """[(number, GOOD dict)] from nlu/rounds/roundN.py in order."""
    rounds = []
    for p in sorted(glob.glob(os.path.join(ROOT, "nlu/rounds/round*.py")), key=lambda x: int(''.join(c for c in os.path.basename(x) if c.isdigit()))):
        n = int(''.join(c for c in os.path.basename(p) if c.isdigit()))
        spec = importlib.util.spec_from_file_location(f"round{n}", p); m = importlib.util.module_from_spec(spec); spec.loader.exec_module(m)
        rounds.append((n, m.GOOD))
    return rounds


def expand(good_dict, seed_tag, held=frozenset(), extra=None):
    """good + damaged rows from a GOOD dict: [(label, text, weight, kind, lang)]. `smalltalk` is split into its sub-labels first,
    so damaged copies inherit the label of the clean sentence they came from."""
    rows = []
    for label, langs in good_dict.items():
        for lang, good in langs.items():
            good = list(good) + (list(extra.get(label, {}).get(lang, [])) if extra else [])
            good = [g for g in good if normalize(g) not in held]
            groups = collections.defaultdict(list)
            for g in good: groups[refine_smalltalk(label, g)].append(g)
            for lab, gs in groups.items():
                bad = [b for b in bad_variants(gs, 20, seed=zlib.crc32(f"{lab}|{lang}|{seed_tag}".encode()) & 0xFFFF) if normalize(b) not in held]
                rows += [(lab, g, 1.0, "good", lang) for g in gs] + [(lab, b, 0.5, "bad", lang) for b in bad]
    return rows


def build_training(upto_round=None, held=frozenset()):
    """Everything the model trains on: older templates (0.5), curated round 0 (+extras), rounds 1..upto_round, real spoken (4.0)."""
    rows = [(l, t, 0.5, "template", "") for l, t in read("train.tsv")]
    rows += expand(BASE_GOOD, 5, held, EXTRA)
    for n, g in load_rounds():
        if upto_round is None or n <= upto_round:
            rows += expand(g, 100 + n, held)
    import grammar_gen, lex_gen
    # Sentence shapes (grammar) and word breadth (lexicon): useful variety, but generated, so they count less than hand-written rounds.
    rows += [(l, t, 0.6, "gram", lang) for l, t, lang in grammar_gen.generate() if normalize(t) not in held]
    rows += [(l, t, 0.6, "lex", lang) for l, t, lang in lex_gen.generate() if normalize(t) not in held]
    # Personal speech samples are not part of the public tree: a missing file adds nothing.
    rows += [(l, t, 4.0, "real", "") for l, t in read("real.tsv")]
    # Speech-to-text garbles of recorded commands (optional file, not part of the public tree); never anything from the held-out sets.
    rows += [(l, t, 3.0, "garble", "") for l, t in read("stt_garble.tsv") if normalize(t) not in held]
    return [(refine_smalltalk(r[0], r[1]),) + tuple(r[1:]) if r[3] in ("gram", "lex") else r for r in rows]
