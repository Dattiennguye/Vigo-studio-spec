package com.vigo.photostudio.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.vigo.photostudio.feature.background.BackgroundScreen
import com.vigo.photostudio.feature.editor.EditorScreen
import com.vigo.photostudio.feature.export.ExportScreen
import com.vigo.photostudio.feature.freeedit.FreeEditScreen
import com.vigo.photostudio.feature.history.HistoryScreen
import com.vigo.photostudio.feature.home.HomeScreen
import com.vigo.photostudio.feature.idphoto.IdPhotoScreen
import com.vigo.photostudio.feature.printstudio.PrintStudioScreen

object Routes {
    const val HOME = "home"
    const val ID_PHOTO = "idphoto"
    const val PRINT = "printstudio"
    const val EDITOR = "editor"
    const val BACKGROUND = "background"
    const val FREE_EDIT = "freeedit"
    const val EXPORT = "export"
    const val HISTORY = "history"
}

/** Điều hướng chung giữa các module: chuyển ảnh kết quả sang module khác qua Workspace. */
class Nav(private val navigate: (String) -> Unit, val back: () -> Unit) {
    fun go(route: String) = navigate(route)
}

@Composable
fun VigoNavHost(openedFromShare: Boolean) {
    val nav = rememberNavController()
    val n = Nav(
        navigate = { route -> nav.navigate(route) { launchSingleTop = true } },
        back = { nav.popBackStack() },
    )
    NavHost(
        navController = nav,
        startDestination = Routes.HOME,
        enterTransition = { slideInHorizontally(tween(260)) { it / 6 } + fadeIn(tween(260)) },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(220)) },
        popExitTransition = { slideOutHorizontally(tween(220)) { it / 6 } + fadeOut(tween(220)) },
    ) {
        composable(Routes.HOME) { HomeScreen(n, openedFromShare) }
        composable(Routes.ID_PHOTO) { IdPhotoScreen(n) }
        composable(Routes.PRINT) { PrintStudioScreen(n) }
        composable(Routes.EDITOR) { EditorScreen(n) }
        composable(Routes.BACKGROUND) { BackgroundScreen(n) }
        composable(Routes.FREE_EDIT) { FreeEditScreen(n) }
        composable(Routes.EXPORT) { ExportScreen(n) }
        composable(Routes.HISTORY) { HistoryScreen(n) }
    }
}
