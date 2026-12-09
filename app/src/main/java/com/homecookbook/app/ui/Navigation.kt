package com.homecookbook.app.ui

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
import com.homecookbook.app.ui.pdf.PdfPreviewRoute
import com.homecookbook.app.ui.settings.SettingsRoute
import kotlinx.serialization.Serializable

@Serializable object HomeDest
@Serializable data class RecipeDest(val id: Long)
@Serializable data class EditDest(val id: Long = 0)
@Serializable object SettingsDest
@Serializable data class PdfPreviewDest(val id: Long)
@Serializable object RecycleBinDest

@Composable
fun CookbookNavHost() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = HomeDest) {
        composable<HomeDest> {
            HomeRoute(
                onOpenRecipe = { nav.navigate(RecipeDest(it)) },
                onNewRecipe = { nav.navigate(EditDest()) },
                onOpenSettings = { nav.navigate(SettingsDest) },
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
            EditorRoute(recipeId = entry.toRoute<EditDest>().id) { result ->
                if (result is EditorResult.Done && result.wasNew) {
                    nav.navigate(RecipeDest(result.id)) { popUpTo<EditDest> { inclusive = true } }
                } else {
                    nav.popBackStack()
                }
            }
        }
        composable<SettingsDest> {
            SettingsRoute(onBack = { nav.popBackStack() }, onOpenBin = { nav.navigate(RecycleBinDest) })
        }
        composable<RecycleBinDest> {
            RecycleBinRoute(onBack = { nav.popBackStack() }, onOpenRecipe = { nav.navigate(RecipeDest(it)) })
        }
    }
}
