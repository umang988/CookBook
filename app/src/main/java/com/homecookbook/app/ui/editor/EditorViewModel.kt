package com.homecookbook.app.ui.editor

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homecookbook.app.data.IngredientRepository
import com.homecookbook.app.data.PhotoStore
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.Course
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.DefaultUnits
import com.homecookbook.app.domain.EmptyPart
import com.homecookbook.app.domain.HintIngredient
import com.homecookbook.app.domain.IngredientLine
import com.homecookbook.app.domain.IngredientParts
import com.homecookbook.app.domain.IngredientRow
import com.homecookbook.app.domain.IngredientOption
import com.homecookbook.app.domain.IngredientIndex
import com.homecookbook.app.domain.MainIngredients
import com.homecookbook.app.domain.Meal
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.PhotoCleanup
import com.homecookbook.app.domain.PhraseBook
import com.homecookbook.app.domain.PrepStateRef
import com.homecookbook.app.domain.QuantityText
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeLabels
import com.homecookbook.app.domain.StepText
import com.homecookbook.app.domain.moved
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class EditorPage(val title: String) { DETAILS("Details"), INGREDIENTS("Ingredients"), METHOD("Method"), NOTES("Notes") }

enum class SaveStatus { IDLE, SAVING, SAVED }

/** Everything typed so far. Numbers people type stay text until saved. */
data class EditorDraft(
    val name: String = "",
    val description: String = "",
    val servings: Int? = null,
    val weight: String = "",
    val weightUnit: MeasureUnit = MeasureUnit.GRAM,
    val photos: List<String> = emptyList(),
    val ingredients: List<IngredientLine> = emptyList(),
    /** Part titles that have no ingredient yet. Editor-only: never saved, so not part of [hasContent]. */
    val emptyParts: List<EmptyPart> = emptyList(),
    val steps: List<String> = emptyList(),
    val notes: String = "",
    val videoUrl: String = "",
    val labels: RecipeLabels = RecipeLabels(),
) {
    /** Anything worth keeping; an untouched new recipe is never stored. */
    val hasContent: Boolean
        get() = name.isNotBlank() || description.isNotBlank() || servings != null || weight.isNotBlank() ||
            photos.isNotEmpty() || ingredients.isNotEmpty() || steps.any { it.isNotBlank() } || notes.isNotBlank() ||
            videoUrl.isNotBlank() || labels != RecipeLabels()

    /** Veg or non-veg as the ingredients say, shown while nothing is picked; null without ingredients. */
    val autoDiet: Diet? get() = Diet.fromIngredients(ingredients.map { it.nonVeg })
}

/** The open ingredient sheet. [editingIndex] null means a new line is being added. */
data class PickerState(
    val editingIndex: Int? = null,
    val ingredientId: Long,
    val ingredientName: String,
    val aliases: List<String> = emptyList(),
    val selectedStates: List<PrepStateRef> = emptyList(),
    val plannedQty: String = "",
    val plannedUnit: MeasureUnit? = null,
    val actualQty: String = "",
    val actualUnit: MeasureUnit? = null,
    val showActual: Boolean = false,
    /** The ingredient's usual unit, offered first in the unit row. */
    val defaultUnit: MeasureUnit? = null,
    /** Carried onto the line, for veg or non-veg. */
    val nonVeg: Boolean = false,
    val optional: Boolean = false,
) {
    /** Typed text that isn't a number ("2-3"), for a unit that needs one: saving it would drop the amount. */
    val plannedUnreadable: Boolean get() = unreadable(plannedQty, plannedUnit)
    val actualUnreadable: Boolean get() = showActual && unreadable(actualQty, actualUnit)

    private fun unreadable(text: String, unit: MeasureUnit?) =
        text.isNotBlank() && unit?.takesQuantity != false && QuantityText.parse(text) == null
}

/** The open part sheet: [row] null is a new part; [partAbove] is the title above [row], if any. */
data class PartSheet(val row: Int?, val name: String, val lineCount: Int, val partAbove: String?)

data class IngredientChip(val option: IngredientOption, val added: Boolean)

data class EditorUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val page: EditorPage = EditorPage.DETAILS,
    val draft: EditorDraft = EditorDraft(),
    val saveStatus: SaveStatus = SaveStatus.IDLE,
    val picker: PickerState? = null,
    val partSheet: PartSheet? = null,
    /** The prep states the open sheet's ingredient offers. */
    val pickerOptionStates: List<PrepStateRef> = emptyList(),
    val search: String = "",
    /** Search matches; none until something is typed, since searching is quicker than browsing 2,000 names. */
    val chips: List<IngredientChip> = emptyList(),
    /** Matches not drawn yet: a long search asks for more letters. */
    val moreChips: Int = 0,
    /** Set while searching for a name the list doesn't have, to offer adding it. */
    val newIngredientName: String? = null,
    val focusStep: Int? = null,
    /** Phrases for the Method hints: other recipes' steps and the built-in list (this recipe's steps are added live). */
    val phraseBook: PhraseBook = PhraseBook.EMPTY,
    /** This recipe's ingredients in page order, with their other names, for the Method hints. */
    val hintIngredients: List<HintIngredient> = emptyList(),
    /** Main ingredients to offer: the built-in list, then people's own from any recipe and this one. */
    val mainIngredientChoices: List<String> = MainIngredients.builtIn,
    val busy: Boolean = false,
    val message: String? = null,
    val finished: EditorResult? = null,
)

sealed interface EditorResult {
    data class Done(val id: Long, val wasNew: Boolean) : EditorResult
    data object Closed : EditorResult
}

private data class Session(
    val loading: Boolean = true,
    val page: EditorPage = EditorPage.DETAILS,
    val draft: EditorDraft = EditorDraft(),
    /** Bumped by every edit; the draft is saved when [savedVersion] catches up. */
    val version: Int = 0,
    val savedVersion: Int = 0,
    val savedId: Long? = null,
    val picker: PickerState? = null,
    val partSheet: PartSheet? = null,
    val search: String = "",
    val focusStep: Int? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val finished: EditorResult? = null,
)

/**
 * The four-page recipe editor. There is no Save button: every edit is stored shortly after it
 * happens, and immediately when the page changes, the editor closes or the app goes to the background.
 */
@OptIn(FlowPreview::class)
class EditorViewModel(
    private val recipeId: Long,
    private val recipes: RecipeRepository,
    private val ingredients: IngredientRepository,
    private val photos: PhotoStore,
    autosaveDelayMs: Long = 600,
    private val savedState: SavedStateHandle,
    /** The built-in Method hints; read once when the editor opens. */
    private val builtInPhrases: suspend () -> List<String> = { emptyList() },
    /** Shown once as the editor's message after it has loaded (what an import wants checked). */
    private val initialMessage: String? = null,
) : ViewModel() {
    private val isNewRecipe = recipeId == 0L
    /**
     * A new recipe's row id once its first autosave has stored it. Kept in saved state: if Android closes the
     * app in the background (often while the camera is open), the editor reopens that row instead of starting
     * a second recipe.
     */
    private val restoredId: Long? = if (isNewRecipe) savedState.get<Long>(KEY_SAVED_ID) else null
    private val session = MutableStateFlow(Session(savedId = if (isNewRecipe) restoredId else recipeId))
    private val saveLock = Mutex()
    /** Every photo file this editor has seen, so ones removed from the recipe can be deleted. */
    private val knownPhotos = mutableSetOf<String>()
    private var leaving = false

    /** All pickable ingredients with their search index, built once per change rather than per keystroke. */
    private class Options(val list: List<IngredientOption>) {
        val byId = list.associateBy { it.id }
        val index = IngredientIndex(list.map { it.toSearchItem() })
    }

    /** Indexing 2,000 names is built off the main thread so opening the editor doesn't stutter. */
    private val options: StateFlow<Options> = ingredients.observeOptions()
        .map(::Options)
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Options(emptyList()))

    /** Learnt once when the editor opens, off the main thread. */
    private val phraseBook = MutableStateFlow(PhraseBook.EMPTY)

    /** People's own main ingredients from every recipe, read once when the editor opens. */
    private val usedMainIngredients = MutableStateFlow(emptyList<String>())

    val state: StateFlow<EditorUiState> = combine(session, options, phraseBook, usedMainIngredients, ::buildState)
        .stateIn(viewModelScope, SharingStarted.Eagerly, EditorUiState())

    init {
        viewModelScope.launch {
            val storedId = if (isNewRecipe) restoredId else recipeId
            val stored = storedId?.let { recipes.observeRecipe(it).first()?.toDraft() }
            knownPhotos += stored?.photos.orEmpty()
            session.update { s ->
                val loaded = when {
                    // A stored recipe always wins: an edit that raced its load must not replace the whole recipe.
                    stored != null -> s.copy(loading = false, draft = stored, savedVersion = s.version)
                    // A brand-new recipe keeps anything typed while the ingredient list was loading.
                    isNewRecipe -> {
                        if (restoredId != null) savedState.remove<Long>(KEY_SAVED_ID) // its row is gone; start afresh
                        s.copy(loading = false, savedId = null)
                    }
                    else -> s.copy(loading = false)
                }
                loaded.copy(message = initialMessage ?: loaded.message)
            }
        }
        viewModelScope.launch {
            session.map { it.version }.distinctUntilChanged().debounce(autosaveDelayMs).collect { persist() }
        }
        viewModelScope.launch {
            // This recipe's own steps come from the draft as they're typed, so its stored ones are left out here.
            val others = recipes.stepTexts(exceptRecipeId = restoredId ?: recipeId)
            val builtIn = runCatching { builtInPhrases() }.getOrDefault(emptyList())
            phraseBook.value = withContext(Dispatchers.Default) { PhraseBook(others, builtIn) }
        }
        viewModelScope.launch { usedMainIngredients.value = recipes.usedMainIngredients() }
    }

    // --- details

    private fun edit(change: (EditorDraft) -> EditorDraft) = session.update { s ->
        val draft = change(s.draft)
        if (draft == s.draft) s else s.copy(draft = draft, version = s.version + 1)
    }

    fun onName(text: String) = edit { it.copy(name = text) }
    fun onDescription(text: String) = edit { it.copy(description = text) }
    fun changeServings(delta: Int) = edit { d ->
        val next = (d.servings ?: 0) + delta
        d.copy(servings = if (next <= 0) null else next.coerceAtMost(MAX_SERVINGS))
    }
    fun onWeight(text: String) = edit { it.copy(weight = text) }
    fun onWeightUnit(unit: MeasureUnit) = edit { it.copy(weightUnit = unit) }

    fun importPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            session.update { it.copy(busy = true) }
            val names = uris.mapNotNull { uri -> runCatching { photos.import(uri) }.getOrNull() }
            // After Android restarts the app, the camera's photo can arrive before the recipe has loaded.
            session.first { !it.loading }
            knownPhotos += names
            edit { it.copy(photos = it.photos + names) }
            session.update {
                it.copy(busy = false, message = if (names.size < uris.size) "Some photos couldn't be added." else it.message)
            }
        }
    }

    fun removePhoto(name: String) = edit { it.copy(photos = it.photos - name) }
    fun makeCover(name: String) = edit { it.copy(photos = listOf(name) + (it.photos - name)) }

    // --- labels (details page)

    private fun editLabels(change: (RecipeLabels) -> RecipeLabels) = edit { it.copy(labels = change(it.labels)) }

    /**
     * Picks veg or non-veg; tapping the picked one again goes back to what the ingredients say. Tapping the one the
     * ingredients already show changes nothing, so it can't be fixed by accident and stop following the ingredients.
     */
    fun pickDiet(diet: Diet) = edit { d ->
        val picked = d.labels.diet
        when {
            picked == diet -> d.copy(labels = d.labels.copy(diet = null))
            picked == null && d.autoDiet == diet -> d
            else -> d.copy(labels = d.labels.copy(diet = diet))
        }
    }
    fun toggleMeal(meal: Meal) = editLabels { it.copy(meals = Meal.entries.filter { m -> (m == meal) != (m in it.meals) }) }
    fun toggleCourse(course: Course) = editLabels { it.copy(courses = Course.entries.filter { c -> (c == course) != (c in it.courses) }) }
    /** Letter case doesn't count: "mushroom" unpicks "Mushroom". */
    fun toggleMainIngredient(name: String) = editLabels {
        val picked = it.mainIngredients.any { m -> m.equals(name, ignoreCase = true) }
        it.copy(mainIngredients = if (picked) it.mainIngredients.filterNot { m -> m.equals(name, ignoreCase = true) } else it.mainIngredients + name)
    }

    /** Adds a typed main ingredient and picks it; a name already offered (any letter case) picks that one instead. */
    fun addMainIngredient(name: String) {
        val known = state.value.mainIngredientChoices + session.value.draft.labels.mainIngredients
        val clean = MainIngredients.clean(name, known) ?: return
        editLabels { if (clean in it.mainIngredients) it else it.copy(mainIngredients = it.mainIngredients + clean) }
    }

    // --- ingredients page

    fun onSearch(text: String) = session.update { it.copy(search = text) }

    /** Changes the ingredients as the editor lists them (part titles and lines), then stores the result. */
    private fun editRows(change: (List<IngredientRow>) -> List<IngredientRow>) = edit { d ->
        val (lines, empty) = IngredientParts.fromRows(change(IngredientParts.rows(d.ingredients, d.emptyParts)))
        d.copy(ingredients = lines, emptyParts = empty)
    }

    /** Positions are rows; a part title never moves. */
    fun moveRow(from: Int, to: Int) = editRows { rows ->
        if (rows.getOrNull(from) is IngredientRow.Line) rows.moved(from, to) else rows
    }

    fun openNewPart() = session.update { it.copy(partSheet = PartSheet(null, "", 0, null)) }

    fun openPart(row: Int) {
        val d = session.value.draft
        val rows = IngredientParts.rows(d.ingredients, d.emptyParts)
        val title = rows.getOrNull(row) as? IngredientRow.Title ?: return
        val lineCount = rows.drop(row + 1).takeWhile { it is IngredientRow.Line }.size
        val above = rows.take(row).filterIsInstance<IngredientRow.Title>().lastOrNull()?.part
        session.update { it.copy(partSheet = PartSheet(row, title.part, lineCount, above)) }
    }

    /** A new part goes after the last row; renaming changes the title, so all its lines follow. A blank name does nothing. */
    fun savePart(name: String) {
        val sheet = session.value.partSheet ?: return
        val clean = IngredientParts.cleanName(name) ?: return
        editRows { rows ->
            if (sheet.row == null) rows + IngredientRow.Title(clean, empty = true)
            else rows.mapIndexed { i, r -> if (i == sheet.row && r is IngredientRow.Title) IngredientRow.Title(clean) else r }
        }
        closePartSheet()
    }

    /** Takes away only the title; its lines join the part above (or have none). */
    fun removePart() {
        val sheet = session.value.partSheet ?: return
        val row = sheet.row ?: return
        editRows { rows -> rows.filterIndexed { i, r -> !(i == row && r is IngredientRow.Title) } }
        closePartSheet()
    }

    fun closePartSheet() = session.update { it.copy(partSheet = null) }

    fun openPicker(option: IngredientOption) {
        val planned = DefaultUnits.planned(option.category)
        session.update {
            it.copy(
                picker = PickerState(
                    ingredientId = option.id,
                    ingredientName = option.name,
                    aliases = option.aliases,
                    plannedUnit = planned,
                    actualUnit = DefaultUnits.actual(planned),
                    defaultUnit = planned,
                    nonVeg = option.nonVeg,
                ),
            )
        }
    }

    fun openPickerForEdit(index: Int) {
        val line = session.value.draft.ingredients.getOrNull(index) ?: return
        val option = options.value.byId[line.ingredientId]
        session.update {
            it.copy(
                picker = PickerState(
                    editingIndex = index,
                    ingredientId = line.ingredientId,
                    ingredientName = line.ingredientName,
                    aliases = option?.aliases.orEmpty(),
                    selectedStates = line.states,
                    plannedQty = QuantityText.forEditing(line.planned.qty),
                    plannedUnit = line.planned.unit,
                    actualQty = QuantityText.forEditing(line.actual.qty),
                    actualUnit = line.actual.unit ?: DefaultUnits.actual(line.planned.unit),
                    showActual = !line.actual.isEmpty,
                    defaultUnit = DefaultUnits.planned(option?.category) ?: line.planned.unit,
                    nonVeg = line.nonVeg,
                    optional = line.optional,
                ),
            )
        }
    }

    fun addNewIngredient(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val id = ingredients.addIngredient(clean)
            openPicker(IngredientOption(id, clean, emptyList(), category = null, states = emptyList()))
        }
    }

    private fun editPicker(change: (PickerState) -> PickerState) = session.update { s -> s.copy(picker = s.picker?.let(change)) }

    fun toggleState(state: PrepStateRef) = editPicker { picker ->
        val selected = picker.selectedStates
        picker.copy(selectedStates = if (selected.any { it.id == state.id }) selected.filter { it.id != state.id } else selected + state)
    }

    fun addNewState(name: String) {
        val ingredientId = session.value.picker?.ingredientId ?: return
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val stateId = ingredients.addState(ingredientId, clean)
            editPicker { picker ->
                if (picker.selectedStates.any { it.id == stateId }) picker
                else picker.copy(selectedStates = picker.selectedStates + PrepStateRef(stateId, clean))
            }
        }
    }

    fun onPlannedQty(text: String) = editPicker { it.copy(plannedQty = text) }
    fun onPlannedUnit(unit: MeasureUnit?) = editPicker { it.copy(plannedUnit = unit) }
    fun onActualQty(text: String) = editPicker { it.copy(actualQty = text) }
    fun onActualUnit(unit: MeasureUnit?) = editPicker { it.copy(actualUnit = unit) }
    fun showActual() = editPicker { it.copy(showActual = true) }
    fun toggleOptional() = editPicker { it.copy(optional = !it.optional) }
    fun closePicker() = session.update { it.copy(picker = null) }

    fun confirmPicker() {
        val picker = session.value.picker ?: return
        if (picker.plannedUnreadable || picker.actualUnreadable) return // the sheet says what's wrong
        val existing = picker.editingIndex?.let { session.value.draft.ingredients.getOrNull(it) }
        val line = IngredientLine(
            ingredientId = picker.ingredientId,
            ingredientName = picker.ingredientName,
            states = picker.selectedStates,
            planned = amountFrom(picker.plannedQty, picker.plannedUnit),
            actual = if (picker.showActual) amountFrom(picker.actualQty, picker.actualUnit) else existing?.actual ?: Amount.NONE,
            note = existing?.note.orEmpty(),
            nonVeg = picker.nonVeg,
            optional = picker.optional,
        )
        val index = picker.editingIndex
        if (index != null && index in session.value.draft.ingredients.indices) {
            edit { d -> d.copy(ingredients = d.ingredients.mapIndexed { i, old -> if (i == index) line.copy(part = old.part) else old }) }
        } else {
            // A new line goes last, so it takes the last title's part.
            editRows { rows -> rows + IngredientRow.Line(rows.size, line) }
        }
        if (picker.editingIndex == null) viewModelScope.launch { ingredients.adopt(picker.ingredientId) }
        session.update { it.copy(picker = null, search = "") }
    }

    fun removePickedLine() {
        val index = session.value.picker?.editingIndex ?: return
        editRows { rows -> rows.filterNot { it is IngredientRow.Line && it.index == index } }
        session.update { it.copy(picker = null) }
    }

    // --- method page

    fun onStep(index: Int, text: String) {
        val result = StepText.apply(session.value.draft.steps, index, text)
        edit { it.copy(steps = result.steps) }
        if (result.focus != null) session.update { it.copy(focusStep = result.focus) }
    }

    fun removeStep(index: Int) {
        edit { d -> d.copy(steps = d.steps.filterIndexed { i, _ -> i != index }.ifEmpty { listOf("") }) }
        session.update { it.copy(focusStep = (index - 1).coerceAtLeast(0)) }
    }

    fun moveStep(from: Int, to: Int) = edit { it.copy(steps = it.steps.moved(from, to)) }
    fun stepFocusHandled() = session.update { it.copy(focusStep = null) }

    // --- notes

    fun onNotes(text: String) = edit { it.copy(notes = text) }

    // --- video link

    fun onVideoUrl(text: String) = edit { it.copy(videoUrl = text) }

    // --- pages and leaving

    fun goTo(page: EditorPage) {
        session.update { s ->
            val steps = if (page == EditorPage.METHOD && s.draft.steps.isEmpty()) listOf("") else s.draft.steps
            s.copy(page = page, picker = null, partSheet = null, draft = s.draft.copy(steps = steps))
        }
        flush()
    }

    fun next() {
        EditorPage.entries.getOrNull(session.value.page.ordinal + 1)?.let(::goTo)
    }

    /** One page back; false on the first page, where back means leaving the editor. */
    fun back(): Boolean {
        val previous = EditorPage.entries.getOrNull(session.value.page.ordinal - 1) ?: return false
        goTo(previous)
        return true
    }

    /** Saves anything not yet stored, right now (page change, app going to the background). */
    fun flush() {
        viewModelScope.launch { persist() }
    }

    /** X: everything is already saved; a new recipe that ended up empty is not kept. */
    fun close() = leave { _ -> EditorResult.Closed }

    /** ✓ on the last page: opens the finished recipe (an empty one is treated like closing). */
    fun finish() = leave { id -> if (id != null) EditorResult.Done(id, isNewRecipe) else EditorResult.Closed }

    private fun leave(result: (keptId: Long?) -> EditorResult) {
        if (leaving) return
        leaving = true
        viewModelScope.launch {
            persist()
            val s = session.value
            val keptId = if (s.draft.hasContent) s.savedId else null
            if (isNewRecipe && keptId == null && s.savedId != null) {
                photos.delete(recipes.delete(s.savedId))
            }
            session.update { it.copy(finished = result(keptId)) }
        }
    }

    fun messageShown() = session.update { it.copy(message = null) }

    private suspend fun persist() {
        session.first { !it.loading }
        saveLock.withLock { persistLocked() }
    }

    private suspend fun persistLocked() {
        val s = session.value
        if (s.version == s.savedVersion) return
        val draft = s.draft
        var id = s.savedId
        if (id != null || draft.hasContent) {
            id = recipes.save(draft.toRecipe(id ?: 0L))
        }
        val gone = PhotoCleanup.afterAutosave(knownPhotos, saved = if (id != null) draft.photos else emptyList(), current = session.value.draft.photos)
        photos.delete(gone)
        knownPhotos -= gone
        if (isNewRecipe && id != null) savedState[KEY_SAVED_ID] = id
        session.update { it.copy(savedId = id, savedVersion = s.version) }
    }

    private fun buildState(s: Session, options: Options, book: PhraseBook, usedMain: List<String>): EditorUiState {
        val byId = options.byId
        val query = s.search.trim()
        val shown = if (query.isEmpty()) emptyList() else options.index.search(query).mapNotNull { byId[it.id] }
        val added = s.draft.ingredients.map { it.ingredientId }.toSet()
        return EditorUiState(
            loading = s.loading,
            isNew = isNewRecipe,
            page = s.page,
            draft = s.draft,
            saveStatus = when {
                s.version != s.savedVersion -> SaveStatus.SAVING
                s.savedId != null -> SaveStatus.SAVED
                else -> SaveStatus.IDLE
            },
            picker = s.picker,
            partSheet = s.partSheet,
            pickerOptionStates = s.picker?.let { byId[it.ingredientId]?.states }.orEmpty(),
            search = s.search,
            chips = shown.take(SEARCH_CHIPS).map { IngredientChip(it, it.id in added) },
            moreChips = (shown.size - SEARCH_CHIPS).coerceAtLeast(0),
            // Not offered when the text is an existing name or alias ("aloo" is Potato): that would make a duplicate.
            newIngredientName = query.takeIf {
                it.isNotEmpty() && !options.index.hasExactName(it)
            },
            focusStep = s.focusStep,
            phraseBook = book,
            hintIngredients = s.draft.ingredients.map { HintIngredient(it.ingredientName, byId[it.ingredientId]?.aliases.orEmpty()) },
            mainIngredientChoices = MainIngredients.offered(usedMain + s.draft.labels.mainIngredients),
            busy = s.busy,
            message = s.message,
            finished = s.finished,
        )
    }

    /** Typed text to an amount: needs a number, except for units that never take one ("to taste"). */
    private fun amountFrom(text: String, unit: MeasureUnit?): Amount {
        if (unit != null && !unit.takesQuantity) return Amount(null, unit)
        val qty = QuantityText.parse(text) ?: return Amount.NONE
        return Amount(qty, unit)
    }

    private fun EditorDraft.toRecipe(id: Long) = Recipe(
        id = id,
        name = name.trim(),
        description = description.trim(),
        servings = servings,
        weight = QuantityText.parse(weight)?.let { Amount(it, weightUnit) },
        photos = photos,
        ingredients = ingredients,
        steps = steps.map { it.trim() }.filter { it.isNotEmpty() },
        notes = notes.trim(),
        videoUrl = videoUrl.trim(),
        labels = labels,
    )

    private fun Recipe.toDraft() = EditorDraft(
        name = name,
        description = description,
        servings = servings,
        weight = QuantityText.forEditing(weight?.qty),
        weightUnit = weight?.unit ?: MeasureUnit.GRAM,
        photos = photos,
        ingredients = ingredients,
        steps = steps,
        notes = notes,
        videoUrl = videoUrl,
        labels = labels,
    )

    companion object {
        /** Chips drawn while searching: enough for any real search, few enough to draw instantly. */
        const val SEARCH_CHIPS = 60
        private const val MAX_SERVINGS = 99
        private const val KEY_SAVED_ID = "savedId"
    }
}
