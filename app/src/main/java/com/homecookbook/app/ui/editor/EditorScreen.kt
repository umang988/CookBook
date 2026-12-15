package com.homecookbook.app.ui.editor

import com.homecookbook.app.domain.Course
import com.homecookbook.app.domain.Diet
import com.homecookbook.app.domain.Meal
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import com.homecookbook.app.domain.IngredientOption
import com.homecookbook.app.domain.MeasureUnit
import com.homecookbook.app.domain.PrepStateRef
import com.homecookbook.app.ui.appContainer
import com.homecookbook.app.ui.appViewModel
import com.homecookbook.app.ui.components.CookIcon
import com.homecookbook.app.ui.components.CookIcons
import com.homecookbook.app.ui.components.ReadableWidth
import com.homecookbook.app.ui.components.RoundNavButton
import com.homecookbook.app.ui.theme.extra
import java.io.File

@Composable
fun EditorRoute(recipeId: Long, initialMessage: String? = null, onFinished: (EditorResult) -> Unit) {
    val container = appContainer()
    val vm = appViewModel(key = "editor-$recipeId") {
        EditorViewModel(recipeId, it.recipes, it.ingredients, it.photos, savedState = createSavedStateHandle(), builtInPhrases = it::builtInPhrases, initialMessage = initialMessage)
    }
    val state by vm.state.collectAsStateWithLifecycle()

    var cameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    val pickPhotos = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { vm.importPhotos(it) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = cameraUri
        if (saved && uri != null) vm.importPhotos(listOf(uri))
    }

    // Leaving the app mid-typing must not lose anything still waiting for the autosave delay.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.flush() }
    LaunchedEffect(state.finished) { state.finished?.let(onFinished) }
    // An open sheet takes Back first (it closes); only then does Back change page or leave.
    BackHandler(enabled = state.picker == null && state.partSheet == null && state.finished == null) { if (!vm.back()) vm.close() }

    EditorScreen(
        state = state,
        photoFile = container.photos::file,
        actions = EditorActions(
            onClose = vm::close,
            onGoTo = vm::goTo,
            onNext = vm::next,
            onBack = { vm.back() },
            onFinish = vm::finish,
            onName = vm::onName,
            onDescription = vm::onDescription,
            onServings = vm::changeServings,
            onWeight = vm::onWeight,
            onWeightUnit = vm::onWeightUnit,
            onPickPhotos = { pickPhotos.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            onTakePhoto = {
                val uri = container.photos.newCameraUri()
                cameraUri = uri
                takePhoto.launch(uri)
            },
            onRemovePhoto = vm::removePhoto,
            onMakeCover = vm::makeCover,
            onSearch = vm::onSearch,
            onPick = vm::openPicker,
            onEditLine = vm::openPickerForEdit,
            onMoveLine = vm::moveRow,
            onAddNewIngredient = vm::addNewIngredient,
            onStep = vm::onStep,
            onRemoveStep = vm::removeStep,
            onMoveStep = vm::moveStep,
            onStepFocusHandled = vm::stepFocusHandled,
            onNotes = vm::onNotes,
            onVideoUrl = vm::onVideoUrl,
            onMessageShown = vm::messageShown,
            onPickDiet = vm::pickDiet,
            onToggleMeal = vm::toggleMeal,
            onToggleCourse = vm::toggleCourse,
            onToggleMainIngredient = vm::toggleMainIngredient,
            onAddMainIngredient = vm::addMainIngredient,
            onNewPart = vm::openNewPart,
            onEditPart = vm::openPart,
        ),
        sheetActions = SheetActions(
            onToggleState = vm::toggleState,
            onAddNewState = vm::addNewState,
            onPlannedQty = vm::onPlannedQty,
            onPlannedUnit = vm::onPlannedUnit,
            onActualQty = vm::onActualQty,
            onActualUnit = vm::onActualUnit,
            onShowActual = vm::showActual,
            onConfirm = vm::confirmPicker,
            onRemove = vm::removePickedLine,
            onDismiss = vm::closePicker,
            onToggleOptional = vm::toggleOptional,
        ),
        partActions = PartSheetActions(onSave = vm::savePart, onRemove = vm::removePart, onDismiss = vm::closePartSheet),
    )
}

class EditorActions(
    val onClose: () -> Unit,
    val onGoTo: (EditorPage) -> Unit,
    val onNext: () -> Unit,
    val onBack: () -> Unit,
    val onFinish: () -> Unit,
    val onName: (String) -> Unit,
    val onDescription: (String) -> Unit,
    val onServings: (Int) -> Unit,
    val onWeight: (String) -> Unit,
    val onWeightUnit: (MeasureUnit) -> Unit,
    val onPickPhotos: () -> Unit,
    val onTakePhoto: () -> Unit,
    val onRemovePhoto: (String) -> Unit,
    val onMakeCover: (String) -> Unit,
    val onSearch: (String) -> Unit,
    val onPick: (IngredientOption) -> Unit,
    /** The line's index in the saved list (not its row on the page). */
    val onEditLine: (Int) -> Unit,
    /** Row positions as the Ingredients page lists them, part titles included; a line moved past a title joins that part. */
    val onMoveLine: (Int, Int) -> Unit,
    val onAddNewIngredient: (String) -> Unit,
    val onStep: (Int, String) -> Unit,
    val onRemoveStep: (Int) -> Unit,
    val onMoveStep: (Int, Int) -> Unit,
    val onStepFocusHandled: () -> Unit,
    val onNotes: (String) -> Unit,
    val onVideoUrl: (String) -> Unit,
    val onMessageShown: () -> Unit,
    val onPickDiet: (Diet) -> Unit = {},
    val onToggleMeal: (Meal) -> Unit = {},
    val onToggleCourse: (Course) -> Unit = {},
    val onToggleMainIngredient: (String) -> Unit = {},
    val onAddMainIngredient: (String) -> Unit = {},
    val onNewPart: () -> Unit = {},
    /** [row] is the part title's row on the Ingredients page. */
    val onEditPart: (row: Int) -> Unit = {},
)

class SheetActions(
    val onToggleState: (PrepStateRef) -> Unit,
    val onAddNewState: (String) -> Unit,
    val onPlannedQty: (String) -> Unit,
    val onPlannedUnit: (MeasureUnit?) -> Unit,
    val onActualQty: (String) -> Unit,
    val onActualUnit: (MeasureUnit?) -> Unit,
    val onShowActual: () -> Unit,
    val onConfirm: () -> Unit,
    val onRemove: () -> Unit,
    val onDismiss: () -> Unit,
    val onToggleOptional: () -> Unit = {},
)

class PartSheetActions(val onSave: (String) -> Unit, val onRemove: () -> Unit, val onDismiss: () -> Unit)

/** Room left at the bottom of every page so the round Back/Next buttons never cover content. */
internal val PageBottomSpace = 104.dp

/** The room a page leaves at its bottom: [PageBottomSpace] while Back/Next float over it, a little when they don't. */
internal val LocalPageBottomSpace = staticCompositionLocalOf { PageBottomSpace }

/** How much of the editor's chrome fits: all of it upright, one top row sideways, none above a sideways keyboard. */
private enum class Chrome { FULL, ONE_ROW, NONE }

/** Below this height the chrome shares one row; below [NoChromeHeight] (the keyboard is up sideways) it hides. */
private val OneRowHeight = 480.dp
private val NoChromeHeight = 240.dp

@Composable
fun EditorScreen(
    state: EditorUiState,
    photoFile: (String) -> File,
    actions: EditorActions,
    sheetActions: SheetActions,
    partActions: PartSheetActions = PartSheetActions({}, {}, {}),
) {
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let { message ->
            // A long message (what an import wants checked) stays up longer, with a way to close it.
            val long = message.length > 60
            snackbar.showSnackbar(
                message,
                withDismissAction = long,
                duration = if (long) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            actions.onMessageShown()
        }
    }

    // True while a Method step is typed in: the hint strip takes the bottom, so Back/Next step aside.
    var typingStep by remember { mutableStateOf(false) }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            // Sideways the screen is short, and with the keyboard up only a strip is left: the chrome gives way to the page.
            val chrome = when {
                maxHeight < NoChromeHeight -> Chrome.NONE
                maxHeight < OneRowHeight -> Chrome.ONE_ROW
                else -> Chrome.FULL
            }
            Column(Modifier.fillMaxSize()) {
                when (chrome) {
                    Chrome.FULL -> {
                        TopBar(state.saveStatus, actions.onClose)
                        Progress(state.page, actions.onGoTo, Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                    }
                    Chrome.ONE_ROW -> TopBar(
                        state.saveStatus,
                        actions.onClose,
                        middle = { Progress(state.page, actions.onGoTo, Modifier.weight(1f).padding(horizontal = 12.dp)) },
                        end = {
                            Spacer(Modifier.width(12.dp))
                            BackButton(state.page, actions, Modifier.size(40.dp))
                            Spacer(Modifier.width(8.dp))
                            NextButton(state.page, actions, Modifier.size(40.dp))
                        },
                    )
                    Chrome.NONE -> Unit
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    if (!state.loading) {
                        CompositionLocalProvider(LocalPageBottomSpace provides if (chrome == Chrome.FULL) PageBottomSpace else 24.dp) {
                            AnimatedContent(
                                targetState = state.page,
                                transitionSpec = {
                                    val direction = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                    (fadeIn(tween(200)) + slideInHorizontally(tween(220)) { width -> direction * width / 14 })
                                        .togetherWith(fadeOut(tween(120)))
                                },
                                label = "editor page",
                                modifier = Modifier.widthIn(max = ReadableWidth),
                            ) { page ->
                                when (page) {
                                    EditorPage.DETAILS -> DetailsPage(state, photoFile, actions)
                                    EditorPage.INGREDIENTS -> IngredientsPage(state, actions)
                                    EditorPage.METHOD -> MethodPage(state, actions, onTyping = { typingStep = it })
                                    EditorPage.NOTES -> NotesPage(state, actions)
                                }
                            }
                        }
                    }
                    if (chrome == Chrome.FULL && !(state.page == EditorPage.METHOD && typingStep)) {
                        NavButtons(state.page, actions, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }

    state.picker?.let { picker -> IngredientSheet(picker, state.pickerOptionStates, sheetActions) }
    state.partSheet?.let { sheet -> PartNameSheet(sheet, partActions) }
}

/** Close on the left and the save status on the right; sideways the progress and Back/Next join the same row. */
@Composable
private fun TopBar(
    status: SaveStatus,
    onClose: () -> Unit,
    middle: @Composable RowScope.() -> Unit = { Spacer(Modifier.weight(1f)) },
    end: @Composable RowScope.() -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(52.dp).padding(start = 6.dp, end = 20.dp),
    ) {
        IconButton(onClick = onClose) { CookIcon(CookIcons.Close, "Close", size = 24.dp) }
        middle()
        when (status) {
            SaveStatus.SAVING -> Text("Saving…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.muted)
            SaveStatus.SAVED -> Row(verticalAlignment = Alignment.CenterVertically) {
                CookIcon(CookIcons.Saved, null, tint = MaterialTheme.extra.saved, size = 16.dp)
                Spacer(Modifier.width(4.dp))
                Text("Saved", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.saved)
            }
            SaveStatus.IDLE -> Unit
        }
        end()
    }
}

/** Four thin segments; tapping one jumps to that page. */
@Composable
private fun Progress(page: EditorPage, onGoTo: (EditorPage) -> Unit, modifier: Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        EditorPage.entries.forEach { p ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(24.dp)
                    .clickable(role = Role.Tab) { onGoTo(p) }
                    .semantics { contentDescription = "Go to ${p.title}" },
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (p.ordinal <= page.ordinal) MaterialTheme.colorScheme.primary else MaterialTheme.extra.hairline),
                )
            }
        }
    }
}

@Composable
private fun NavButtons(page: EditorPage, actions: EditorActions, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        if (page != EditorPage.DETAILS) BackButton(page, actions) else Spacer(Modifier.size(44.dp))
        Spacer(Modifier.weight(1f))
        NextButton(page, actions)
    }
}

/** Back to the previous page; the first page has none. */
@Composable
private fun BackButton(page: EditorPage, actions: EditorActions, modifier: Modifier = Modifier) {
    if (page != EditorPage.DETAILS) RoundNavButton(CookIcons.Back, "Back", actions.onBack, filled = false, modifier = modifier)
}

/** On to the next page, or Finish on the last. */
@Composable
private fun NextButton(page: EditorPage, actions: EditorActions, modifier: Modifier = Modifier) {
    val next = EditorPage.entries.getOrNull(page.ordinal + 1)
    if (next != null) {
        RoundNavButton(CookIcons.NextBold, "Next: ${next.title}", actions.onNext, filled = true, modifier = modifier)
    } else {
        RoundNavButton(CookIcons.CheckBold, "Finish", actions.onFinish, filled = true, modifier = modifier)
    }
}

/** "2 of 4 · Ingredients" over the page title. */
@Composable
internal fun PageHeader(page: EditorPage, modifier: Modifier = Modifier, title: String = page.title) {
    Column(modifier.padding(top = 10.dp, bottom = 14.dp)) {
        val optional = if (page == EditorPage.NOTES) " (optional)" else ""
        Text("${page.ordinal + 1} of ${EditorPage.entries.size} · ${page.title}$optional", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.extra.muted)
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium)
    }
}
