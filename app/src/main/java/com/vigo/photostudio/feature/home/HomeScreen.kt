package com.vigo.photostudio.feature.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vigo.photostudio.core.image.BitmapUtils
import com.vigo.photostudio.data.repository.Workspace
import com.vigo.photostudio.navigation.Nav
import com.vigo.photostudio.navigation.Routes
import com.vigo.photostudio.ui.components.animationsDisabled
import com.vigo.photostudio.ui.components.bouncyClickable
import com.vigo.photostudio.ui.components.staggeredEntrance
import com.vigo.photostudio.ui.theme.VigoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(val workspace: Workspace) : ViewModel()

private data class Feature(val no: String, val title: String, val desc: String, val icon: ImageVector, val route: String)

private val features = listOf(
    Feature("01", "Photo ID", "Ảnh thẻ 2×3, 3×4, 4×6 và tùy chỉnh", Icons.Filled.Badge, Routes.ID_PHOTO),
    Feature("02", "Print Studio", "Ghép ảnh lên 10×15, 13×18, A4", Icons.Filled.Print, Routes.PRINT),
    Feature("03", "Photo Editor", "Sáng, màu, tương phản, độ nét", Icons.Filled.Tune, Routes.EDITOR),
    Feature("04", "Background", "Tách nền, thay nền trắng, xanh, đỏ", Icons.Filled.AutoFixHigh, Routes.BACKGROUND),
    Feature("05", "Free Edit", "Cắt, xoay, lật, chèn ảnh, resize", Icons.Filled.Crop, Routes.FREE_EDIT),
    Feature("06", "Export Center", "JPG, PNG, WebP · DPI · chất lượng", Icons.Filled.IosShare, Routes.EXPORT),
)

@Composable
fun HomeScreen(nav: Nav, openedFromShare: Boolean, entranceStart: Boolean = true, vm: HomeViewModel = hiltViewModel()) {
    val current by vm.workspace.current.collectAsStateWithLifecycle()
    var thumb by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(current?.version) {
        thumb = current?.let { img ->
            runCatching {
                img.bitmap?.let { BitmapUtils.fitLongEdge(it, 300).asImageBitmap() }
                    ?: vm.workspace.loadPreview(img).bitmap.let { BitmapUtils.fitLongEdge(it, 300) }.asImageBitmap()
            }.getOrNull()
        }
    }
    // Hiệu ứng xuất hiện chỉ chạy lần đầu; quay lại trang chủ không chạy lại.
    var played by rememberSaveable { mutableStateOf(false) }
    val skip = played || animationsDisabled()
    LaunchedEffect(entranceStart) {
        if (entranceStart && !played) { delay(1200); played = true }
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + navBottom),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).staggeredEntrance(0, entranceStart, skip),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("VIGO", style = MaterialTheme.typography.labelLarge, color = VigoColors.Primary)
                    Text("Photo Studio", style = MaterialTheme.typography.headlineMedium)
                    Text("Xử lý trực tiếp trên điện thoại · không cần Internet", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted)
                }
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(VigoColors.Secondary)
                        .bouncyClickable { nav.go(Routes.HISTORY) }
                        .semantics { contentDescription = "Lịch sử" },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.History, null) }
            }
        }
        item(span = { GridItemSpan(2) }) {
            AnimatedVisibility(
                visible = current != null,
                enter = fadeIn() + expandVertically(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Surface(shape = RoundedCornerShape(20.dp), color = VigoColors.Surface, shadowElevation = 1.dp) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(VigoColors.Secondary)) {
                            thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (openedFromShare && current?.bitmap == null) "Ảnh được chia sẻ" else "Ảnh đang làm việc", style = MaterialTheme.typography.titleMedium)
                            Text(current?.origin ?: "", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted)
                        }
                        TextButton(onClick = { vm.workspace.clear() }) { Text("Bỏ") }
                    }
                }
            }
        }
        itemsIndexed(features) { i, f ->
            FeatureCard(f, Modifier.staggeredEntrance(i + 1, entranceStart, skip)) { nav.go(f.route) }
        }
        item(span = { GridItemSpan(2) }) {
            Text(
                "Ảnh gốc không bao giờ bị ghi đè. Mọi kết quả được lưu thành file mới trong Pictures/VIGO Photo Studio.",
                style = MaterialTheme.typography.bodyMedium,
                color = VigoColors.TextMuted,
                modifier = Modifier.padding(top = 8.dp, bottom = 8.dp).staggeredEntrance(features.size + 1, entranceStart, skip),
            )
        }
    }
}

@Composable
private fun FeatureCard(f: Feature, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = VigoColors.Surface,
        shadowElevation = 1.dp,
        modifier = modifier.fillMaxWidth().aspectRatio(0.95f).clip(RoundedCornerShape(22.dp)).bouncyClickable(onClick = onClick),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).background(VigoColors.Secondary, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(f.icon, null, tint = VigoColors.Primary)
                }
                Spacer(Modifier.weight(1f))
                Text(f.no, style = MaterialTheme.typography.labelMedium, color = VigoColors.TextMuted)
            }
            Spacer(Modifier.weight(1f))
            Text(f.title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(f.desc, style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, maxLines = 2)
        }
    }
}
