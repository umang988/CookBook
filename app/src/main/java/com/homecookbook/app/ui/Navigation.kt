package com.homecookbook.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.homecookbook.app.ui.bin.RecycleBinRoute
import com.homecookbook.app.ui.detail.DetailRoute
import com.homecookbook.app.ui.editor.EditorResult
import com.homecookbook.app.ui.editor.EditorRoute
import com.homecookbook.app.ui.home.HomeRoute
import com.homecookbook.app.ui.importer.AiImportRoute
import com.homecookbook.app.ui.importer.ImportMimeTypes
import com.homecookbook.app.ui.importer.ImportRoute
import com.homecookbook.app.ui.pdf.PdfPreviewRoute
import com.homecookbook.app.ui.settings.SettingsRoute
import kotlinx.serialization.Serializable

@Serializable object HomeDest
@Serializable data class RecipeDest(val id: Long)
@Serializable data class EditDest(val id: Long = 0, val imported: Boolean = false, val message: String? = null)
@Serializable object SettingsDest
@Serializable data class PdfPreviewDest(val id: Long)
@Serializable object RecycleBinDest
@Serializable data class AiImportDest(val thenImport: Boolean = false, val change: Boolean = false)
@Serializable data class ImportDest(val uri: String)

@Composable
fun CookbookNavHost() {
    val nav = rememberNavController()
    val container = appContainer()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked ->
        if (picked != null) nav.navigate(ImportDest(picked.toString()))
    }
    NavHost(navController = nav, startDestination = HomeDest) {
        composable<HomeDest> {
            HomeRoute(
                onOpenRecipe = { nav.navigate(RecipeDest(it)) },
                onNewRecipe = { nav.navigate(EditDest()) },
                onOpenSettings = { nav.navigate(SettingsDest) },
                onImport = {
                    if (container.importKey.key.value.isNullOrBlank()) nav.navigate(AiImportDest(thenImport = true))
                    else pick.launch(ImportMimeTypes)
                },
            )
        }
        composable<RecipeDest> { entry ->
            DetailRoute(
                recipeId = entry.toRoute<RecipeDest>().id,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate(EditDest(it)) },
                onViewPdf = { nav.navigate(PdfPreviewDest(it)) },
            )
        }
        composable<PdfPreviewDest> { entry ->
            PdfPreviewRoute(recipeId = entry.toRoute<PdfPreviewDest>().id, onBack = { nav.popBackStack() })
        }
        composable<EditDest> { entry ->
            val dest = entry.toRoute<EditDest>()
            EditorRoute(recipeId = dest.id, initialMessage = dest.message) { result ->
                if (dest.imported) {
                    // An imported recipe is already in the cookbook: leaving the editor shows its page.
                    val id = (result as? EditorResult.Done)?.id ?: dest.id
                    nav.navigate(RecipeDest(id)) { popUpTo<EditDest> { inclusive = true } }
                } else if (result is EditorResult.Done && result.wasNew) {
                    nav.navigate(RecipeDest(result.id)) { popUpTo<EditDest> { inclusive = true } }
                } else {
                    nav.popBackStack()
                }
            }
        }
        composable<SettingsDest> {
            SettingsRoute(
                onBack = { nav.popBackStack() },
                onOpenBin = { nav.navigate(RecycleBinDest) },
                onOpenAiImport = { nav.navigate(AiImportDest(change = true)) },
            )
        }
        composable<AiImportDest> { entry ->
            AiImportRoute(
                thenImport = entry.toRoute<AiImportDest>().thenImport,
                change = entry.toRoute<AiImportDest>().change,
                onBack = { nav.popBackStack() },
                onPicked = { picked ->
                    if (picked != null) nav.navigate(ImportDest(picked.toString())) { popUpTo<AiImportDest> { inclusive = true } }
                    else nav.popBackStack()
                },
            )
        }
        composable<ImportDest> { entry ->
            ImportRoute(
                uri = entry.toRoute<ImportDest>().uri,
                onBack = { nav.popBackStack() },
                onDone = { id, message ->
                    nav.navigate(EditDest(id, imported = true, message = message)) { popUpTo<ImportDest> { inclusive = true } }
                },
                onOpenAiImport = { nav.navigate(AiImportDest(change = true)) },
                onTypeItIn = { nav.navigate(EditDest()) { popUpTo<ImportDest> { inclusive = true } } },
            )
        }
        composable<RecycleBinDest> {
            RecycleBinRoute(onBack = { nav.popBackStack() }, onOpenRecipe = { nav.navigate(RecipeDest(it)) })
        }
    }
}
