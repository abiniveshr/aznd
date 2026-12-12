# Test data

`testdata/` holds sample data for filling the app with realistic rows, so screens, graphs and
calendars can be checked without logging weeks of workouts by hand. The files are in the app's
own Manage data package format (`"format": "aznd-data"`, `formatVersion` 1, one JSON object per
module), so they load through the normal Import screen with no code changes.

## Files

| File | Contents |
| --- | --- |
| `testdata/sample_data.json` | Small set, the same data the screenshot harness uses. Push Day, Pull Day and Leg Day routines (3 sets per exercise); 7 finished sessions (Push and Pull weekly for 3 weeks, weights rising 2.5 kg a week, plus one Leg Day); a "Daily walk" streak started 2 days before generation; 2 bodyweight readings (81 kg a week earlier, 80 kg); 3 food entries (Oats, Rice bowl, Yogurt) with vitamins A and C. |
| `testdata/flood_data_x20.json` | Stress set, 20× the sessions. The same three routines; 140 sessions over 60 weeks; 116 bodyweight readings; 548 food entries over 140 days with varied micronutrients; the "Daily walk" streak started 287 days earlier, with breaks and 157 saved streak days. |
| `testdata/make_test_data.py` | Generator for both files (Python 3, standard library only). |

Row counts (sample / flood): routines 3 / 3, workout history 7 / 140, streaks 1 / 1,
saved streak days 0 / 157, bodyweight 2 / 116, food log 3 / 548.

Not included: streak check-ins and unfinished sessions (the export format does not carry them),
photos, and custom exercises. All sets use built-in exercises.

Dates are relative to when a file was generated, so regenerate it before testing if the data
should end on today.

## Import on a phone

1. Copy the file to the phone, for example:
   ```
   adb push testdata/sample_data.json /sdcard/Download/
   adb push testdata/flood_data_x20.json /sdcard/Download/
   ```
2. In aznd, open Manage data → Import and choose the file.
3. Tick the modules to import.
4. Choose how to import:
   - **Replace existing** deletes the current data of each ticked module (within the file's date
     range), then imports.
   - **Merge** keeps existing data and skips duplicates (same workout and start time, same weight
     reading, same food entry). Routines whose name already exists are skipped.
5. Confirm. A report shows how many rows were added and skipped.

Use a test install or export your own data first: Replace cannot be undone.

## Regenerate or customise

From the repo root:

```
python3 testdata/make_test_data.py                                            # rewrites both files
python3 testdata/make_test_data.py --scale 5 --seed 7 --out testdata/x5.json  # custom size
```

| Option | Meaning |
| --- | --- |
| `--scale N` | 1 = the harness data. N gives N× the sessions, spread over 3·N weeks, with proportionally more bodyweight, food and streak data. |
| `--seed S` | Random seed (default 1234). The same seed and `--now` give identical files. |
| `--now EPOCH_MS` | Pretend "now" is this time (milliseconds since 1970), for reproducible dates. |
| `--out PATH` | Output file. Defaults to `sample_data.json` / `flood_data_xN.json` next to the script. |

Each generated file has been checked by importing it into a fresh database with the app's own
import code and comparing row counts.
