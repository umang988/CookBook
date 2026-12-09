# Recipe labels (categories) — design, 2026-12-09

## Ask and why
User: "we need to categorize the recipes, my thought first veg, non-veg, then type like breakfast, dinner then starter,
main course etc, then last by paneer dish, egg dish, rice dish etc". Why: "more efficient way to organize recipes".
Then "you can start builing" — no further questions, so everything below not quoted is my call.

## What a recipe gets (in the user's order)
1. **Veg or non-veg** — one. Worked out from the ingredients until the user taps one: any meat, fish or egg
   ingredient (or a built-in like fish sauce, gelatin, chicken stock, mayonnaise, egg noodles) makes it Non-veg,
   otherwise Veg. Egg counts as non-veg (Indian food-label rule). A recipe with no ingredients has none.
   Tapping the chosen one again goes back to "from the ingredients".
2. **Meal** — any of Breakfast, Lunch, Dinner, Snack. **Course** — any of Starter, Soup, Main course, Side dish,
   Dessert, Drink. Two lists because they answer different questions (Paneer tikka = Dinner + Starter).
3. **Main ingredient** — any of Paneer, Egg, Chicken, Mutton, Fish & seafood, Rice, Dal & beans, Vegetables,
   Roti & paratha, Noodles & pasta, plus the user's own ("+ new", e.g. Mushroom); own ones used in any recipe are
   offered in every recipe. Not guessed from ingredients (Palak paneer has spinach too; guessing would often be wrong).

All optional. Set in the editor's Details page, under Serves/Makes, as tap chips.

## Finding recipes (Home)
Under the All · Favourites tabs, one sideways-scrolling row of drop-down chips in the user's order:
`Veg / Non-veg ▾  Meal ▾  Course ▾  Main ingredient ▾`. Each opens a short menu with one choice per group and how
many recipes each has; only choices that still have recipes (with the other filters, tab and search) are listed,
so a filter never leads to an empty list. A chosen chip shows its value ("Breakfast") tinted; its menu has "Any …"
to clear, and "Clear" appears at the row end when anything is chosen. Search also matches meal, course and main
ingredient words.

## Seeing labels
- Recipe page: under the description, the Indian veg mark (green square, dot) or non-veg mark (brown square,
  triangle) with "Veg · Breakfast, Lunch · Main course · Paneer".
- Home cards: the same small mark before the "SERVES 4 · 6 INGREDIENTS" line.
- Shared PDF: unchanged (not asked; another session was editing the PDF writer).

## Storage
`recipes` gets `diet` (NULL = from ingredients, 'veg', 'non_veg'), `meals`, `courses` (codes) and
`mainIngredients` (names), '|'-separated like ingredient aliases. Database v6 (auto-migration), backup format 6;
older backups restore with no labels. Saving keeps what the editor holds (labels are edited only there).

## Approaches considered
- Separate pages per level (tap Veg → tap Breakfast → …): slow for 15–100 recipes, more screens. Rejected.
- Filter sheet behind a "Filter" button: tidy but every filter costs three taps. Rejected.
- Always-visible chip rows, one per level: one tap but ~160 dp of chips above the first recipe. Rejected.
- **One row of drop-down chips (chosen)**: one line of space, two taps per filter, follows the user's order.

## Left out (calls the user may revisit)
Labels on the PDF; picking several meals in one filter; auto-guessing main ingredient; editing/removing own main
ingredients (an unused one simply stops being offered).
