package com.gbz.pocketscan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

val LocalContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided")
}

/** Creates a ViewModel scoped to the current NavBackStackEntry / Activity using the manual DI container. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (AppContainer) -> VM): VM {
    val container = LocalContainer.current
    return viewModel(factory = viewModelFactory { initializer { create(container) } })
}
