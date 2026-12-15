package com.homecookbook.app.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.homecookbook.app.data.AppDatabase
import com.homecookbook.app.data.IngredientRepository
import com.homecookbook.app.data.PhotoStore
import com.homecookbook.app.data.RecipeRepository
import com.homecookbook.app.data.inMemoryDb
import com.homecookbook.app.domain.Amount
import com.homecookbook.app.domain.EmptyPart
import com.homecookbook.app.domain.HintIngredient
import com.homecookbook.app.domain.IngredientParts
import com.homecookbook.app.domain.IngredientRow
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.Recipe
import com.homecookbook.app.domain.RecipeSummary
import com.homecookbook.app.domain.Seed
import com.homecookbook.app.domain.SeedCategory
import com.homecookbook.app.domain.SeedIngredient
import com.homecookbook.app.domain.SeedState
import com.homecookbook.app.ui.editor.EditorPage
import com.homecookbook.app.ui.editor.EditorResult
import com.homecookbook.app.ui.editor.EditorUiState
import com.homecookbook.app.ui.editor.EditorViewModel
import com.homecookbook.app.ui.editor.SaveStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EditorViewModelTest {
    private lateinit var db: AppDatabase
    private lateinit var recipes: RecipeRepository
    private lateinit var ingredients: IngredientRepository
    private lateinit var photos: PhotoStore

    private val seed = Seed(
        version = 1,
        states = listOf(SeedState("peeled", "peeled"), SeedState("boiled", "boiled"), SeedState("mashed", "mashed")),
        categories = listOf(
            SeedCategory("vegetable", "Vegetables", listOf("peeled", "boiled", "mashed")),
            SeedCategory("dal", "Dals & pulses", listOf("boiled")),
        ),
        ingredients = listOf(
            SeedIngredient("potato", "Potato", listOf("aloo"), "vegetable"),
            SeedIngredient("onion", "Onion", listOf("pyaz"), "vegetable"),
            SeedIngredient("toor", "Toor dal", listOf("arhar"), "dal"),
        ),
    )

    @Before fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        recipes = RecipeRepository(db)
        ingredients = IngredientRepository(db)
        photos = PhotoStore(ApplicationProvider.getApplicationContext())
        ingredients.applySeed(seed)
    }

    /** Every editor a test made; their database queries are stopped before the database closes. */
    private val editors = mutableListOf<EditorViewModel>()

    @After fun tearDown() {
        // The editors' ingredient queries run on a background thread and outlive the test unless stopped:
        // a late one would hit the closed database and fail whichever test runs next.
        runBlocking { withTimeout(5_000) { editors.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } } }
        db.close()
        Dispatchers.resetMain()
    }

    /** A long autosave delay by default, so tests decide exactly when saving happens. */
    private fun newEditor(
        id: Long = 0,
        autosaveDelayMs: Long = 60_000,
        savedState: SavedStateHandle = SavedStateHandle(),
        builtInPhrases: suspend () -> List<String> = { emptyList() },
    ) = EditorViewModel(id, recipes, ingredients, photos, autosaveDelayMs, savedState, builtInPhrases).also { editors += it }

    private fun EditorViewModel.awaitState(predicate: (EditorUiState) -> Boolean): EditorUiState =
        runBlocking { withTimeout(5_000) { state.first(predicate) } }

    private fun awaitSummaries(predicate: (List<RecipeSummary>) -> Boolean): List<RecipeSummary> =
        runBlocking { withTimeout(5_000) { recipes.observeSummaries().first(predicate) } }

    /** Finds an ingredient by searching, then opens its sheet. */
    private fun EditorViewModel.open(name: String) {
        awaitState { !it.loading }
        onSearch(name)
        val chip = awaitState { s -> s.chips.any { it.option.name == name } }.chips.first { it.option.name == name }
        openPicker(chip.option)
        awaitState { it.picker != null && it.pickerOptionStates.isNotEmpty() }
    }

    private fun EditorViewModel.addPotato(planned: String = "2") {
        val before = awaitState { !it.loading }.draft.ingredients.size
        open("Potato"); onPlannedQty(planned); confirmPicker()
        awaitState { it.picker == null && it.draft.ingredients.size == before + 1 }
    }

    @Test fun `prep states keep the order they were tapped and a second tap removes one`() {
        val vm = newEditor()
        vm.open("Potato")
        val states = vm.state.value.pickerOptionStates.associateBy { it.name }
        vm.toggleState(states.getValue("boiled"))
        vm.toggleState(states.getValue("peeled"))
        vm.toggleState(states.getValue("mashed"))
        vm.toggleState(states.getValue("peeled"))
        vm.awaitState { it.picker!!.selectedStates.map { s -> s.name } == listOf("boiled", "mashed") }
    }

    @Test fun `opening a vegetable starts the planned amount in pieces and the actual in grams`() {
        val vm = newEditor()
        vm.open("Potato")
        val picker = vm.state.value.picker!!
        assertEquals(MeasureUnit.PIECE, picker.plannedUnit)
        assertEquals(MeasureUnit.PIECE, picker.defaultUnit)
        assertEquals(MeasureUnit.GRAM, picker.actualUnit)
        assertFalse(picker.showActual)
    }

    @Test fun `a line added with only a planned amount has no actual amount yet`() {
        val vm = newEditor()
        vm.addPotato()
        val line = vm.state.value.draft.ingredients.single()
        assertEquals(Amount(2.0, MeasureUnit.PIECE), line.planned)
        assertTrue(line.actual.isEmpty)
        assertEquals("2 pcs", line.display.primary)
        assertNull(vm.state.value.picker)
    }

    @Test fun `editing a line replaces it in place`() {
        val vm = newEditor()
        vm.addPotato("2")
        vm.addPotato("5")
        vm.openPickerForEdit(0)
        assertFalse(vm.awaitState { it.picker != null }.picker!!.showActual)
        vm.showActual()
        vm.onActualQty("340")
        vm.confirmPicker()
        val lines = vm.awaitState { it.picker == null && !it.draft.ingredients[0].actual.isEmpty }.draft.ingredients
        assertEquals(2, lines.size)
        assertEquals(Amount(340.0, MeasureUnit.GRAM), lines[0].actual)
        assertEquals(Amount(5.0, MeasureUnit.PIECE), lines[1].planned)
        vm.openPickerForEdit(0)
        assertTrue(vm.awaitState { it.picker != null }.picker!!.showActual)
    }

    @Test fun `removing from the sheet deletes the line`() {
        val vm = newEditor()
        vm.addPotato("2")
        vm.addPotato("5")
        vm.openPickerForEdit(0)
        vm.removePickedLine()
        val after = vm.awaitState { it.picker == null && it.draft.ingredients.size == 1 }
        assertEquals(listOf(Amount(5.0, MeasureUnit.PIECE)), after.draft.ingredients.map { it.planned })
    }

    @Test fun `changes are saved without pressing anything`() {
        val vm = newEditor(autosaveDelayMs = 0)
        vm.awaitState { !it.loading }
        vm.onName("Aloo jeera")
        assertEquals("Aloo jeera", awaitSummaries { it.isNotEmpty() }.single().name)
    }

    @Test fun `flush saves pending changes immediately`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.onName("Dal")
        vm.flush()
        assertEquals("Dal", awaitSummaries { it.isNotEmpty() }.single().name)
        assertEquals(com.homecookbook.app.ui.editor.SaveStatus.SAVED, vm.awaitState { it.saveStatus.name == "SAVED" }.saveStatus)
    }

    @Test fun `nothing is saved for a new recipe that is left empty`() {
        val vm = newEditor(autosaveDelayMs = 0)
        vm.awaitState { !it.loading }
        vm.close()
        assertEquals(EditorResult.Closed, vm.awaitState { it.finished != null }.finished)
        assertTrue(runBlocking { recipes.observeSummaries().first() }.isEmpty())
    }

    @Test fun `a new recipe emptied again is deleted on close`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.onName("x")
        vm.flush()
        awaitSummaries { it.isNotEmpty() }
        vm.onName("")
        vm.close()
        vm.awaitState { it.finished == EditorResult.Closed }
        awaitSummaries { it.isEmpty() }
    }

    @Test fun `finishing a new recipe reports it and drops blank steps`() {
        val vm = newEditor()
        vm.onName("Aloo jeera")
        vm.addPotato()
        vm.goTo(EditorPage.METHOD)
        vm.onStep(0, "Boil\n")
        vm.onNotes("Less salt")
        vm.finish()
        val done = vm.awaitState { it.finished != null }.finished as EditorResult.Done
        assertTrue(done.wasNew)
        val saved = runBlocking { recipes.observeRecipe(done.id).first()!! }
        assertEquals("Aloo jeera", saved.name)
        assertEquals(listOf("Boil"), saved.steps)
        assertEquals("Less salt", saved.notes)
        assertEquals("Potato", saved.ingredients.single().ingredientName)
    }

    @Test fun `opening an existing recipe loads it, including notes`() {
        val first = newEditor()
        first.onName("Aloo jeera")
        first.onNotes("Use waxy potatoes")
        first.finish()
        val id = (first.awaitState { it.finished != null }.finished as EditorResult.Done).id

        val editor = newEditor(id)
        val loaded = editor.awaitState { !it.loading }
        assertFalse(loaded.isNew)
        assertEquals("Aloo jeera", loaded.draft.name)
        assertEquals("Use waxy potatoes", loaded.draft.notes)
    }

    @Test fun `the video link is saved trimmed and loads back into the editor`() {
        val first = newEditor()
        first.onName("Chole")
        first.onVideoUrl("  https://youtu.be/abc123 ")
        first.finish()
        val id = (first.awaitState { it.finished != null }.finished as EditorResult.Done).id
        assertEquals("https://youtu.be/abc123", runBlocking { recipes.observeRecipe(id).first()!!.videoUrl })

        val editor = newEditor(id)
        assertEquals("https://youtu.be/abc123", editor.awaitState { !it.loading }.draft.videoUrl)
    }

    @Test fun `Enter in a step starts the next step and focuses it`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.goTo(EditorPage.METHOD)
        vm.onStep(0, "Boil\n")
        val split = vm.awaitState { it.draft.steps.size == 2 }
        assertEquals(listOf("Boil", ""), split.draft.steps)
        assertEquals(1, split.focusStep)
        vm.stepFocusHandled()
        vm.awaitState { it.focusStep == null }
    }

    @Test fun `going to the method page with no steps adds an empty one`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.goTo(EditorPage.METHOD)
        assertEquals(listOf(""), vm.awaitState { it.page == EditorPage.METHOD }.draft.steps)
    }

    @Test fun `back on the first page asks to close`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.next()
        vm.awaitState { it.page == EditorPage.INGREDIENTS }
        assertTrue(vm.back())
        vm.awaitState { it.page == EditorPage.DETAILS }
        assertFalse(vm.back())
    }

    @Test fun `servings stepper never goes below empty`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.changeServings(1)
        vm.awaitState { it.draft.servings == 1 }
        vm.changeServings(-1)
        vm.awaitState { it.draft.servings == null }
        vm.changeServings(-1)
        vm.changeServings(2)
        vm.awaitState { it.draft.servings == 2 } // counted up from empty, not from -1
    }

    @Test fun `nothing is listed until something is typed, and clearing the search hides the matches again`() {
        val vm = newEditor()
        vm.addPotato() // the ingredient list has loaded, and a recipe uses something
        assertTrue(vm.state.value.chips.isEmpty())
        assertNull(vm.state.value.newIngredientName)
        vm.onSearch("on")
        assertEquals(listOf("Onion"), vm.awaitState { it.search == "on" }.chips.map { it.option.name })
        vm.onSearch("  ")
        val cleared = vm.awaitState { it.search == "  " }
        assertTrue(cleared.chips.isEmpty())
        assertEquals(0, cleared.moreChips)
        assertNull(cleared.newIngredientName)
    }

    @Test fun `search finds ingredients and offers to add only a missing one`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.onSearch("aloo")
        val found = vm.awaitState { s -> s.chips.isNotEmpty() && s.search == "aloo" }
        assertEquals(listOf("Potato"), found.chips.map { it.option.name })
        // "aloo" is Potato's Hindi name: offering to add it again would make a duplicate that can't be removed.
        assertNull(found.newIngredientName)
        vm.onSearch("potato")
        assertNull(vm.awaitState { it.search == "potato" }.newIngredientName)
        vm.onSearch("jeera")
        assertEquals("jeera", vm.awaitState { it.search == "jeera" }.newIngredientName)
    }

    @Test fun `a new recipe comes back in the same editor after Android closes the app`() {
        val handle = SavedStateHandle()
        val first = newEditor(savedState = handle)
        first.awaitState { !it.loading }
        first.onName("Aloo jeera")
        first.flush()
        first.awaitState { it.saveStatus == SaveStatus.SAVED }

        // The process is killed in the background (e.g. while the camera is open); only saved state survives.
        val again = newEditor(savedState = handle)
        val restored = again.awaitState { !it.loading }
        assertEquals("Aloo jeera", restored.draft.name)
        assertTrue(restored.isNew)
        again.onDescription("Dry and quick")
        again.flush()
        again.awaitState { it.saveStatus == SaveStatus.SAVED }
        assertEquals(1, awaitSummaries { true }.size)
    }

    @Test fun `an existing recipe is never replaced by edits that arrive before it loads`() {
        val first = newEditor()
        first.onName("Aloo jeera")
        first.addPotato()
        first.finish()
        val id = (first.awaitState { it.finished != null }.finished as EditorResult.Done).id

        val editor = newEditor(id)
        editor.onNotes("typed before the recipe arrived") // e.g. a camera photo landing right after the app restarts
        val loaded = editor.awaitState { !it.loading }
        assertEquals("Aloo jeera", loaded.draft.name)
        assertEquals(1, loaded.draft.ingredients.size)
    }

    @Test fun `an amount that isn't a number keeps the sheet open and says so`() {
        val vm = newEditor()
        vm.open("Potato")
        vm.onPlannedQty("2-3")
        assertTrue(vm.awaitState { it.picker?.plannedQty == "2-3" }.picker!!.plannedUnreadable)
        vm.confirmPicker()
        assertNotNull(vm.state.value.picker)
        assertTrue(vm.state.value.draft.ingredients.isEmpty())

        vm.onPlannedQty("2")
        vm.confirmPicker()
        val line = vm.awaitState { it.picker == null }.draft.ingredients.single()
        assertEquals(Amount(2.0, MeasureUnit.PIECE), line.planned)
    }

    @Test fun `an ingredient already in the recipe shows as added`() {
        val vm = newEditor()
        vm.addPotato()
        vm.onSearch("o") // matches Potato and Onion
        val chips = vm.awaitState { it.search == "o" }.chips.associate { it.option.name to it.added }
        assertEquals(true, chips["Potato"])
        assertEquals(false, chips["Onion"])
    }

    private fun addManyVegetables() = runBlocking {
        ingredients.applySeed(seed.copy(ingredients = (1..200).map { SeedIngredient("veg$it", "Veg %03d".format(it), category = "vegetable") }))
    }

    @Test fun `a short search shows the best 60 matches and says how many more`() {
        addManyVegetables()
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.onSearch("veg")
        var state = vm.awaitState { it.search == "veg" && it.chips.isNotEmpty() }
        assertEquals(60, state.chips.size)
        assertEquals(140, state.moreChips)
        assertTrue(state.chips.first().option.name.startsWith("Veg"))
        vm.onSearch("potato")
        state = vm.awaitState { it.search == "potato" }
        assertEquals(listOf("Potato"), state.chips.map { it.option.name })
        assertEquals(0, state.moreChips)
    }

    @Test fun `the editor offers phrases from other recipes and the built-in list`() {
        runBlocking { recipes.save(Recipe(name = "X", steps = listOf("Heat the ghee, add the cumin."))) }
        val y = runBlocking { recipes.save(Recipe(name = "Y", steps = listOf("Boil the rajma."))) }
        val vm = newEditor(y, builtInPhrases = { listOf("Serve hot with") })
        val texts = vm.awaitState { it.phraseBook.phrases.isNotEmpty() }.phraseBook.phrases.map { it.text }
        assertTrue(texts.toString(), "Heat the ghee" in texts)
        assertTrue(texts.toString(), "Serve hot with" in texts)
        assertFalse(texts.toString(), "Boil the rajma" in texts)
    }

    @Test fun `hint ingredients follow the ingredients page with their other names`() {
        val vm = newEditor()
        vm.addPotato()
        assertEquals(listOf(HintIngredient("Potato", listOf("aloo"))), vm.awaitState { it.hintIngredients.isNotEmpty() }.hintIngredients)
    }

    // --- labels

    @Test fun `picked meals, courses and main ingredients are saved`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.onName("Poha")
        vm.toggleMeal(com.homecookbook.app.domain.Meal.BREAKFAST)
        vm.toggleMeal(com.homecookbook.app.domain.Meal.SNACK)
        vm.toggleMeal(com.homecookbook.app.domain.Meal.SNACK)
        vm.toggleCourse(com.homecookbook.app.domain.Course.MAIN_COURSE)
        vm.toggleMainIngredient("Rice")
        vm.flush()
        val saved = awaitSummaries { it.isNotEmpty() }.single().labels
        assertEquals(listOf(com.homecookbook.app.domain.Meal.BREAKFAST), saved.meals)
        assertEquals(listOf(com.homecookbook.app.domain.Course.MAIN_COURSE), saved.courses)
        assertEquals(listOf("Rice"), saved.mainIngredients)
    }

    @Test fun `veg or non-veg follows the ingredients until one is picked, and a second tap goes back`() {
        val chicken = runBlocking {
            db.ingredientDao().insertIngredient(
                com.homecookbook.app.data.IngredientEntity(name = "Chicken", aliases = "", category = "meat", builtInKey = "chicken"),
            )
        }
        val vm = newEditor()
        vm.addPotato()
        assertEquals(com.homecookbook.app.domain.Diet.VEG, vm.state.value.draft.autoDiet)
        vm.onSearch("Chicken")
        val option = vm.awaitState { s -> s.chips.any { it.option.name == "Chicken" } }.chips.first { it.option.name == "Chicken" }.option
        vm.openPicker(option); vm.confirmPicker()
        val withChicken = vm.awaitState { it.draft.ingredients.size == 2 }.draft
        assertTrue(withChicken.ingredients.single { it.ingredientId == chicken }.nonVeg)
        assertEquals(com.homecookbook.app.domain.Diet.NON_VEG, withChicken.autoDiet)
        assertNull(withChicken.labels.diet)

        vm.pickDiet(com.homecookbook.app.domain.Diet.VEG)
        vm.awaitState { it.draft.labels.diet == com.homecookbook.app.domain.Diet.VEG }
        vm.pickDiet(com.homecookbook.app.domain.Diet.VEG)
        vm.awaitState { it.draft.labels.diet == null }
    }

    @Test fun `a new main ingredient is picked, takes a known spelling, and is offered in the next recipe`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.onName("Soya pulao")
        vm.addMainIngredient("  soya chunks ")
        vm.addMainIngredient("rice")
        vm.addMainIngredient("Soya Chunks")
        vm.awaitState { it.draft.labels.mainIngredients == listOf("soya chunks", "Rice") && "soya chunks" in it.mainIngredientChoices }
        vm.flush()
        awaitSummaries { it.isNotEmpty() }

        val next = newEditor()
        val choices = next.awaitState { !it.loading && "soya chunks" in it.mainIngredientChoices }.mainIngredientChoices
        assertEquals(com.homecookbook.app.domain.MainIngredients.builtIn, choices.take(com.homecookbook.app.domain.MainIngredients.builtIn.size))
    }

    @Test fun `labels are kept when a recipe is opened again`() {
        val id = runBlocking {
            recipes.save(
                Recipe(
                    name = "Kheer",
                    labels = com.homecookbook.app.domain.RecipeLabels(
                        diet = com.homecookbook.app.domain.Diet.VEG,
                        courses = listOf(com.homecookbook.app.domain.Course.DESSERT),
                    ),
                ),
            )
        }
        val vm = newEditor(id)
        val draft = vm.awaitState { !it.loading }.draft
        assertEquals(com.homecookbook.app.domain.Diet.VEG, draft.labels.diet)
        assertEquals(listOf(com.homecookbook.app.domain.Course.DESSERT), draft.labels.courses)
    }

    @Test fun `tapping the veg or non-veg the ingredients already show keeps it automatic`() {
        val vm = newEditor()
        vm.addPotato()
        vm.pickDiet(com.homecookbook.app.domain.Diet.VEG)
        assertNull(vm.state.value.draft.labels.diet)
        vm.pickDiet(com.homecookbook.app.domain.Diet.NON_VEG)
        vm.awaitState { it.draft.labels.diet == com.homecookbook.app.domain.Diet.NON_VEG }
        vm.pickDiet(com.homecookbook.app.domain.Diet.NON_VEG)
        vm.awaitState { it.draft.labels.diet == null }
    }

    @Test fun `a main ingredient is unpicked whatever its letter case`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.addMainIngredient("Mushroom")
        vm.toggleMainIngredient("mushroom")
        assertEquals(emptyList<String>(), vm.state.value.draft.labels.mainIngredients)
    }

    @Test fun `picking an import-made ingredient by hand adopts it`() {
        runBlocking {
            val id = ingredients.addIngredient("Kirsch")
            db.openHelper.writableDatabase.execSQL("UPDATE ingredients SET addedByImport = 1 WHERE id = $id")
        }
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.onSearch("Kirsch")
        vm.openPicker(vm.awaitState { s -> s.chips.any { it.option.name == "Kirsch" } }.chips.first { it.option.name == "Kirsch" }.option)
        vm.awaitState { it.picker != null }
        vm.onPlannedQty("1")
        vm.confirmPicker()
        val deadline = System.currentTimeMillis() + 5_000
        while (runBlocking { db.backupDao().ingredients() }.single { it.name == "Kirsch" }.addedByImport) {
            check(System.currentTimeMillis() < deadline) { "Kirsch was never adopted" }
            Thread.sleep(20)
        }
    }

    @Test fun `import message shows once`() {
        val vm = EditorViewModel(0, recipes, ingredients, photos, 60_000, SavedStateHandle(), { emptyList() }, "Read from your file.")
            .also { editors += it }
        assertEquals("Read from your file.", vm.awaitState { !it.loading }.message)
        vm.messageShown()
        vm.awaitState { it.message == null }
    }

    // --- parts

    private fun EditorViewModel.addLine(name: String) {
        val before = awaitState { !it.loading }.draft.ingredients.size
        open(name); onPlannedQty("1"); confirmPicker()
        awaitState { it.picker == null && it.draft.ingredients.size == before + 1 }
    }

    /** Adds a part from the new-part sheet and waits until its title shows. */
    private fun EditorViewModel.addPart(name: String) {
        val before = awaitState { !it.loading }.titles()
        openNewPart(); savePart(name)
        awaitState { it.partSheet == null && it.titles() == before + 1 }
    }

    // Read from a state that awaitState returned, never from state.value straight after an action: the state is
    // built off the main thread whenever the ingredient list changes (each new line adopts its ingredient), so a
    // read made at once can still see the state from before the action.
    private fun EditorUiState.rows() = IngredientParts.rows(draft.ingredients, draft.emptyParts)
    private fun EditorUiState.parts() = draft.ingredients.map { it.part }
    private fun EditorUiState.titles() = rows().count { it is IngredientRow.Title }

    /** Sauce[Potato, Onion], Dough[Toor dal]. */
    private fun twoParts(): EditorViewModel {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.addPart("Sauce"); vm.addLine("Potato"); vm.addLine("Onion")
        vm.addPart("Dough"); vm.addLine("Toor dal")
        return vm
    }

    @Test fun `a new part takes the next ingredients`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.openNewPart()
        assertNull(vm.awaitState { it.partSheet != null }.partSheet!!.row)
        vm.savePart("  pizza sauce ")
        val added = vm.awaitState { it.partSheet == null && it.draft.emptyParts.isNotEmpty() }
        assertEquals(listOf(IngredientRow.Title("Pizza sauce", empty = true)), added.rows())
        vm.addLine("Potato")
        val withLine = vm.awaitState { it.draft.ingredients.size == 1 }
        assertEquals(listOf("Pizza sauce"), withLine.parts())
        assertTrue(withLine.draft.emptyParts.isEmpty())
        vm.flush()
        val id = vm.awaitState { it.saveStatus == SaveStatus.SAVED }.let { runBlocking { recipes.observeSummaries().first { s -> s.isNotEmpty() }.single().id } }
        assertEquals("Pizza sauce", runBlocking { recipes.observeRecipe(id).first()!!.ingredients.single().part })
    }

    @Test fun `ticking optional marks the line and it is saved`() {
        val vm = newEditor()
        vm.open("Potato")
        assertFalse(vm.awaitState { it.picker != null }.picker!!.optional)
        vm.toggleOptional()
        vm.awaitState { it.picker!!.optional }
        vm.confirmPicker()
        assertTrue(vm.awaitState { it.picker == null && it.draft.ingredients.size == 1 }.draft.ingredients.single().optional)
        vm.flush()
        val id = vm.awaitState { it.saveStatus == SaveStatus.SAVED }.let { runBlocking { recipes.observeSummaries().first { s -> s.isNotEmpty() }.single().id } }
        assertTrue(runBlocking { recipes.observeRecipe(id).first()!!.ingredients.single().optional })
    }

    @Test fun `editing an optional line keeps it optional until unticked`() {
        val vm = newEditor()
        vm.open("Potato"); vm.toggleOptional(); vm.confirmPicker()
        vm.awaitState { it.picker == null && it.draft.ingredients.size == 1 }

        vm.openPickerForEdit(0)
        assertTrue(vm.awaitState { it.picker != null }.picker!!.optional)
        vm.onPlannedQty("7")
        vm.confirmPicker()
        val edited = vm.awaitState { it.picker == null && it.draft.ingredients.single().planned.qty == 7.0 }
        assertTrue(edited.draft.ingredients.single().optional)

        vm.openPickerForEdit(0)
        vm.awaitState { it.picker != null }
        vm.toggleOptional()
        vm.confirmPicker()
        assertFalse(vm.awaitState { it.picker == null && !it.draft.ingredients.single().optional }.draft.ingredients.single().optional)
    }

    @Test fun `an optional line keeps its part`() {
        val vm = newEditor()
        vm.addPart("Topping"); vm.addLine("Potato")
        vm.openPickerForEdit(0)
        vm.awaitState { it.picker != null }
        vm.toggleOptional()
        vm.confirmPicker()
        val done = vm.awaitState { it.picker == null && it.draft.ingredients.single().optional }
        assertEquals(listOf("Topping"), done.parts())
    }

    @Test fun `a blank part name is not added`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.openNewPart()
        vm.awaitState { it.partSheet != null }
        vm.savePart("   ")
        // The sheet stays open, so a name typed next still saves, and only that part is added.
        vm.savePart("Dough")
        assertEquals(listOf(EmptyPart("Dough", 0)), vm.awaitState { it.partSheet == null }.draft.emptyParts)
    }

    @Test fun `renaming a part renames all its lines`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.addPart("Dough"); vm.addLine("Potato"); vm.addLine("Onion")
        vm.openPart(0)
        val sheet = vm.awaitState { it.partSheet != null }.partSheet!!
        assertEquals("Dough", sheet.name)
        assertEquals(2, sheet.lineCount)
        vm.savePart("Pizza dough")
        vm.awaitState { it.partSheet == null && it.parts() == listOf("Pizza dough", "Pizza dough") }
    }

    @Test fun `removing a part keeps its ingredients under the part above`() {
        val vm = twoParts()
        vm.openPart(3)
        val sheet = vm.awaitState { it.partSheet != null }.partSheet!!
        assertEquals("Sauce", sheet.partAbove)
        assertEquals(1, sheet.lineCount)
        vm.removePart()
        vm.awaitState { it.partSheet == null && it.parts() == listOf("Sauce", "Sauce", "Sauce") }

        vm.openPart(0)
        assertNull(vm.awaitState { it.partSheet != null }.partSheet!!.partAbove)
        vm.removePart()
        val after = vm.awaitState { it.partSheet == null && it.parts() == listOf("", "", "") }
        assertEquals(3, after.draft.ingredients.size)
    }

    @Test fun `dragging a line past a title moves it into that part`() {
        val vm = twoParts()
        vm.moveRow(2, 3)
        val moved = vm.awaitState { it.parts() == listOf("Sauce", "Dough", "Dough") }
        assertEquals(listOf("Potato", "Onion", "Toor dal"), moved.draft.ingredients.map { it.ingredientName })
        vm.moveRow(0, 1) // a title never moves
        vm.onName("Pizza") // an edit made after it, so the state that shows it also shows anything the move did
        assertEquals(moved.draft, vm.awaitState { it.draft.name == "Pizza" }.draft.copy(name = ""))
    }

    @Test fun `removing the only line of a part leaves the part empty`() {
        val vm = twoParts()
        vm.openPickerForEdit(2)
        vm.removePickedLine()
        val after = vm.awaitState { it.picker == null && it.draft.ingredients.size == 2 }
        assertEquals(IngredientRow.Title("Dough", empty = true), after.rows().last())
    }

    @Test fun `updating a line keeps its part`() {
        val vm = twoParts()
        vm.openPickerForEdit(1) // Onion, the second line of Sauce
        vm.awaitState { it.picker?.editingIndex == 1 }
        vm.onPlannedQty("3")
        vm.confirmPicker()
        val after = vm.awaitState { it.picker == null && it.draft.ingredients[1].planned.qty == 3.0 }
        assertEquals("Onion", after.draft.ingredients[1].ingredientName)
        assertEquals(listOf("Sauce", "Sauce", "Dough"), after.parts())
    }

    @Test fun `an empty part is not kept after reopening`() {
        val vm = newEditor()
        vm.awaitState { !it.loading }
        vm.onName("Pizza")
        vm.addPart("Toppings")
        assertEquals(listOf(EmptyPart("Toppings", 0)), vm.awaitState { it.draft.name == "Pizza" && it.partSheet == null }.draft.emptyParts)
        vm.close()
        vm.awaitState { it.finished != null }
        val id = runBlocking { recipes.observeSummaries().first { it.isNotEmpty() }.single().id }
        val again = newEditor(id)
        assertTrue(again.awaitState { !it.loading }.draft.emptyParts.isEmpty())
    }
}
