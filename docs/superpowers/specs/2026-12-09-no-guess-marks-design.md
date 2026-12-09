# No guess / perfect marks — design (small change)

## Intent
Owner (2026-12-09): "guesses & perfect recipe I dont want that indication, we can remove that. Guessed & actual
both can be enter without any annotation like the recipe is perfect", then on the plan: "both amounts are
required, just 'guesses & perfect' wording is not required". Both amounts stay and stay visible; nothing labels a
recipe or an amount as guessed, approximate, still being perfected or final.

## Goals
- Home: no "Still perfecting" tab (tabs become All · Favourites), no "· N still being perfected" in the header,
  no amber "N GUESSES" on cards — list cards show "Serves 4 · 6 ingredients", grid cards "Serves 4" (or
  "6 ingredients" with no servings), the same as a recipe with no guesses shows today.
- Recipe page (and the editor's ingredient list, which uses the same amount view): an ingredient with both
  amounts shows the actual with a small grey "planned 2 pcs" under it, exactly as today. One with only the first
  amount shows it plain ("2 pcs"): no "~", no amber, no dashed underline. No "N guesses" / "All amounts final" stat.
- Shared PDF: keeps the owner's rule (actual if entered, otherwise the first amount), shown plain: no "~", no
  "~ = approximate amount" note.
- Ingredient sheet: "How much? (your guess is fine)" becomes "How much?".

## Approaches (asked twice)
1. Both amounts on the recipe page — owner picked **actual, first under it (today's layout)** over side by side
   ("2 pcs · 340 g"). (An earlier pick, "one amount only", was withdrawn: "both amounts are required".)
2. First-only amount — owner picked **plain** over keeping "~" + amber.

## Non-goals
- No data change: both amounts stay stored, backups unchanged, no database migration.
- Tap-an-ingredient sheet on the recipe page (fill in what actually went in) stays.

## Builder's calls (mine, owner may revisit)
- Tap-to-fill sheet keeps "Planned: 2 pcs" as plain grey text (was amber).
- "I know the actual amount" link in the editor's ingredient sheet stays as it is.
- Empty-cookbook text drops "your best guess" wording: "Add your first recipe — ingredients, amounts, method
  and a photo."
- Dead code goes: guess colours, guessed-amount text style, hourglass icon slot, guess/perfecting counts, the
  amber-distance colour test.
