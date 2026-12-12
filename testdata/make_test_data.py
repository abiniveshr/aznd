#!/usr/bin/env python3
"""Generate an aznd "Manage data" import package (format "aznd-data", formatVersion 1).

Scale 1 reproduces the screenshot harness data (Env + WorkoutFakes + HomeFakes) with dates relative
to now. --scale N floods it: N times more workout sessions spread over the past 3*N weeks, plus many
more bodyweight readings, food entries and streak saved days. Deterministic for a given --seed
(and --now). Standard library only.

  python3 make_test_data.py                      # writes sample_data.json and flood_data_x20.json
  python3 make_test_data.py --scale 5 --out x5.json --seed 7
"""
import argparse
import json
import os
import random
import time
from datetime import datetime, timedelta, timezone

DAY = 86_400_000
HOUR = 3_600_000

# Exercise refs exactly as the app writes them (seedKey, name, type, muscles ...).
def _ex(key, name, primary, secondary):
    return {"seedKey": key, "name": name, "type": "WEIGHTED", "primaryMuscle": primary,
            "secondaryMuscles": secondary, "bodyweightShare": 1, "isCustom": False}

EXERCISES = {
    "Barbell Bench Press": _ex("barbell-bench-press", "Barbell Bench Press", "CHEST", ["TRICEPS", "FRONT_DELTS", "UPPER_CHEST"]),
    "Overhead Press": _ex("overhead-press", "Overhead Press", "FRONT_DELTS", ["SIDE_DELTS", "TRICEPS", "TRAPS", "UPPER_CHEST", "ROTATOR_CUFF"]),
    "Triceps Pushdown": _ex("triceps-pushdown", "Triceps Pushdown", "TRICEPS", []),
    "Barbell Row": _ex("barbell-row", "Barbell Row", "UPPER_BACK", ["LATS", "REAR_DELTS", "BICEPS", "LOWER_BACK", "TRAPS"]),
    "Lat Pulldown": _ex("lat-pulldown", "Lat Pulldown", "LATS", ["BICEPS", "BRACHIALIS", "UPPER_BACK", "REAR_DELTS"]),
    "Barbell Curl": _ex("barbell-curl", "Barbell Curl", "BICEPS", ["BRACHIALIS", "FOREARMS"]),
    "Back Squat": _ex("back-squat", "Back Squat", "QUADS", ["GLUTES", "ADDUCTORS", "HAMSTRINGS", "LOWER_BACK", "ABS"]),
    "Romanian Deadlift": _ex("romanian-deadlift", "Romanian Deadlift", "HAMSTRINGS", ["GLUTES", "LOWER_BACK", "ADDUCTORS", "FOREARMS"]),
    "Leg Press": _ex("leg-press", "Leg Press", "QUADS", ["GLUTES", "HAMSTRINGS", "ADDUCTORS"]),
    "Standing Calf Raise": _ex("standing-calf-raise", "Standing Calf Raise", "CALVES", []),
}

PUSH = ["Barbell Bench Press", "Overhead Press", "Triceps Pushdown"]
PULL = ["Barbell Row", "Lat Pulldown", "Barbell Curl"]
LEG = ["Back Squat", "Romanian Deadlift", "Leg Press", "Standing Calf Raise"]
PLAN = {"Push Day": (PUSH, 8, 12), "Pull Day": (PULL, 8, 12), "Leg Day": (LEG, 6, 10)}

MEALS = [
    ("Oats", 400, 14, 66, 8), ("Rice bowl", 650, 32, 95, 14), ("Yogurt", 200, 12, 18, 8),
    ("Chicken wrap", 520, 38, 48, 18), ("Banana", 105, 1, 27, 0), ("Eggs on toast", 430, 26, 30, 22),
    ("Dal and roti", 580, 24, 85, 15), ("Paneer curry", 610, 28, 40, 36), ("Protein shake", 160, 30, 6, 2),
    ("Peanut butter sandwich", 380, 15, 36, 20), ("Fruit salad", 140, 2, 34, 1), ("Pasta", 560, 20, 100, 9),
]
NUTRIENTS = ["vit_c", "vit_a", "fiber", "ca", "fe", "mg", "b12", "zn"]
REMARKS = ["Morning walk", "Evening stroll", "Walked to the library", "Short one today", "Long loop by the lake",
           "Rainy but did it", "With friends", "Podcast walk"]


class Refs:
    """Per-section exercise reference list, indexed in order of first use (like the app's export)."""
    def __init__(self):
        self.index = {}
        self.items = []

    def of(self, name):
        if name not in self.index:
            self.index[name] = len(self.items)
            self.items.append(EXERCISES[name])
        return self.index[name]


def r1(x):
    return round(x, 2)


def build(scale, seed, now_ms):
    rng = random.Random(seed)
    flood = scale > 1
    weeks = 3 * scale
    modules = {}

    # ---- saved workouts (routines)
    refs = Refs()
    routines, rid = [], 0
    # the harness saves Push, Pull, then Leg; the app exports them sorted by name
    for name in sorted(PLAN):
        exs, lo, hi = PLAN[name]
        rows, pos = [], 0
        for e in exs:
            for _ in range(3):
                rid += 1
                rows.append({"id": rid, "position": pos, "exercise": refs.of(e), "kind": "NORMAL",
                             "targetMin": lo, "targetMax": hi})
                pos += 1
        routines.append({"name": name, "rows": rows})
    modules["workout_routines"] = {"version": 1, "count": len(routines),
                                   "data": {"exercises": refs.items, "routines": routines}}

    # ---- workout history
    sessions = []  # (workoutName, startedAt, finishedAt, [(exercise, reps, weight, rpe)])
    for w in range(weeks):
        for name, extra in (("Push Day", 0), ("Pull Day", DAY)):
            exs = PLAN[name][0]
            start = now_ms - (weeks - w) * 7 * DAY + extra
            cycle = w % 12 if flood else w            # creep up for 12 weeks, then reset (deload)
            sets = []
            pos = 0
            for ph, e in enumerate(exs):
                for _ in range(3):
                    weight = 40.0 + 20 * ph + 2.5 * cycle
                    reps = 8 + pos % 3
                    rpe = 7.5
                    if flood:
                        reps = max(5, reps + rng.choice([-1, 0, 0, 1]))
                        rpe = rng.choice([7.0, 7.5, 8.0, 8.5, 9.0])
                    sets.append((e, reps, weight, rpe))
                    pos += 1
            if flood:
                start += rng.randint(-2 * HOUR, 3 * HOUR)
            sessions.append((name, start, start + 3_000_000 + (rng.randint(0, 20) * 60_000 if flood else 0), sets))
    legs = scale  # one at scale 1: today, no duration (exactly as the harness)
    for k in range(legs):
        start = now_ms - k * (weeks * 7 * DAY // max(legs, 1)) - (rng.randint(0, 2 * DAY) if flood and k else 0)
        base_w = 100.0 - (2.5 * min(k, 8) if flood else 0)
        sets = []
        for e in LEG:
            for _ in range(3):
                sets.append((e, 8 if not flood else rng.choice([6, 8, 8, 10]),
                             base_w if not flood else base_w + rng.choice([0, 0, 2.5, 5]), 8.0))
        dur = 0 if k == 0 else 3_300_000 + rng.randint(0, 30) * 60_000
        sessions.append(("Leg Day", start, start + dur, sets))
    sessions.sort(key=lambda s: s[1])

    refs = Refs()
    legacy, logged, set_id = [], [], 0
    for i, (name, start, end, sets) in enumerate(sessions, 1):
        lo, hi = PLAN[name][1], PLAN[name][2]
        legacy.append({"id": i, "workoutName": name, "startedAt": start, "finishedAt": end, "sets": [
            {"exerciseName": e, "mode": "REPS", "value": reps, "weight": r1(wt), "rpe": rpe, "orderIndex": o}
            for o, (e, reps, wt, rpe) in enumerate(sets)]})
        lsets = []
        for o, (e, reps, wt, rpe) in enumerate(sets):
            set_id += 1
            lsets.append({"id": set_id, "position": o, "exercise": refs.of(e), "kind": "NORMAL",
                          "targetMin": lo, "targetMax": hi, "weightKg": r1(wt), "reps": reps, "rpe": rpe})
        logged.append({"empty": False, "workoutName": name, "startedAt": start, "finishedAt": end,
                       "bodyweightKg": 75, "legacySessionId": i, "sets": lsets})
    modules["workout_history"] = {"version": 1, "count": len(legacy), "data": {
        "exercises": refs.items, "sessions": legacy, "loggedSessions": logged}}

    # ---- streak (+ saved days when flooding; check-ins are not part of the export format)
    today = datetime.fromtimestamp(now_ms / 1000).date()
    span = 2 + 15 * (scale - 1)
    start_date = today - timedelta(days=span)
    breaks = []
    saved = []
    if flood:
        breaks = [(start_date + timedelta(days=d)).isoformat() for d in sorted(rng.sample(range(5, span - 2), max(1, scale // 4)))]
        count = 0
        for d in range(span + 1):
            day = start_date + timedelta(days=d)
            if day.isoformat() in breaks:
                count = 0
                continue
            count += 1
            if rng.random() < 0.55:
                saved.append({"streakName": "Daily walk", "streakStartDate": start_date.isoformat(),
                              "date": day.isoformat(), "remark": rng.choice(REMARKS),
                              "streakCountAtSave": count,
                              "savedAt": int(datetime(day.year, day.month, day.day, 20, 0).timestamp() * 1000)})
    modules["streaks"] = {"version": 1, "count": 1, "data": {"streaks": [{
        "name": "Daily walk", "startDate": start_date.isoformat(), "milestones": "10,25,50,100,200,300,400,500,1000",
        "trackMode": "auto", "breaks": breaks}]}}
    if saved:
        modules["streak_saved_days"] = {"version": 1, "count": len(saved), "data": {"savedDays": saved}}

    # ---- bodyweight
    if not flood:
        weights = [{"measuredAt": now_ms - 7 * DAY, "weightKg": 81}, {"measuredAt": now_ms, "weightKg": 80}]
    else:
        n = 2 + 6 * (scale - 1)
        total = weeks * 7 * DAY
        weights, kg = [], 86.0
        for i in range(n):
            at = now_ms - total + int(total * i / (n - 1)) + rng.randint(-3 * HOUR, 3 * HOUR) * (0 < i < n - 1)
            kg += rng.uniform(-0.35, 0.2) + (80.0 - kg) * 0.02
            weights.append({"measuredAt": at, "weightKg": r1(kg)})
        weights[-1] = {"measuredAt": now_ms, "weightKg": 80}
    modules["bodyweight"] = {"version": 1, "count": len(weights), "data": {"weights": weights}}

    # ---- food log
    entries = []
    if not flood:
        for i, (name, kcal) in enumerate([("Oats", 400), ("Rice bowl", 650), ("Yogurt", 200)]):
            entries.append({"eatenAt": now_ms - i * HOUR, "name": name, "calories": kcal, "proteinG": 30, "carbsG": 60,
                            "fatG": 15, "nutrients": [{"nutrientId": "vit_a", "amount": 300, "source": "FOOD"},
                                                       {"nutrientId": "vit_c", "amount": 40, "source": "FOOD"}]})
    else:
        days = 7 * scale
        for d in range(days):
            day_start = datetime.fromtimestamp(now_ms / 1000).replace(hour=0, minute=0, second=0, microsecond=0) - timedelta(days=d)
            day_ms = int(day_start.timestamp() * 1000)
            hours = sorted(rng.sample([7, 8, 9, 12, 13, 15, 17, 19, 20, 21], rng.randint(3, 5)))
            for h in hours:
                at = day_ms + h * HOUR + rng.randint(0, 59) * 60_000 + rng.randint(1, 999)
                if at > now_ms:
                    continue
                name, kcal, p, c, f = rng.choice(MEALS)
                k = rng.uniform(0.85, 1.2)
                nutr = [{"nutrientId": nid, "amount": r1(rng.uniform(5, 300)), "source": "FOOD"}
                        for nid in sorted(rng.sample(NUTRIENTS, rng.randint(2, 5)))]
                entries.append({"eatenAt": at, "name": name, "calories": round(kcal * k), "proteinG": r1(p * k),
                                "carbsG": r1(c * k), "fatG": r1(f * k), "nutrients": nutr})
        entries.sort(key=lambda e: e["eatenAt"])
    entries.sort(key=lambda e: e["eatenAt"])
    modules["food_log"] = {"version": 2, "count": len(entries), "data": {"entries": entries}}

    return {"format": "aznd-data", "formatVersion": 1, "exportedAt": now_ms, "modules": modules}


def write(path, scale, seed, now_ms):
    pkg = build(scale, seed, now_ms)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(pkg, fh, indent=1, ensure_ascii=False)
        fh.write("\n")
    counts = {k: v["count"] for k, v in pkg["modules"].items()}
    print(f"{path}: scale {scale}, seed {seed} -> {counts}")


def main():
    here = os.path.dirname(os.path.abspath(__file__))
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--scale", type=int, help="1 = harness data, N = flood (default: write both bundled files)")
    ap.add_argument("--seed", type=int, default=1234, help="random seed (default 1234)")
    ap.add_argument("--out", help="output file (default sample_data.json / flood_data_xN.json next to this script)")
    ap.add_argument("--now", type=int, help="override 'now' in epoch milliseconds (default: current time)")
    a = ap.parse_args()
    now_ms = a.now if a.now is not None else int(time.time() * 1000)
    if a.scale is None:
        write(os.path.join(here, "sample_data.json"), 1, a.seed, now_ms)
        write(os.path.join(here, "flood_data_x20.json"), 20, a.seed, now_ms)
        return
    if a.scale < 1:
        ap.error("--scale must be >= 1")
    out = a.out or os.path.join(here, "sample_data.json" if a.scale == 1 else f"flood_data_x{a.scale}.json")
    write(out, a.scale, a.seed, now_ms)


if __name__ == "__main__":
    main()
