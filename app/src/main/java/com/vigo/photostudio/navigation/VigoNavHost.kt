package com.vigo.photostudio.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.vigo.photostudio.ui.components.IntroOverlay
import com.vigo.photostudio.ui.components.animationsDisabled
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
    val n = remember(nav) {
        Nav(
            navigate = { route -> nav.navigate(route) { launchSingleTop = true } },
            back = { nav.popBackStack() },
        )
    }
    val skipIntro = animationsDisabled() || openedFromShare
    var showIntro by rememberSaveable { mutableStateOf(!skipIntro) }
    var reveal by rememberSaveable { mutableStateOf(skipIntro) }
    val ease = FastOutSlowInEasing
    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            // Vào: trượt nhẹ từ phải + hiện dần + phóng từ 96%; Ra: lùi nhẹ và mờ đi
            enterTransition = {
                slideInHorizontally(tween(340, easing = ease)) { it / 8 } +
                    fadeIn(tween(300, easing = ease)) + scaleIn(tween(340, easing = ease), initialScale = 0.96f)
            },
            exitTransition = { fadeOut(tween(200)) + scaleOut(tween(300, easing = ease), targetScale = 0.98f) },
            popEnterTransition = { fadeIn(tween(260)) + scaleIn(tween(300, easing = ease), initialScale = 0.98f) },
            popExitTransition = {
                slideOutHorizontally(tween(280, easing = ease)) { it / 8 } +
                    fadeOut(tween(240)) + scaleOut(tween(280, easing = ease), targetScale = 0.96f)
            },
        ) {
            composable(Routes.HOME) { HomeScreen(n, openedFromShare, entranceStart = reveal) }
            composable(Routes.ID_PHOTO) { IdPhotoScreen(n) }
            composable(Routes.PRINT) { PrintStudioScreen(n) }
            composable(Routes.EDITOR) { EditorScreen(n) }
            composable(Routes.BACKGROUND) { BackgroundScreen(n) }
            composable(Routes.FREE_EDIT) { FreeEditScreen(n) }
            composable(Routes.EXPORT) { ExportScreen(n) }
            composable(Routes.HISTORY) { HistoryScreen(n) }
        }
        if (showIntro) IntroOverlay(onReveal = { reveal = true }, onFinished = { reveal = true; showIntro = false })
    }
}
