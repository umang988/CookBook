# Method hints — design (short)

## Intent
The user asked: "in methods can we [have] hints to increase the typing, as it will have similar phrases?"
Method steps repeat themselves — "heat the ghee, add the cumin, let it crackle", "until golden", "3 whistles",
"on low heat" turn up 12 times in just the 8 recipe-pack recipes. The phone keyboard's word suggestions don't
know cooking phrases or names like "kasuri methi". Goal: while typing a step, offer whole phrases and this
recipe's ingredient names to tap instead of type.

## Decided by the user
- **Where hints come from — option 3:** phrases from the user's own steps (all recipes) + a built-in list of
  common cooking phrases + this recipe's ingredients ("Add the…" offers ingredients from the Ingredients page,
  ones not yet used in a step first).
- **How they look — A:** a strip of tappable hints just above the keyboard. The round Back/Next buttons hide
  while typing a step and come back when the keyboard closes.

## Goals
- Fewer keystrokes per step: a tap inserts a whole phrase or an ingredient name.
- Hints follow what's being typed: they change with every letter and match the words just typed.
- Gets better the more recipes the user writes (their own wording ranks first).

## Non-goals
- Word-by-word spelling prediction (the keyboard already does that).
- A screen to see, edit or delete hints.
- Hints on other pages (Details, Notes) — Method only for now.
- Any change to saved recipes, backups (format stays 3) or the shared PDF.

## Anti-goals (a failure even if it "works")
- Hints changing text on their own. Nothing is inserted without a tap — no autocorrect (cf. "Masala Chak").
- Typing feeling slower, or the step text jumping up and down as hints come and go.
- The strip covering the step being typed, or the Back/Next buttons sitting on top of it.
- Enter-starts-next-step, Backspace-on-empty-removes-step and drag-to-reorder breaking.

## Constraints
- Offline. Built-in phrases ship inside the app; own phrases are worked out from the recipes on the phone.
- Editor already sits above the keyboard (`imePadding` in EditorScreen), so a strip at the bottom of the Method
  page lands right above the keys. Sideways with the keyboard up, only ~240 dp is left (chrome hides) — the
  strip must fit there too.
- Builds on v0.2.6 (built, not yet installed); this ships as v0.2.7.

## Approaches
- Source: 1. own steps only · 2. built-in list only · **3. both + this recipe's ingredients (user picked)**.
  1 alone is thin for a new kind of dish; 2 alone isn't the user's wording.
- Look: **A. strip above the keyboard (user picked)** · B. grey ghost text finishing the sentence (one hint at a
  time, wrong hint means keep typing) · C. drop-down under the step (covers the steps below, jumps on scroll).

## How it behaves (builder's calls — the user may revisit)
- **What's being matched:** the text before the cursor, back to the last clause break (`. , ; : ! ?`, a dash,
  or "then"). Hints whose words start the same way as the last 1…n typed words (last word may be half-typed)
  are shown; a longer match ranks higher. E.g. "cook on medium heat until g" → "until golden brown".
- **Empty step:** shows common step openers ("Heat the ghee", "Wash", "Soak", "Serve hot with").
- **Ingredients:** a half-typed word matching an ingredient name (or one of its other names) offers that
  ingredient; right after "add / the / and / with" or a comma, the strip offers ingredients not yet mentioned in
  any step, in Ingredients-page order. Inserted in lower case mid-sentence, capitalised at a step's start.
- **Order (max 10, scrolls sideways):** more typed words matched ranks first ("until g" → "until golden
  brown" before "ginger"); an ingredient right after add/the/and/with or a clause break counts 2 extra words
  (so after "Add the" ingredients lead). Ties: unused ingredients → own phrases (most used first) → built-in
  phrases (file order) → ingredients already used. No duplicates (case ignored).
- **Capitals:** a hint's first letter follows the first letter typed; with nothing typed, capital at a
  step's start or after . ! ?, small otherwise.
- **Tap:** replaces the matched typed words with the hint, adds a space (not before a space or punctuation),
  cursor after it. Never adds a new line. Text after the cursor is kept. No hints while text is selected.
- **Strip:** fixed height while a step has focus (no jumping); when nothing matches and no word is half-typed
  it falls back to unused ingredients, else stays empty. A keyboard button at its right end ("Hide keyboard")
  closes the keyboard; closing the keyboard any way (incl. the Back gesture) ends typing, so the strip goes
  and Back/Next return. Keyboard's own suggestion bar stays as is.
- **Own phrases:** every step of every other saved recipe plus this recipe's other steps, split at clause
  breaks; each clause (2–8 words, leading "and" dropped) can start a step; pieces starting at
  until/till/for/on/over/in/into/with/and (2–8 words) only continue one. Counted, most used first. Worked out
  when the editor opens; no new storage.
- **Built-in phrases:** ~300 common cooking clauses (Indian home cooking first, plus baking, pasta, etc.),
  one per line in an app asset file, most useful first. A line written with a capital can start a step
  ("Heat the oil in a kadhai"); one in lower case only continues one ("until golden brown").

## Left to the builder
- Exact phrase list wording; chip styling within the existing Editorial look (light + dark, all 5 colours).
- Step field moves to a cursor-aware text value (needed to insert at the cursor) without breaking `StepText`.
- Tests: hint matching/ranking/insertion as plain unit tests; strip shows on focus, tap inserts, Back/Next
  hidden while typing as Robolectric tests; screenshots upright, sideways, dark. On-phone check after install
  (ask the user to unlock first; never leave a step field focused on the phone).
