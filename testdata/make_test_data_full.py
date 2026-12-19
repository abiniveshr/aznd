#!/usr/bin/env python3
"""Generate testdata/sample_data_full.json: ~6 months of rich, realistic data for screenshot review.

Same import format as make_test_data.py ("aznd-data", formatVersion 1) but with a full spread: six saved workouts
(drop sets, a superset, warm-ups), ~26 weeks of logged sessions with progression / deloads / PRs, bodyweight and
time-held exercises, daily food logs with macros + micronutrients + supplement doses, bodyweight + body fat +
tape measurements, custom exercises / ingredients / supplements, macro goals + nutrition profile, and four streaks
with saved days and breaks. Deterministic for a given --seed and --now. Standard library only.

  python3 make_test_data_full.py                    # -> sample_data_full.json next to this script
  python3 make_test_data_full.py --now 1766000000000 --seed 7
"""
import argparse
import json
import os
import random
import time
from datetime import datetime, timedelta

DAY = 86_400_000
HOUR = 3_600_000
MIN = 60_000
HERE = os.path.dirname(os.path.abspath(__file__))
SEED_TXT = os.path.join(HERE, "..", "shared", "src", "commonMain", "composeResources", "files", "exercise_seed.txt")
TYPES = {"W": "WEIGHTED", "B": "BODYWEIGHT_REPS", "A": "ASSISTED_BODYWEIGHT", "T": "TIME_HELD"}


def slug(n):
    return "".join(c.lower() if c.isalnum() else "-" for c in n).strip("-").replace("--", "-")


def load_catalog():
    cat = {}
    for line in open(SEED_TXT, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        p = line.split("|")
        name, t, prim = p[0], p[1], p[2]
        sec = [m.upper() for m in p[3].split(",") if m] if len(p) > 3 else []
        share = int(p[4]) / 100 if len(p) > 4 and p[4] else 1
        cat[name] = {"seedKey": slug(name), "name": name, "type": TYPES[t], "primaryMuscle": prim.upper(),
                     "secondaryMuscles": sec, "bodyweightShare": share, "isCustom": False}
    return cat


CAT = load_catalog()
CUSTOM = {
    "Zercher Squat": {"seedKey": None, "name": "Zercher Squat", "type": "WEIGHTED", "primaryMuscle": "QUADS",
                      "secondaryMuscles": ["GLUTES", "ABS", "BICEPS"], "bodyweightShare": 1, "isCustom": True},
    "Tempo Push-Up": {"seedKey": None, "name": "Tempo Push-Up", "type": "BODYWEIGHT_REPS", "primaryMuscle": "CHEST",
                      "secondaryMuscles": ["TRICEPS", "FRONT_DELTS"], "bodyweightShare": 0.65, "isCustom": True},
}


def ex(name):
    return CAT.get(name) or CUSTOM[name]


class Refs:
    def __init__(self):
        self.index, self.items = {}, []

    def of(self, name):
        if name not in self.index:
            self.index[name] = len(self.items)
            self.items.append(ex(name))
        return self.index[name]


# ---- routine plan. Each exercise: (name, sets, lo, hi, start kg, kg gained per week, step, extras)
# extras: "drop" = add a drop set after the last set, "warm" = warm-up set first, "ss:<name>" = superset partner
PLAN = {
    "Push Day": [("Barbell Bench Press", 4, 5, 8, 62.5, 0.55, 2.5, "warm"), ("Overhead Press", 3, 6, 10, 37.5, 0.3, 1.25, ""),
                 ("Incline Dumbbell Press", 3, 8, 12, 22, 0.2, 2, ""), ("Lateral Raise", 3, 12, 15, 8, 0.1, 1, "drop"),
                 ("Triceps Pushdown", 3, 10, 15, 25, 0.25, 2.5, "ss:Skull Crusher")],
    "Pull Day": [("Deadlift", 3, 3, 6, 100, 0.9, 2.5, "warm"), ("Pull-Up", 4, 6, 10, 0, 0.12, 1.25, ""),
                 ("Barbell Row", 3, 6, 10, 55, 0.4, 2.5, ""), ("Face Pull", 3, 12, 20, 20, 0.2, 2.5, ""),
                 ("Barbell Curl", 3, 8, 12, 27.5, 0.2, 2.5, "drop")],
    "Leg Day": [("Back Squat", 4, 5, 8, 82.5, 0.7, 2.5, "warm"), ("Romanian Deadlift", 3, 8, 10, 70, 0.5, 2.5, ""),
                ("Leg Press", 3, 10, 15, 140, 1.4, 5, ""), ("Seated Leg Curl", 3, 10, 15, 40, 0.3, 2.5, "drop"),
                ("Standing Calf Raise", 4, 12, 20, 60, 0.5, 2.5, "")],
    "Upper Body": [("Incline Barbell Bench Press", 3, 6, 10, 52.5, 0.4, 2.5, "warm"), ("Chin-Up", 3, 6, 10, 0, 0.1, 1.25, ""),
                   ("Seated Cable Row", 3, 8, 12, 50, 0.4, 2.5, ""), ("Dip", 3, 8, 12, 0, 0.12, 1.25, ""),
                   ("Dumbbell Curl", 3, 10, 12, 14, 0.1, 1, "ss:Overhead Triceps Extension")],
    "Core & Mobility": [("Plank", 3, 45, 90, 0, 0, 1, "time"), ("Hanging Leg Raise", 3, 8, 15, 0, 0, 1, ""),
                        ("Ab Wheel Rollout", 3, 8, 12, 0, 0, 1, ""), ("Dead Hang", 2, 30, 60, 0, 0, 1, "time"),
                        ("Tempo Push-Up", 3, 8, 15, 0, 0, 1, "")],
    "Full Body Express": [("Zercher Squat", 3, 6, 8, 60, 0.4, 2.5, ""), ("Dumbbell Bench Press", 3, 8, 12, 28, 0.25, 2, ""),
                          ("Pendlay Row", 3, 8, 10, 55, 0.35, 2.5, ""), ("Walking Lunge", 2, 10, 12, 0, 0, 1, ""),
                          ("Push-Up", 2, 15, 25, 0, 0, 1, "")],
}
PLAN["Push Day"][4] = ("Triceps Pushdown", 3, 10, 15, 25, 0.25, 2.5, "ss:Skull Crusher")
SCHEDULE = {0: "Push Day", 1: "Pull Day", 3: "Leg Day", 4: "Upper Body", 5: "Core & Mobility"}  # Mon.. weekday()
WEEKS = 26

FOODS = {  # slot -> [(name, kcal, P, C, F, {nutrient: amount})]
    "breakfast": [
        ("Oats with banana and milk", 430, 17, 70, 9, {"fiber": 8, "ca": 280, "k": 720, "mg": 120, "b1": 0.5, "fe": 3, "zn": 2.5, "p": 420, "b2": 0.5, "vit_a": 90}),
        ("Masala omelette, 2 toast", 460, 27, 32, 24, {"b12": 1.8, "vit_d": 2.2, "choline": 340, "se": 45, "fe": 3.2, "ca": 140, "vit_a": 210, "b2": 0.8, "na": 760, "cholesterol": 380}),
        ("Idli sambar (4)", 340, 12, 64, 4, {"fiber": 6, "fe": 3.5, "k": 560, "mg": 90, "b9": 120, "vit_c": 14, "ca": 90, "na": 640}),
        ("Greek yogurt, berries, honey", 280, 22, 34, 6, {"ca": 250, "vit_c": 22, "b12": 1.1, "p": 300, "k": 380, "fiber": 4, "sugar_added": 8, "se": 14}),
        ("Poha with peanuts", 380, 9, 58, 12, {"fe": 4.5, "fiber": 4, "vit_e": 3, "b3": 4, "mg": 80, "vit_c": 12, "na": 420}),
        ("Protein pancakes (3)", 400, 32, 44, 10, {"ca": 220, "fe": 2.4, "b12": 1.2, "choline": 150, "fiber": 5, "sugar_added": 9, "na": 520}),
    ],
    "lunch": [
        ("Chicken rice bowl", 680, 46, 82, 15, {"b3": 18, "b6": 1.4, "se": 38, "p": 520, "k": 760, "vit_a": 120, "vit_c": 28, "mg": 110, "fiber": 5, "na": 880, "zn": 3.5}),
        ("Dal, 3 roti and sabzi", 620, 24, 96, 14, {"fiber": 14, "fe": 7.5, "b9": 220, "mg": 160, "k": 980, "zn": 4, "vit_c": 36, "vit_a": 280, "mn": 2.6, "na": 700, "ca": 130}),
        ("Paneer wrap", 560, 28, 52, 26, {"ca": 480, "b12": 1.4, "p": 460, "vit_a": 190, "fiber": 6, "na": 820, "sat_fat": 12, "zn": 3.2, "b2": 0.7}),
        ("Rajma chawal", 640, 22, 104, 12, {"fiber": 16, "fe": 6.8, "b9": 340, "k": 1120, "mg": 150, "mn": 2.4, "cu": 700, "p": 400, "vit_k": 22, "na": 620}),
        ("Egg fried rice", 600, 24, 86, 18, {"choline": 280, "se": 40, "vit_d": 1.8, "b12": 1.4, "fe": 3, "na": 940, "vit_a": 160, "cholesterol": 320}),
        ("Tuna sandwich and salad", 520, 38, 48, 18, {"vit_d": 4.5, "se": 90, "b12": 3.2, "omega3": 0.9, "b3": 14, "vit_k": 60, "vit_c": 24, "na": 880, "i": 40}),
    ],
    "snack": [
        ("Whey protein shake", 160, 30, 6, 2, {"ca": 160, "b12": 0.6, "p": 200, "k": 190, "na": 160}),
        ("Banana", 105, 1.3, 27, 0.4, {"k": 420, "b6": 0.4, "vit_c": 10, "mg": 32, "fiber": 3}),
        ("Peanut butter toast", 330, 13, 30, 19, {"vit_e": 4, "b3": 6, "mg": 80, "fiber": 5, "mn": 0.9, "na": 330}),
        ("Almonds and dates", 260, 7, 28, 14, {"vit_e": 8, "mg": 100, "ca": 90, "fiber": 6, "cu": 400, "k": 420, "mn": 0.8}),
        ("Fruit salad", 140, 2, 34, 1, {"vit_c": 70, "vit_a": 90, "k": 360, "fiber": 4, "b9": 40}),
        ("Sprouts chaat", 190, 12, 28, 3, {"fiber": 8, "vit_c": 22, "b9": 120, "fe": 3, "k": 460, "mg": 70, "vit_k": 18}),
    ],
    "dinner": [
        ("Grilled chicken, veg and quinoa", 640, 52, 54, 22, {"b3": 20, "b6": 1.6, "se": 44, "vit_k": 140, "vit_c": 60, "fiber": 9, "mg": 160, "k": 1100, "vit_a": 520, "p": 620, "fe": 4.2}),
        ("Paneer curry and 2 roti", 650, 30, 58, 32, {"ca": 520, "p": 480, "b12": 1.5, "vit_a": 340, "fiber": 7, "sat_fat": 16, "na": 860, "zn": 3.6}),
        ("Fish curry and rice", 600, 38, 72, 16, {"omega3": 1.2, "vit_d": 6, "b12": 4.8, "se": 62, "i": 60, "k": 840, "b3": 12, "na": 780, "p": 440}),
        ("Pasta arrabbiata", 560, 18, 98, 9, {"vit_c": 24, "fiber": 7, "vit_k": 22, "fe": 4, "b9": 160, "mn": 1.4, "na": 740, "vit_a": 120}),
        ("Masala dosa and chutney", 480, 11, 78, 13, {"fe": 3, "b9": 90, "fiber": 5, "na": 740, "vit_c": 8, "mg": 70}),
        ("Moong dal khichdi and curd", 520, 21, 82, 10, {"fiber": 9, "fe": 4.6, "b9": 260, "mg": 120, "k": 780, "ca": 200, "zn": 3, "vit_a": 90, "na": 540}),
    ],
}
CUSTOM_ING = [
    {"name": "Homemade protein bar", "caloriesPer100": 380, "proteinPer100": 28, "carbsPer100": 36, "fatPer100": 14, "servingG": 55,
     "nutrients": [{"nutrientId": "fiber", "amountPer100": 8}, {"nutrientId": "ca", "amountPer100": 120}, {"nutrientId": "mg", "amountPer100": 90}]},
    {"name": "Amul paneer", "caloriesPer100": 296, "proteinPer100": 18, "carbsPer100": 4, "fatPer100": 23, "servingG": 100,
     "nutrients": [{"nutrientId": "ca", "amountPer100": 480}, {"nutrientId": "vit_a", "amountPer100": 160}, {"nutrientId": "b12", "amountPer100": 0.9}]},
    {"name": "Roasted chana", "caloriesPer100": 364, "proteinPer100": 19, "carbsPer100": 61, "fatPer100": 6, "servingG": 30,
     "nutrients": [{"nutrientId": "fiber", "amountPer100": 17}, {"nutrientId": "fe", "amountPer100": 5}, {"nutrientId": "b9", "amountPer100": 440}]},
]
REMARKS = ["Morning walk by the lake", "Evening stroll after dinner", "Walked to the library", "Short one today", "Long loop, 9k steps",
           "Rainy but did it", "With friends", "Podcast walk", "Sunrise one", "Hit 12k steps", "Quick lap round campus"]


def r2(x):
    return round(x, 2)


def build(seed, now_ms):
    rng = random.Random(seed)
    now = datetime.fromtimestamp(now_ms / 1000)
    today = now.replace(hour=0, minute=0, second=0, microsecond=0)
    ms = lambda dt: int(dt.timestamp() * 1000)
    modules = {}

    # ---- saved workouts
    refs, routines, rid = Refs(), [], 0
    for name, exs in PLAN.items():
        rows, pos = [], 0
        for (e, n, lo, hi, *_rest) in exs:
            extra = _rest[3]
            for s in range(n):
                rid += 1
                top = rid
                rows.append({"id": rid, "position": pos, "exercise": refs.of(e), "kind": "NORMAL", "targetMin": lo, "targetMax": hi,
                             "tag": "WARMUP" if (s == 0 and extra == "warm") else None})
                pos += 1
                if s == n - 1 and extra == "drop":
                    rid += 1
                    rows.append({"id": rid, "position": 0, "exercise": refs.of(e), "kind": "DROP", "parentId": top,
                                 "targetMin": lo, "targetMax": hi + 4})
                if s == n - 1 and extra.startswith("ss:"):
                    rid += 1
                    rows.append({"id": rid, "position": 0, "exercise": refs.of(extra[3:]), "kind": "SUPERSET", "parentId": top,
                                 "targetMin": lo, "targetMax": hi})
        routines.append({"name": name, "rows": rows})
    modules["workout_routines"] = {"version": 1, "count": len(routines), "data": {"exercises": refs.items, "routines": routines}}

    # ---- history
    sessions = []
    start_day = today - timedelta(days=WEEKS * 7)
    d = start_day
    while d < today + timedelta(days=1):
        name = SCHEDULE.get(d.weekday())
        wk = (d - start_day).days // 7
        if name and not (rng.random() < 0.1 and d != today - timedelta(days=1)):
            begin = d.replace(hour=rng.choice([6, 7, 17, 18, 18, 19]), minute=rng.randint(0, 40))
            if ms(begin) < now_ms - HOUR:
                sessions.append((name, wk, begin))
        d += timedelta(days=1)
    bw_by_wk = lambda wk: 86.0 - wk * 0.24 + rng.uniform(-0.3, 0.3)
    logged, legacy, set_id = [], [], 0
    refs = Refs()
    for sid, (name, wk, begin) in enumerate(sessions, 1):
        deload = wk % 8 == 7
        sets_out, legacy_sets, pos = [], [], 0
        for (e, n, lo, hi, w0, gain, step, extra) in PLAN[name]:
            kind_t = CAT.get(e, CUSTOM.get(e))["type"]
            base = w0 + gain * wk
            if deload:
                base *= 0.88
            base = round(base / step) * step
            for s in range(n):
                set_id += 1
                top = set_id
                weight = base - (0.0 if s < n - 1 else step) if base else 0.0
                reps = max(lo, min(hi, hi - rng.choice([0, 1, 1, 2]) - (s if s > 1 else 0) // 2 + (1 if wk % 4 == 3 else 0)))
                rpe = min(10.0, 7.0 + s * 0.5 + rng.choice([0, 0, 0.5]) + (0.5 if wk % 8 == 6 else 0))
                row = {"id": set_id, "position": pos, "exercise": refs.of(e), "kind": "NORMAL", "targetMin": lo, "targetMax": hi,
                       "rpe": rpe, "restSec": None}
                tag = None
                if s == 0 and extra == "warm":
                    tag, weight, reps, row["rpe"] = "WARMUP", max(0.0, round(base * 0.6 / 2.5) * 2.5), hi, None
                if kind_t == "TIME_HELD":
                    row["durationSec"] = int(lo + (hi - lo) * min(1.0, wk / 22) + rng.randint(-4, 6)); row["rpe"] = None
                else:
                    row["reps"] = reps if kind_t != "BODYWEIGHT_REPS" or w0 or True else reps
                    if kind_t in ("BODYWEIGHT_REPS",) and e in ("Pull-Up", "Chin-Up", "Dip"):
                        row["reps"] = max(lo - 1, min(hi + 2, lo + wk // 5 - (s > 1) + rng.choice([-1, 0, 1])))
                        weight = round(max(0.0, (wk - 14) * 0.5) / 1.25) * 1.25 if wk > 14 else 0.0
                    if kind_t == "BODYWEIGHT_REPS" and w0 == 0 and e not in ("Pull-Up", "Chin-Up", "Dip"):
                        weight = 0.0
                        row["reps"] = max(lo, min(hi, lo + wk // 3 + rng.choice([-1, 0, 1]) - (s > 0)))
                    row["weightKg"] = r2(weight) if weight else (0.0 if kind_t != "TIME_HELD" else None)
                row["tag"] = tag
                sets_out.append(row)
                pos += 1
                legacy_sets.append({"exerciseName": e, "mode": "REPS", "value": row.get("reps") or row.get("durationSec") or 0,
                                    "weight": row.get("weightKg") or 0.0, "rpe": row.get("rpe"), "orderIndex": len(legacy_sets)})
                if s == n - 1 and extra == "drop":
                    set_id += 1
                    dw = round(base * 0.7 / 1.25) * 1.25
                    sets_out.append({"id": set_id, "position": 0, "exercise": refs.of(e), "kind": "DROP", "parentId": top, "targetMin": lo,
                                     "targetMax": hi + 4, "weightKg": r2(dw), "reps": hi + 3, "rpe": 9.5})
                    legacy_sets.append({"exerciseName": e, "mode": "REPS", "value": hi + 3, "weight": r2(dw), "rpe": 9.5, "orderIndex": len(legacy_sets)})
                if s == n - 1 and extra.startswith("ss:"):
                    partner = extra[3:]
                    set_id += 1
                    pw = round((CAT[partner]["type"] == "WEIGHTED") * (base * 0.6) / 1.25) * 1.25
                    sets_out.append({"id": set_id, "position": 0, "exercise": refs.of(partner), "kind": "SUPERSET", "parentId": top,
                                     "targetMin": lo, "targetMax": hi, "weightKg": r2(pw), "reps": hi - 1, "rpe": 8.0})
                    legacy_sets.append({"exerciseName": partner, "mode": "REPS", "value": hi - 1, "weight": r2(pw), "rpe": 8.0, "orderIndex": len(legacy_sets)})
        dur = int((48 + rng.randint(0, 32)) * MIN)
        start, end = ms(begin), ms(begin) + dur
        legacy.append({"id": sid, "workoutName": name, "startedAt": start, "finishedAt": end, "sets": legacy_sets})
        logged.append({"empty": False, "workoutName": name, "startedAt": start, "finishedAt": end,
                       "bodyweightKg": r2(bw_by_wk(wk)), "legacySessionId": sid, "sets": sets_out})
    # strip None-valued keys so the JSON stays tidy
    for s in logged:
        s["sets"] = [{k: v for k, v in row.items() if v is not None} for row in s["sets"]]
    for s in logged:
        for row in s["sets"]:
            if "weightKg" not in row and "durationSec" not in row:
                row["weightKg"] = 0.0
    # one freestyle (empty-workout) session yesterday
    fs = ms((today - timedelta(days=2)).replace(hour=12, minute=15))
    set_id += 1
    logged.append({"empty": True, "workoutName": None, "startedAt": fs, "finishedAt": fs + 31 * MIN, "bodyweightKg": 80.4,
                   "legacySessionId": None, "sets": [
                       {"id": set_id, "position": 0, "exercise": refs.of("Dumbbell Curl"), "kind": "NORMAL", "weightKg": 14.0, "reps": 12, "rpe": 8.0},
                       {"id": set_id + 1, "position": 1, "exercise": refs.of("Dumbbell Curl"), "kind": "NORMAL", "weightKg": 14.0, "reps": 11, "rpe": 8.5},
                       {"id": set_id + 2, "position": 2, "exercise": refs.of("Cable Crossover"), "kind": "NORMAL", "weightKg": 15.0, "reps": 15, "rpe": 8.0}]})
    modules["workout_history"] = {"version": 1, "count": len(legacy) + 1, "data": {
        "exercises": refs.items, "sessions": legacy, "loggedSessions": logged}}
    modules["custom_exercises"] = {"version": 1, "count": len(CUSTOM), "data": {"exercises": list(CUSTOM.values())}}

    # ---- streaks (+ saved days)
    streak_defs = [("Daily walk", 160, "auto", "Move every day.", [31, 77, 118]), ("No added sugar", 74, "check_in", "Sweet tooth, meet discipline.", [22]),
                   ("Read 20 pages", 41, "auto", None, []), ("Morning stretch", 12, "check_in", "Ten minutes, no phone.", [])]
    streaks, saved = [], []
    for name, ago, mode, quote, brk in streak_defs:
        sd = today.date() - timedelta(days=ago)
        breaks = [(sd + timedelta(days=b)).isoformat() for b in brk]
        streaks.append({"name": name, "startDate": sd.isoformat(), "quote": quote, "milestones": "7,14,30,60,100,200,300,365",
                        "trackMode": mode, "breaks": breaks})
        count = 0
        for off in range(ago + 1):
            day = sd + timedelta(days=off)
            if day.isoformat() in breaks:
                count = 0
                continue
            count += 1
            if rng.random() < (0.5 if name == "Daily walk" else 0.35):
                saved.append({"streakName": name, "streakStartDate": sd.isoformat(), "date": day.isoformat(),
                              "remark": rng.choice(REMARKS) if name == "Daily walk" else rng.choice(["Done", "Felt good", "Easy day", "Almost skipped it", ""]),
                              "streakCountAtSave": count, "savedAt": ms(datetime(day.year, day.month, day.day, 20, 0))})
    modules["streaks"] = {"version": 1, "count": len(streaks), "data": {"streaks": streaks}}
    modules["streak_saved_days"] = {"version": 1, "count": len(saved), "data": {"savedDays": saved}}

    # ---- bodyweight (every 2-3 days, 26 weeks, 88 -> 80 with a plateau + bump), body fat weekly, tape measurements monthly
    weights, kg = [], 88.0
    total_days = WEEKS * 7
    for off in range(total_days, -1, -1):
        if rng.random() < 0.42 and off != 0:
            continue
        frac = 1 - off / total_days
        target = 88.0 - 8.2 * frac + (0.9 if 0.55 < frac < 0.65 else 0.0)
        kg = target + rng.uniform(-0.45, 0.45)
        at = ms((today - timedelta(days=off)).replace(hour=7, minute=rng.randint(0, 40)))
        if at < now_ms:
            weights.append({"measuredAt": at, "weightKg": r2(kg)})
    weights[-1]["weightKg"] = 79.8
    modules["bodyweight"] = {"version": 1, "count": len(weights), "data": {"weights": weights}}
    fats = []
    for off in range(total_days, -1, -7):
        frac = 1 - off / total_days
        fats.append({"site": "BODY_FAT", "measuredAt": ms((today - timedelta(days=off)).replace(hour=8, minute=10)),
                     "value": r2(21.5 - 5.0 * frac + rng.uniform(-0.4, 0.4))})
    modules["body_fat"] = {"version": 1, "count": len(fats), "data": {"measurements": fats}}
    tape, sites = [], {"CHEST": (101, 4.0), "WAIST": (91, -8.5), "HIPS": (101, -3.0), "SHOULDERS": (120, 3.0), "NECK": (38.5, 0.5),
                       "BICEP_LEFT": (34.5, 1.8), "BICEP_RIGHT": (35.0, 1.8), "THIGH_LEFT": (59, 1.5), "THIGH_RIGHT": (59.5, 1.5),
                       "FOREARM_LEFT": (28.5, 0.7), "FOREARM_RIGHT": (29.0, 0.7), "CALF_LEFT": (38, 0.8), "CALF_RIGHT": (38.2, 0.8)}
    for off in (180, 150, 120, 90, 60, 30, 3):
        frac = 1 - off / total_days
        at = ms((today - timedelta(days=off)).replace(hour=8, minute=30))
        tape.append({"site": "HEIGHT", "measuredAt": at, "value": 178.0})
        for site, (v0, dv) in sites.items():
            tape.append({"site": site, "measuredAt": at, "value": r2(v0 + dv * frac + rng.uniform(-0.3, 0.3))})
    modules["body_measurements"] = {"version": 1, "count": len(tape), "data": {"measurements": tape}}

    # ---- food log
    entries = []
    slot_hours = {"breakfast": (7, 9), "lunch": (12, 14), "snack": (16, 17), "dinner": (19, 21)}
    for off in range(WEEKS * 7, -1, -1):
        day = today - timedelta(days=off)
        if off > 3 and rng.random() < 0.06:
            continue  # a day with nothing logged
        scale = rng.uniform(0.9, 1.15) * (1.08 if day.weekday() in (0, 3) else 1.0) * (0.92 + 0.12 * (1 - off / (WEEKS * 7)) * 0)
        slots = ["breakfast", "lunch", "dinner"] + (["snack"] if rng.random() < 0.85 else []) + (["snack"] if rng.random() < 0.35 else [])
        for slot in slots:
            name, kcal, p, c, f, nut = rng.choice(FOODS[slot])
            lo, hi = slot_hours[slot]
            at = ms(day.replace(hour=rng.randint(lo, hi), minute=rng.randint(0, 59), second=rng.randint(0, 59))) + rng.randint(1, 900)
            if at > now_ms:
                continue
            k = scale * rng.uniform(0.9, 1.1)
            ns = [{"nutrientId": nid, "amount": r2(a * k * rng.uniform(0.9, 1.1)), "source": "FOOD"} for nid, a in sorted(nut.items())]
            entries.append({"eatenAt": at, "name": name, "calories": round(kcal * k), "proteinG": r2(p * k), "carbsG": r2(c * k),
                            "fatG": r2(f * k), "nutrients": ns})
        # supplements (built-in ids 1 creatine, 2 ashwagandha)
        if rng.random() < 0.88:
            entries.append({"eatenAt": ms(day.replace(hour=9, minute=rng.randint(0, 20))) + 7, "name": "Creatine", "calories": 0, "proteinG": 0,
                            "carbsG": 0, "fatG": 0, "nutrients": [{"nutrientId": "supp:1", "amount": 5, "source": "SUPPLEMENT", "supplement": "Creatine"}]})
        if rng.random() < 0.5:
            entries.append({"eatenAt": ms(day.replace(hour=21, minute=rng.randint(30, 59))) + 9, "name": "Ashwagandha", "calories": 0, "proteinG": 0,
                            "carbsG": 0, "fatG": 0, "nutrients": [{"nutrientId": "supp:2", "amount": 300, "source": "SUPPLEMENT", "supplement": "Ashwagandha"}]})
    entries = [e for e in entries if e["eatenAt"] <= now_ms]
    entries.sort(key=lambda e: (e["eatenAt"], e["name"]))
    modules["food_log"] = {"version": 2, "count": len(entries), "data": {"entries": entries}}
    modules["custom_ingredients"] = {"version": 2, "count": len(CUSTOM_ING), "data": {"ingredients": CUSTOM_ING}}
    # (an unchanged built-in is not part of an export, so only the custom one and an edited built-in are listed)
    modules["supplements"] = {"version": 1, "count": 2, "data": {"supplements": [
        {"builtInId": 2, "name": "Ashwagandha", "unit": "mg", "doseAmount": 300, "targetPerDay": 300, "nutrients": []},
        {"builtInId": None, "name": "Vitamin D3 + K2", "unit": "IU", "doseAmount": 2000, "targetPerDay": 2000,
         "nutrients": [{"nutrientId": "vit_d", "amountPerDose": 50}, {"nutrientId": "vit_k", "amountPerDose": 100}]}]}}
    modules["macro_goals"] = {"version": 1, "count": 1, "data": {"goal": "LEAN_BULK", "advancedOffset": 0, "proteinG": 165, "carbsG": 330, "fatG": 80, "goalBodyFat": 14.0}}
    modules["nutrition_targets"] = {"version": 1, "count": 1, "data": {
        "sex": "MALE", "birthYear": 2005, "vegetarian": False, "lifeStage": "NONE",
        "targets": {"fiber": 35, "omega3": 2.0}, "pinned": ["vit_d", "b12", "fe", "mg", "ca", "fiber", "omega3", "k"]}}

    return {"format": "aznd-data", "formatVersion": 1, "exportedAt": now_ms, "modules": modules}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--seed", type=int, default=2026)
    ap.add_argument("--now", type=int, help="override 'now' in epoch ms (default: current time)")
    ap.add_argument("--out", default=os.path.join(HERE, "sample_data_full.json"))
    a = ap.parse_args()
    pkg = build(a.seed, a.now if a.now is not None else int(time.time() * 1000))
    with open(a.out, "w", encoding="utf-8", newline="\n") as fh:
        json.dump(pkg, fh, indent=1, ensure_ascii=False)
        fh.write("\n")
    print(a.out, {k: v["count"] for k, v in pkg["modules"].items()})


if __name__ == "__main__":
    main()
