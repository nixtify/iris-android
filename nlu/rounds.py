#!/usr/bin/env python3
"""Walk-forward evaluation. For round N: train on everything BEFORE round N, test on round N's good and damaged sentences
(unseen), print the score and the confusions, and only then do round N join the training set for round N+1.
Held out for good: blind.tsv, blind2.tsv, test.tsv (never trained on).   Usage: python nlu/rounds.py [N]"""
import collections, os, sys
sys.path.insert(0, os.path.dirname(__file__))
from dataset import build_training, load_rounds, expand, read, ROOT
from core import Model
from featurize import normalize

FOCUS = [("calendar_query", "anime_airing"), ("calendar_query", "school_timetable"), ("calendar_query", "calendar_create"), ("calendar_query", "day_overview"),
         ("school_next_lesson", "anime_next"), ("school_next_lesson", "music_next"), ("school_timetable", "anime_airing"), ("tasks_list", "calendar_query"),
         ("tasks_create", "calendar_create"), ("school_homework", "tasks_list"), ("school_room", "navigation"), ("timer_set", "alarm_set"),
         ("timer_cancel", "alarm_next"), ("music_pause", "flashlight_off"), ("anime_next", "anime_airing"), ("anime_behind", "anime_next")]


def main():
    only = int(sys.argv[1]) if len(sys.argv) > 1 else None
    held = {normalize(t) for n in ("test.tsv", "blind.tsv", "blind2.tsv", "blind3.tsv", "blind4.tsv") for _, t in read(n)}
    report = ["# Walk-forward rounds", "", "Each round is tested on sentences the model had never seen, before it trains on them.", ""]
    for n, good in load_rounds():
        if only and n != only: continue
        base = build_training(n - 1, held)
        rows = expand(good, 100 + n, held)
        m = Model(base)
        preds = m.predict([r[1] for r in rows])
        seen = {normalize(r[1]) for r in base}
        stats = collections.defaultdict(lambda: [0, 0]); conf = collections.Counter(); per = collections.defaultdict(lambda: [0, 0])
        novel = [0, 0]
        for (label, text, _, kind, lang), (got, p) in zip(rows, preds):
            if normalize(text) not in seen:
                novel[1] += 1; novel[0] += got == label
            stats[(kind, lang)][1] += 1; per[label][1] += 1
            if got == label: stats[(kind, lang)][0] += 1; per[label][0] += 1
            else: conf[(label, got)] += 1
        total = sum(v[0] for v in stats.values()); count = sum(v[1] for v in stats.values())
        line = f"Round {n}: trained on {len(base)} rows, tested on {count} new sentences: {total/count:.1%} right"
        parts = ", ".join(f"{k[0]} {k[1]} {v[0]/v[1]:.0%}" for k, v in sorted(stats.items()))
        dup = count - novel[1]
        extra = f"{dup} of {count} sentences ({dup/count:.0%}) were already in the training data in the same words; on the {novel[1]} truly new ones: {novel[0]/max(1,novel[1]):.1%} right"
        print(line); print("   ", parts); print("   ", extra)
        report += [f"## {line}", "", parts, "", extra, "", "Weakest functions (right/total):", ""]
        weak = sorted(per.items(), key=lambda kv: kv[1][0] / kv[1][1])[:10]
        for l, (a, b) in weak: report.append(f"- {l}: {a}/{b}")
        report += ["", "Most frequent mix-ups (expected -> got): count", ""]
        for (a, b), c in conf.most_common(12): report.append(f"- {a} -> {b}: {c}")
        report += ["", "Focus pairs (calendar vs anime vs school vs tasks vs music; errors in either direction):", ""]
        for a, b in FOCUS:
            c = conf[(a, b)] + conf[(b, a)]
            if c: report.append(f"- {a} <-> {b}: {c}")
        report.append("")
        print("   weakest:", ", ".join(f"{l} {a}/{b}" for l, (a, b) in weak[:6]))
        print("   mix-ups:", ", ".join(f"{a}->{b} {c}" for (a, b), c in conf.most_common(8)))
    out = os.path.join(ROOT, "nlu/rounds_report.md")
    prev = open(out, encoding="utf-8").read() if only and os.path.exists(out) else ""
    open(out, "w", encoding="utf-8").write("\n".join(report) + "\n" if not only else prev + "\n".join(report[3:]) + "\n")


if __name__ == "__main__":
    main()
