"""Adds 8 recipes with photos to a Cookbook backup, and gives photos to the 6 sample recipes added earlier
(only those that still have none). Everything already in the backup is kept; recipes already there are skipped.
Restore replaces everything on the phone, so always start from a fresh backup made on the phone.

    python tools/recipe-pack/add_recipes.py phone-backup.zip tools/recipe-pack/photos out.zip

Photos are from Wikimedia Commons, cropped to 4:3 — sources and licences in docs/photo-credits.md."""
import json, os, sys, time, uuid, zipfile

src, photo_dir, dst = sys.argv[1], sys.argv[2], sys.argv[3]
zin = zipfile.ZipFile(src)
data = json.loads(zin.read("backup.json").decode("utf-8"))
ing = {i["name"]: i for i in data["ingredients"]}
state = {s["name"]: s for s in data["prepStates"]}
offered = {(x["ingredientId"], x["prepStateId"]) for x in data["ingredientStates"]}

# (ingredient, [states], planned "qty unit", actual "qty unit" or None); "-" = no number (to taste)
RECIPES = [
  dict(name="Rajma", serves=4, makes=None, photo="rajma-chawal.jpg",
       description="Punjabi kidney bean curry, slow-simmered until creamy — best with steamed rice.",
       lines=[
         ("Kidney beans", ["washed", "soaked"], "1 katori", "200 g"),
         ("Water", [], "1 l", "1 l"),
         ("Ghee", [], "2 tbsp", "2 tbsp"),
         ("Cumin seeds", ["whole"], "1 tsp", "1 tsp"),
         ("Bay leaf", ["whole"], "1 pcs", "1 pcs"),
         ("Onion", ["finely chopped"], "2 pcs", "250 g"),
         ("Ginger-garlic paste", [], "1 tbsp", "1 tbsp"),
         ("Green chilli", ["finely chopped"], "1 pcs", "1 pcs"),
         ("Tomato", ["puréed"], "3 pcs", "300 g"),
         ("Turmeric powder", [], "0.5 tsp", "0.5 tsp"),
         ("Kashmiri red chilli powder", [], "1 tsp", "1 tsp"),
         ("Coriander powder", [], "1.5 tsp", "1.5 tsp"),
         ("Garam masala", [], "0.5 tsp", "0.5 tsp"),
         ("Dried fenugreek leaves", ["crushed"], "1 tsp", "1 tsp"),
         ("Salt", [], "- to_taste", "1.5 tsp"),
         ("Coriander leaves", ["chopped"], "1 handful", "2 tbsp"),
       ],
       steps=[
         "Soak the rajma overnight (8–10 hours) in plenty of water. Drain and rinse.",
         "Pressure-cook the rajma with the litre of fresh water and a little of the salt for 6–7 whistles, then 10 minutes on low heat. A bean should mash easily between your fingers.",
         "Heat the ghee, add the cumin seeds and bay leaf and let the cumin crackle.",
         "Add the onions and fry on medium heat until golden brown, 8–10 minutes. Add the ginger-garlic paste and green chilli and cook for a minute, until the raw smell goes.",
         "Add the tomato purée with the turmeric, chilli and coriander powders. Cook until the masala thickens and oil shows at the edges, 8–10 minutes.",
         "Add the rajma with all their cooking water and the rest of the salt. Mash a ladleful of beans against the side of the pot to thicken the gravy, then simmer on low for 20 minutes, stirring now and then.",
         "Stir in the garam masala and the kasuri methi, crushed between your palms. Simmer 2 more minutes, top with coriander and serve with steamed rice.",
       ],
       notes="Make sure the beans are completely soft before they go into the masala — undercooked rajma never softens in the gravy and is hard to digest.\nRajma tastes even better the next day."),
  dict(name="Palak Paneer", serves=3, makes=None, photo="palak-paneer.jpg",
       description="Soft paneer in a smooth, bright green spinach gravy — with rotis or jeera rice.",
       lines=[
         ("Spinach", ["washed", "blanched", "puréed"], "250 g", "320 g"),
         ("Paneer", ["cubed"], "200 g", "200 g"),
         ("Green chilli", ["chopped"], "2 pcs", None),
         ("Ghee", [], "1 tbsp", None),
         ("Cumin seeds", ["whole"], "1 tsp", None),
         ("Garlic", ["finely chopped"], "4 clove", None),
         ("Ginger", ["grated"], "1 tsp", None),
         ("Onion", ["finely chopped"], "1 pcs", None),
         ("Tomato", ["finely chopped"], "1 pcs", None),
         ("Kashmiri red chilli powder", [], "0.5 tsp", None),
         ("Coriander powder", [], "1 tsp", None),
         ("Garam masala", [], "0.5 tsp", None),
         ("Dried fenugreek leaves", ["crushed"], "1 tsp", None),
         ("Salt", [], "- to_taste", None),
         ("Fresh cream", [], "2 tbsp", None),
       ],
       steps=[
         "Pick the spinach leaves off the thick stems and wash them in 2–3 changes of water.",
         "Drop the leaves into boiling water for 2 minutes, then straight into ice-cold water so they stay bright green. Drain and blend with the green chillies into a smooth purée.",
         "Heat the ghee, add the cumin, then the garlic and ginger, and fry until the garlic just turns golden.",
         "Add the onion and cook until soft and light golden, then the tomato and the chilli and coriander powders. Cook until the tomato is mushy.",
         "Add the spinach purée, salt and a splash of water if it's very thick. Simmer for 3–4 minutes only — longer and it turns dull green.",
         "Add the paneer, garam masala and kasuri methi and simmer for 2 minutes. Take off the heat and stir in the cream.",
       ],
       notes="Soak the paneer cubes in hot water for 10 minutes before adding them so they stay soft.\nThe colour fades if it's kept hot for long — serve soon after making."),
  dict(name="Aloo Gobi", serves=3, makes=(700, "g"), photo="aloo-gobi.jpg",
       description="Dry cauliflower and potato with peas, ginger and turmeric — an everyday sabzi for rotis.",
       lines=[
         ("Cauliflower", ["cut into florets"], "1 pcs", "500 g"),
         ("Potato", ["peeled", "cubed"], "2 pcs", "250 g"),
         ("Green peas", [], "0.5 katori", "70 g"),
         ("Vegetable oil", [], "3 tbsp", "3 tbsp"),
         ("Cumin seeds", ["whole"], "1 tsp", "1 tsp"),
         ("Onion", ["finely chopped"], "1 pcs", "1 pcs"),
         ("Ginger", ["julienned"], "1 tbsp", "1 tbsp"),
         ("Green chilli", ["slit"], "2 pcs", "2 pcs"),
         ("Tomato", ["chopped"], "1 pcs", "1 pcs"),
         ("Turmeric powder", [], "0.5 tsp", "0.5 tsp"),
         ("Red chilli powder", [], "1 tsp", "0.75 tsp"),
         ("Coriander powder", [], "1.5 tsp", "1.5 tsp"),
         ("Garam masala", [], "0.5 tsp", "0.5 tsp"),
         ("Dry mango powder", [], "0.5 tsp", "0.5 tsp"),
         ("Salt", [], "- to_taste", "1 tsp"),
         ("Coriander leaves", ["chopped"], "1 handful", "2 tbsp"),
       ],
       steps=[
         "Cut the cauliflower into medium florets, soak them in warm salted water for 10 minutes and drain well.",
         "Heat the oil in a wide kadhai, add the cumin and let it crackle. Add the onion and cook until light golden.",
         "Add the ginger, green chillies and tomato and cook until the tomato softens.",
         "Lower the heat, add the turmeric, chilli and coriander powders and stir for 30 seconds.",
         "Add the potatoes, cauliflower, peas and salt and toss to coat. Cover and cook on low heat for 15–18 minutes, stirring gently every 5 minutes, until both are tender.",
         "Uncover and turn up the heat for 2–3 minutes to brown the edges. Finish with the garam masala, dry mango powder and coriander.",
       ],
       notes="No water — the vegetables cook in their own steam and stay whole.\nCut the potatoes a little smaller than the florets so both are done at the same time."),
  dict(name="Aloo Paratha", serves=3, makes=None, photo="aloo-paratha.jpg",
       description="Whole wheat flatbread stuffed with spiced potato — with curd, pickle and butter. Makes 6.",
       lines=[
         ("Whole wheat flour", [], "2 katori", "300 g"),
         ("Water", [], "1 glass", "180 ml"),
         ("Carom seeds", ["whole"], "0.5 tsp", None),
         ("Potato", ["boiled", "peeled", "mashed"], "4 pcs", "450 g"),
         ("Green chilli", ["finely chopped"], "2 pcs", None),
         ("Ginger", ["grated"], "1 tsp", None),
         ("Coriander leaves", ["finely chopped"], "1 handful", None),
         ("Red chilli powder", [], "0.5 tsp", None),
         ("Dry mango powder", [], "1 tsp", None),
         ("Garam masala", [], "0.5 tsp", None),
         ("Salt", [], "1.5 tsp", None),
         ("Ghee", [], "4 tbsp", None),
       ],
       steps=[
         "Mix the flour, carom seeds, ½ tsp of the salt and 1 tbsp of the ghee. Add the water a little at a time and knead into a soft, smooth dough. Cover and rest for 20 minutes.",
         "Mash the potatoes while still warm so there are no lumps, and let them cool. Mix in the green chillies, ginger, coriander, chilli powder, dry mango powder, garam masala and the rest of the salt.",
         "Divide the dough and the filling into 6 balls each.",
         "Roll a dough ball into a 10 cm circle, put a ball of filling in the middle, bring the edges up over it and pinch them shut. Flatten gently.",
         "Dust with flour and roll out evenly to about 18 cm, pressing lightly so the filling doesn't burst through.",
         "Cook on a hot tawa until small bubbles show, then flip. Spread ghee on both sides and press with a spatula until golden-brown spots appear on both sides.",
       ],
       notes="The filling must be cool and dry — warm or wet potato makes the parathas tear.\nServe with curd, pickle and a pat of butter."),
  dict(name="Upma", serves=3, makes=None, photo="upma.jpg",
       description="South Indian semolina breakfast with mustard seeds, curry leaves, peas and corn.",
       lines=[
         ("Semolina", ["dry-roasted"], "1 katori", "170 g"),
         ("Water", ["boiled"], "3 katori", "550 ml"),
         ("Ghee", [], "2 tbsp", "2 tbsp"),
         ("Mustard seeds", ["whole"], "1 tsp", "1 tsp"),
         ("Urad dal (split, white)", [], "1 tsp", "1 tsp"),
         ("Chana dal", [], "1 tsp", "1 tsp"),
         ("Cashews", ["halved"], "10 pcs", "10 pcs"),
         ("Curry leaves", ["whole"], "10 pcs", "12 pcs"),
         ("Green chilli", ["slit"], "2 pcs", "2 pcs"),
         ("Ginger", ["finely chopped"], "1 tsp", "1 tsp"),
         ("Onion", ["finely chopped"], "1 pcs", "100 g"),
         ("Green peas", [], "2 tbsp", "2 tbsp"),
         ("Sweet corn kernels", [], "2 tbsp", "2 tbsp"),
         ("Salt", [], "1 tsp", "1 tsp"),
         ("Lemon", ["juiced"], "0.5 pcs", "0.5 pcs"),
         ("Coriander leaves", ["chopped"], "1 handful", "2 tbsp"),
       ],
       steps=[
         "Dry-roast the semolina in a kadhai on low heat, stirring, for 5–6 minutes, until it smells toasty but is still pale. Tip it onto a plate.",
         "Heat the ghee and add the mustard seeds. When they splutter, add the urad dal, chana dal and cashews and fry until golden.",
         "Add the curry leaves, green chillies and ginger, then the onion, and cook until the onion is soft.",
         "Add the peas, corn, water and salt and bring to a rolling boil.",
         "Lower the heat and pour in the semolina in a thin stream with one hand, stirring with the other so no lumps form.",
         "Cover and cook on the lowest heat for 2–3 minutes, until the water is absorbed and the upma is fluffy. Squeeze over the lemon, add the coriander and mix.",
       ],
       notes="Pour the semolina slowly into boiling water and keep stirring — that's the whole trick against lumps.\n550 ml gave a soft, spoonable upma; use 450 ml for a drier one."),
  dict(name="Pav Bhaji", serves=4, makes=None, photo="pav-bhaji.jpg",
       description="Mumbai street-style mashed vegetable bhaji cooked in butter, with toasted pav.",
       lines=[
         ("Potato", ["boiled", "peeled", "mashed"], "3 pcs", "350 g"),
         ("Cauliflower", ["cut into florets", "boiled"], "1 katori", None),
         ("Green peas", ["boiled"], "0.5 katori", None),
         ("Carrot", ["chopped", "boiled"], "1 pcs", None),
         ("Capsicum", ["finely chopped"], "1 pcs", None),
         ("Onion", ["finely chopped"], "2 pcs", None),
         ("Tomato", ["finely chopped"], "4 pcs", "400 g"),
         ("Ginger-garlic paste", [], "1 tbsp", None),
         ("Green chilli", ["finely chopped"], "2 pcs", None),
         ("Kashmiri red chilli powder", [], "1.5 tsp", None),
         ("Turmeric powder", [], "0.25 tsp", None),
         ("Pav bhaji masala", [], "2 tbsp", None),
         ("Water", [], "200 ml", None),
         ("Salt", [], "- to_taste", None),
         ("Butter", [], "6 tbsp", None),
         ("Lemon", ["halved"], "1 pcs", None),
         ("Coriander leaves", ["finely chopped"], "1 handful", None),
         ("Pav", ["halved", "toasted"], "8 pcs", None),
       ],
       steps=[
         "Boil the cauliflower, peas and carrot until very soft (3 whistles in a pressure cooker). Drain and mash roughly with the potatoes.",
         "Melt 3 tbsp of the butter in a wide pan. Fry half the onion until soft, add the ginger-garlic paste and green chillies, then the capsicum, and cook for 3–4 minutes.",
         "Add the tomatoes and cook until they break down completely, mashing as you go.",
         "Add the chilli powder, turmeric and pav bhaji masala and cook for a minute.",
         "Add the mashed vegetables, salt and water. Mash everything together until smooth, then simmer for 10 minutes, mashing now and then.",
         "Squeeze in half the lemon, top with a spoon of butter and coriander.",
         "Slit the pav. Melt butter on a hot tawa with a pinch of pav bhaji masala and some coriander, and toast the pav on both sides until crisp.",
         "Serve the bhaji with the pav, the rest of the onion (raw) and lemon wedges.",
       ],
       notes="The more you mash, the better — street cooks mash it on the tawa the whole time.\nIt takes a lot of butter; that's the street-style taste. Use less for everyday."),
  dict(name="Gajar ka Halwa", serves=6, makes=None, photo="gajar-ka-halwa.jpg",
       description="Winter carrot pudding slow-cooked in milk and ghee, with cardamom and nuts.",
       lines=[
         ("Carrot", ["peeled", "grated"], "8 pcs", "1 kg"),
         ("Milk", [], "1 l", "1 l"),
         ("Ghee", [], "4 tbsp", None),
         ("Sugar", [], "1 katori", "200 g"),
         ("Green cardamom", ["crushed"], "5 pcs", None),
         ("Khoya", ["crumbled"], "100 g", None),
         ("Cashews", ["chopped"], "2 tbsp", None),
         ("Almonds", ["slivered"], "2 tbsp", None),
         ("Raisins", ["whole"], "1 tbsp", None),
       ],
       steps=[
         "Wash, peel and grate the carrots on the thick side of the grater.",
         "Put the carrots and milk in a heavy-bottomed kadhai and bring to a boil. Cook on medium heat, stirring every few minutes, until nearly all the milk is absorbed — 40–50 minutes.",
         "Add the ghee and cook, stirring, for 10 minutes until the carrots look glossy.",
         "Add the sugar. It melts and makes the halwa wet again — keep stirring until it dries and leaves the sides of the pan, 10–15 minutes.",
         "Stir in the cardamom, khoya (if using), cashews, almonds and raisins and cook for 2 more minutes. Serve warm.",
       ],
       notes="Winter's red Delhi carrots give the deep colour and sweetness.\nThe khoya is optional — it makes the halwa richer.\nAdd the sugar only after the milk has been absorbed."),
  dict(name="Moong Dal Khichdi", serves=3, makes=None, photo="moong-dal-khichdi.jpg",
       description="Soft one-pot rice and moong dal with vegetables — comfort food for any day.",
       lines=[
         ("Rice", ["washed", "soaked"], "0.5 katori", "100 g"),
         ("Moong dal (split, yellow)", ["washed", "soaked"], "0.5 katori", "100 g"),
         ("Water", [], "5 katori", "900 ml"),
         ("Ghee", [], "2 tbsp", None),
         ("Cumin seeds", ["whole"], "1 tsp", None),
         ("Asafoetida", [], "1 pinch", None),
         ("Ginger", ["grated"], "1 tsp", None),
         ("Green chilli", ["slit"], "1 pcs", None),
         ("Tomato", ["chopped"], "1 pcs", None),
         ("Carrot", ["diced"], "1 pcs", None),
         ("Potato", ["diced"], "1 pcs", None),
         ("Green peas", [], "0.5 katori", None),
         ("Turmeric powder", [], "0.5 tsp", None),
         ("Salt", [], "- to_taste", "1.5 tsp"),
       ],
       steps=[
         "Wash the rice and dal together until the water runs clear, soak for 20 minutes and drain.",
         "Heat the ghee in a pressure cooker. Add the cumin; when it crackles add the asafoetida, ginger and green chilli.",
         "Add the tomato and cook for 2 minutes, then the carrot, potato, peas and turmeric. Stir for a minute.",
         "Add the rice, dal, water and salt. Stir, close the lid and cook for 4 whistles on medium heat.",
         "Let the pressure drop on its own, then stir well. Add hot water if it's too thick — it keeps thickening as it stands.",
         "Serve hot with a spoon of ghee on top, and curd, papad and pickle on the side.",
       ],
       notes="For a plain, light khichdi skip the vegetables and tomato and add 1 more katori of water."),
]

# Photos for the recipes added earlier. Masala Chai was once saved as "Masala Chak" by mistake.
EXISTING = {"Jeera Aloo": "jeera-aloo.jpg", "Dal Tadka": "dal-tadka.jpg", "Kanda Poha": "kanda-poha.jpg",
            "Chole": "chole.jpg", "Masala Chai": "masala-chai.jpg", "Masala Chak": "masala-chai.jpg",
            "Jeera Rice": "jeera-rice.jpg"}


def amount(text):
    if text is None: return None, None
    qty, unit = text.split(" ", 1)
    return (None if qty == "-" else float(qty)), unit


next_id = {k: max([r["id"] for r in data[k]], default=0) + 1 for k in ("recipes", "steps", "recipeIngredients", "photos")}
now = int(time.time() * 1000)
problems, added, photographed, skipped = [], [], [], []
new_photos = {}  # stored file name -> source file


def attach(recipe_id, source):
    name = f"{uuid.uuid4()}.jpg"
    new_photos[name] = os.path.join(photo_dir, source)
    data["photos"].append(dict(id=next_id["photos"], recipeId=recipe_id, fileName=name, position=0))
    next_id["photos"] += 1


have_names = {r["name"].strip().lower() for r in data["recipes"]}
for n, r in enumerate(RECIPES):
    if r["name"].lower() in have_names:
        skipped.append(r["name"]); continue
    rid = next_id["recipes"]; next_id["recipes"] += 1
    stamp = now - (len(RECIPES) - n) * 60_000  # a minute apart, oldest first
    data["recipes"].append(dict(id=rid, name=r["name"], description=r["description"], servings=r["serves"],
        weightQty=float(r["makes"][0]) if r["makes"] else None, weightUnit=r["makes"][1] if r["makes"] else None,
        createdAt=stamp, updatedAt=stamp, notes=r["notes"]))
    for pos, text in enumerate(r["steps"]):
        data["steps"].append(dict(id=next_id["steps"], recipeId=rid, position=pos, text=text)); next_id["steps"] += 1
    for pos, (name, states, planned, actual) in enumerate(r["lines"]):
        if name not in ing: problems.append(f"{r['name']}: no ingredient {name!r}"); continue
        iid = ing[name]["id"]
        pq, pu = amount(planned); aq, au = amount(actual)
        lid = next_id["recipeIngredients"]; next_id["recipeIngredients"] += 1
        data["recipeIngredients"].append(dict(id=lid, recipeId=rid, position=pos, ingredientId=iid,
            plannedQty=pq, plannedUnit=pu, actualQty=aq, actualUnit=au, note=""))
        for spos, s in enumerate(states):
            if s not in state: problems.append(f"{r['name']}: no state {s!r}"); continue
            if (iid, state[s]["id"]) not in offered: problems.append(f"{r['name']}: {name} isn't offered {s!r}")
            data["recipeIngredientStates"].append(dict(recipeIngredientId=lid, position=spos, prepStateId=state[s]["id"]))
    attach(rid, r["photo"])
    added.append(r["name"])

has_photo = {p["recipeId"] for p in data["photos"]}
for rec in data["recipes"]:
    source = EXISTING.get(rec["name"])
    if source and rec["id"] not in has_photo:
        if rec["name"] == "Masala Chak":
            rec["name"] = "Masala Chai"
        attach(rec["id"], source)
        photographed.append(rec["name"])

if problems:
    print("PROBLEMS:"); print("\n".join(problems)); sys.exit(1)
for f in new_photos.values():
    if not os.path.isfile(f): sys.exit(f"missing photo {f}")

data["exportedAt"] = now
with zipfile.ZipFile(dst, "w", zipfile.ZIP_DEFLATED) as z:
    z.writestr("backup.json", json.dumps(data, ensure_ascii=False))
    for entry in zin.namelist():  # the phone's own photos, untouched
        if entry.startswith("photos/"):
            z.writestr(entry, zin.read(entry))
    for name, f in new_photos.items():
        z.write(f, "photos/" + name, compress_type=zipfile.ZIP_STORED)

print(f"added: {', '.join(added) or '-'}")
print(f"photos for: {', '.join(photographed) or '-'}")
if skipped: print(f"already there, skipped: {', '.join(skipped)}")
print(f"ok: {len(data['recipes'])} recipes, {len(data['photos'])} photos, {len(data['recipeIngredients'])} ingredient lines, "
      f"{len(data['steps'])} steps -> {dst} ({os.path.getsize(dst) // 1024} KB)")
