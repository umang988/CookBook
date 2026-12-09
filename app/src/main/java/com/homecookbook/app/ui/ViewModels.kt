package com.homecookbook.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.homecookbook.app.AppContainer
import com.homecookbook.app.CookbookApp

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as CookbookApp).container

/**
 * A screen ViewModel built from the app's hand-wired dependencies. [key] separates instances, e.g. per recipe id.
 * [create] runs with the [CreationExtras] in scope, so a ViewModel can take `createSavedStateHandle()`.
 */
@Composable
inline fun <reified VM : ViewModel> appViewModel(key: String? = null, crossinline create: CreationExtras.(AppContainer) -> VM): VM {
    val container = appContainer()
    return viewModel(key = key, factory = viewModelFactory { initializer { create(container) } })
}
