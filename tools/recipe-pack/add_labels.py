"""Gives meal, course and main-ingredient labels to the 15 recipes on the owner's phone (the 14 samples and their
own Paneer Butter Masala). Veg or non-veg is left alone: the app works it out from the ingredients. A recipe that
already has any label, or is in the recycle bin, is skipped, so nothing the owner picked is overwritten. Everything
else is copied as it is.

Needs a backup made by version 0.2.14 or later (backup format 6): an older app would drop the labels on restore.
Restore replaces everything on the phone, so always start from a fresh backup made on the phone.

    python tools/recipe-pack/add_labels.py phone-backup.zip out.zip"""
import json, sys, time, zipfile

src, dst = sys.argv[1], sys.argv[2]
zin = zipfile.ZipFile(src)
data = json.loads(zin.read("backup.json").decode("utf-8"))
if data.get("formatVersion", 0) < 6:
    sys.exit(f"backup format {data.get('formatVersion')}: make the backup with app version 0.2.14 or later")

# name: (meals, courses, main ingredients) — codes as in domain/RecipeLabels.kt, names as in MainIngredients.builtIn
LABELS = {
    "paneer butter masala": (["lunch", "dinner"], ["main_course"], ["Paneer"]),
    "palak paneer": (["lunch", "dinner"], ["main_course"], ["Paneer"]),
    "dal tadka": (["lunch", "dinner"], ["main_course"], ["Dal & beans"]),
    "chole": (["lunch", "dinner"], ["main_course"], ["Dal & beans"]),
    "rajma": (["lunch", "dinner"], ["main_course"], ["Dal & beans"]),
    "moong dal khichdi": (["lunch", "dinner"], ["main_course"], ["Rice", "Dal & beans"]),
    "jeera rice": (["lunch", "dinner"], ["main_course"], ["Rice"]),
    "aloo gobi": (["lunch", "dinner"], ["main_course"], ["Vegetables"]),
    "jeera aloo": (["lunch", "dinner"], ["side_dish"], ["Vegetables"]),
    "pav bhaji": (["dinner", "snack"], ["main_course"], ["Vegetables"]),
    "kanda poha": (["breakfast", "snack"], [], ["Rice"]),
    "upma": (["breakfast"], [], []),
    "aloo paratha": (["breakfast", "lunch"], [], ["Roti & paratha"]),
    "masala chai": (["breakfast", "snack"], ["drink"], []),
    "gajar ka halwa": ([], ["dessert"], []),
}

labelled, skipped, unknown, binned = [], [], [], []
for rec in data["recipes"]:
    key = rec["name"].strip().lower()
    if rec.get("deletedAt") is not None:  # in the recycle bin: the owner put it there, leave it as it is
        binned.append(rec["name"]); continue
    if key not in LABELS:
        unknown.append(rec["name"]); continue
    if rec.get("meals") or rec.get("courses") or rec.get("mainIngredients") or rec.get("diet"):
        skipped.append(rec["name"]); continue
    meals, courses, mains = LABELS[key]
    rec["meals"], rec["courses"], rec["mainIngredients"] = "|".join(meals), "|".join(courses), "|".join(mains)
    labelled.append(rec["name"])

data["exportedAt"] = int(time.time() * 1000)
with zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("backup.json", json.dumps(data, ensure_ascii=False))
    for entry in zin.namelist():  # the phone's photos, untouched
        if entry.startswith("photos/"):
            z.writestr(entry, zin.read(entry), compress_type=zipfile.ZIP_STORED)

print(f"labelled ({len(labelled)}): {', '.join(labelled) or '-'}")
if skipped: print(f"already labelled, left alone: {', '.join(skipped)}")
if unknown: print(f"not in the list, left alone: {', '.join(unknown)}")
if binned: print(f"in the recycle bin, left alone: {', '.join(binned)}")
print(f"ok: {len(data['recipes'])} recipes -> {dst}")
