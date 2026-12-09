"""Builds app/src/main/assets/seed/ingredients.json — the built-in ingredient list — from tools/seed/batches/*.txt.

Each ingredient line is:  key | English name | other names (comma separated) | category | extra states | states override
- other names are search words: local/regional names, British/American spellings, Hindi names ("aubergine", "baingan")
- extra states are added after the category's default states
- a states override (prefix "=") replaces the category's states entirely; "=" alone means no states
Lines starting with # are comments.

Run from the repo root:  python tools/seed/build_seed.py
It stops (exit 1) on a duplicate key, an unknown category or state, or a name that is already another item's
name or other name ("Eggplant" when Brinjal lists "eggplant"). Other names shared by two items are only counted.
Keys already shipped are on users' phones: never rename or re-key them. The app only adds keys it doesn't have.
"""
import json
import pathlib
import sys
import unicodedata

SEED_VERSION = 2
BATCHES = pathlib.Path(__file__).parent / "batches"
OUT = pathlib.Path("app/src/main/assets/seed/ingredients.json")

STATES = """
whole|whole
crushed|crushed
ground|ground
dry_roasted|dry-roasted
soaked|soaked
washed|washed
boiled|boiled
pressure_cooked|pressure-cooked
sprouted|sprouted
peeled|peeled
chopped|chopped
finely_chopped|finely chopped
diced|diced
cubed|cubed
sliced|sliced
julienned|julienned
grated|grated
shredded|shredded
pureed|puréed
mashed|mashed
paste|paste
minced|minced
slit|slit
deseeded|deseeded
florets|cut into florets
cut_into_pieces|cut into pieces
halved|halved
torn|torn
fried|fried
roasted|roasted
blanched|blanched
steamed|steamed
cooked|cooked
juiced|juiced
pulp|pulp
melted|melted
softened|softened
whisked|whisked
beaten|beaten
hung|hung
crumbled|crumbled
whipped|whipped
warm|warm
chilled|chilled
cleaned|cleaned
deveined|deveined
marinated|marinated
powdered|powdered
slivered|slivered
toasted|toasted
zested|zested
segmented|segmented
pitted|pitted
shelled|shelled
hulled|hulled
cored|cored
wedges|cut into wedges
rings|cut into rings
strips|cut into strips
rinsed|rinsed
drained|drained
pressed|pressed
sifted|sifted
room_temperature|at room temperature
filleted|filleted
skinned|skinned
shucked|shucked
scaled|scaled
butterflied|butterflied
deboned|deboned
trimmed|trimmed
thawed|thawed
grilled|grilled
smoked|smoked
bloomed|bloomed
spiralized|spiralized
"""

CATEGORIES = """
vegetable|Vegetables|peeled,chopped,finely_chopped,diced,sliced,grated,boiled,pureed
aromatic|Onion, garlic, ginger & chillies|peeled,chopped,finely_chopped,sliced,grated,minced,paste
leafy_green|Leafy greens|washed,chopped,finely_chopped,blanched,pureed
herb|Fresh herbs|chopped,finely_chopped,torn,paste
fruit|Fruits|peeled,chopped,diced,sliced,pureed,mashed
whole_spice|Whole spices|whole,crushed,ground,dry_roasted
ground_spice|Powders & masalas|dry_roasted
dal|Dals & pulses|washed,soaked,boiled,pressure_cooked,dry_roasted
grain|Rice & grains|washed,soaked,cooked,dry_roasted
flour|Flours|
dairy|Dairy|
meat|Meat|cleaned,cut_into_pieces,marinated,boiled,fried,shredded
seafood|Fish & seafood|cleaned,cut_into_pieces,marinated,fried
egg|Eggs|boiled,beaten,fried
nut_seed|Nuts & seeds|whole,chopped,slivered,dry_roasted,soaked,ground,paste
dried_fruit|Dried fruits|whole,chopped,soaked,sliced
oil_fat|Oils|
sweetener|Sweeteners|
souring|Sour things|
pantry|Pantry|
pasta_noodle|Pasta & noodles|boiled,cooked,drained,soaked,fried
bread|Breads & wraps|toasted,warm,sliced,halved,cubed,crumbled
cheese|Cheese|grated,shredded,cubed,sliced,crumbled,melted,softened,room_temperature
tofu|Tofu, tempeh & mock meats|pressed,cubed,sliced,crumbled,marinated,fried
sauce|Sauces, pastes & condiments|
pickle|Pickles & preserved|chopped,sliced,drained,rinsed
baking|Baking & desserts|
drink|Drinks & alcohol|chilled,warm
"""


def normalize(text):
    """Same as the app's IngredientSearch.normalize: no accents, lower case, single spaces."""
    decomposed = unicodedata.normalize("NFD", text)
    plain = "".join(c for c in decomposed if not unicodedata.combining(c))
    return " ".join(plain.lower().split())


def parse_lines(block):
    return [line.strip() for line in block.strip().splitlines() if line.strip() and not line.strip().startswith("#")]


def read_batches():
    """(batch file name, line number, line) for every ingredient line, in file-name order."""
    rows = []
    for path in sorted(BATCHES.glob("*.txt")):
        for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), start=1):
            if line.strip() and not line.strip().startswith("#"):
                rows.append((path.name, number, line.strip()))
    return rows


def main():
    states = [dict(key=k, name=n) for k, n in (l.split("|") for l in parse_lines(STATES))]
    state_keys = {s["key"] for s in states}
    categories = []
    for line in parse_lines(CATEGORIES):
        key, name, defaults = line.split("|")
        categories.append(dict(key=key, name=name, states=[s for s in defaults.split(",") if s]))
    category_keys = {c["key"] for c in categories}

    problems = []
    ingredients, where = [], {}
    for batch, number, line in read_batches():
        parts = [p.strip() for p in line.split("|")]
        if len(parts) > 6 or len(parts) < 4:
            problems.append(f"{batch}:{number}: expected 4-6 fields, got {len(parts)}: {line}")
            continue
        key, name, aliases, category, extras, override = (parts + [""] * 6)[:6]
        here = f"{batch}:{number}"
        if key in where:
            problems.append(f"{here}: duplicate key '{key}' (first at {where[key]})")
            continue
        where[key] = here
        if not name or not name[0].isupper():
            problems.append(f"{here}: name must start with a capital letter: '{name}'")
        if category not in category_keys:
            problems.append(f"{here}: unknown category '{category}'")
        item = dict(key=key, name=name, aliases=[a.strip() for a in aliases.split(",") if a.strip()], category=category)
        used_states = []
        if override:
            if not override.startswith("="):
                problems.append(f"{here}: states override must start with '=': '{override}'")
            item["states"] = [s.strip() for s in override.lstrip("=").split(",") if s.strip()]
            used_states += item["states"]
        extra_list = [s.strip() for s in extras.split(",") if s.strip()]
        if extra_list:
            item["extraStates"] = extra_list
            used_states += extra_list
        problems += [f"{here}: unknown state '{s}'" for s in used_states if s not in state_keys]
        ingredients.append(item)

    owners = {}
    for item in ingredients:
        for text in [item["name"]] + item["aliases"]:
            owners.setdefault(normalize(text), []).append(item["key"])
    for item in ingredients:
        others = sorted({k for k in owners[normalize(item["name"])] if k != item["key"]})
        if others:
            problems.append(f"{where[item['key']]}: '{item['name']}' ({item['key']}) is also the name or other name of {', '.join(others)}")
    shared = sum(1 for keys in owners.values() if len(set(keys)) > 1)

    if problems:
        print("\n".join(problems))
        print(f"{len(problems)} problem(s); nothing written.")
        sys.exit(1)

    seed = dict(version=SEED_VERSION, states=states, categories=categories, ingredients=ingredients)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(json.dumps(seed, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"{len(ingredients)} ingredients (+{len(ingredients) - 214} new since 214), {len(states)} states, "
          f"{len(categories)} categories; {shared} other-name overlaps -> {OUT}")


if __name__ == "__main__":
    main()
