@file:OptIn(ExperimentalMaterial3Api::class)

package com.vigo.photostudio.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vigo.photostudio.ui.theme.VigoColors
import kotlin.math.roundToInt

@Composable
fun VigoTopBar(
    title: String,
    onBack: (() -> Unit)?,
    actions: @Composable () -> Unit = {},
) {
    CenterAlignedTopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại") }
            }
        },
        actions = { actions() },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = VigoColors.Background),
    )
}

/** Trình chọn một ảnh qua Android Photo Picker (không cần quyền). */
@Composable
fun rememberSinglePhotoPicker(onPicked: (Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(uri)
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

@Composable
fun rememberMultiPhotoPicker(max: Int = 12, onPicked: (List<Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(max)) { uris ->
        if (uris.isNotEmpty()) onPicked(uris)
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

@Composable
fun EmptyPickState(title: String, subtitle: String, onPick: () -> Unit, modifier: Modifier = Modifier) {
    val still = animationsDisabled()
    val (pulse, halo) = breathing(still)
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(132.dp).staggeredEntrance(0, skip = still), contentAlignment = Alignment.Center) {
            // Vòng sóng lan ra
            Box(
                Modifier.size(96.dp).graphicsLayer {
                    val sc = 1f + 0.35f * halo
                    scaleX = sc; scaleY = sc; alpha = (1f - halo) * 0.5f
                }.background(VigoColors.Primary.copy(alpha = 0.25f), CircleShape)
            )
            Box(
                Modifier.size(96.dp).graphicsLayer { scaleX = pulse; scaleY = pulse }.background(VigoColors.Secondary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.AddPhotoAlternate, null, tint = VigoColors.Primary, modifier = Modifier.size(44.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.staggeredEntrance(1, skip = still))
        Spacer(Modifier.height(8.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, textAlign = TextAlign.Center, modifier = Modifier.staggeredEntrance(2, skip = still))
        Spacer(Modifier.height(24.dp))
        VigoButton("Chọn ảnh từ thư viện", onPick, Modifier.staggeredEntrance(3, skip = still))
    }
}

/** Nhịp "thở" lặp vô hạn; khi tắt hiệu ứng thì không tạo animation nào (giữ UI đứng yên cho test). */
@Composable
private fun breathing(still: Boolean): Pair<Float, Float> {
    if (still) return 1f to 0f
    val breath = rememberInfiniteTransition(label = "breath")
    val pulse by breath.animateFloat(
        initialValue = 1f, targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )
    val halo by breath.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "halo",
    )
    return pulse to halo
}

/**
 * Lớp "đang xử lý": chặn mọi thao tác chạm bên dưới (tránh bấm Lưu nhiều lần),
 * hiện dần sau 120 ms để không nháy với tác vụ ngắn.
 */
@Composable
fun BusyLayer(text: String?) {
    var last by remember { mutableStateOf("") }
    if (text != null) last = text
    AnimatedVisibility(
        visible = text != null,
        enter = fadeIn(tween(220, delayMillis = 120)),
        exit = fadeOut(tween(180)),
    ) {
        Box(
            Modifier.fillMaxSize()
                .background(Color(0x66000000))
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
                .testTag("busy"),
            contentAlignment = Alignment.Center,
        ) {
            val pop = remember { Animatable(0.85f) }
            LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.6f)) }
            Surface(
                shape = RoundedCornerShape(20.dp), color = VigoColors.Surface, shadowElevation = 6.dp,
                modifier = Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value },
            ) {
                Row(Modifier.padding(horizontal = 24.dp, vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (animationsDisabled()) CircularProgressIndicator(progress = { 0.75f }, modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                    else CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(last, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
fun BusyOverlay(text: String) = BusyLayer(text)

enum class NoticeKind { INFO, WARNING, ERROR }

@Composable
fun Notice(text: String, kind: NoticeKind = NoticeKind.INFO, modifier: Modifier = Modifier) {
    val (bg, fg, icon) = when (kind) {
        NoticeKind.INFO -> Triple(VigoColors.Secondary, VigoColors.Text, Icons.Filled.Info)
        NoticeKind.WARNING -> Triple(Color(0xFFFFF1D6), Color(0xFF6B4A00), Icons.Filled.Warning)
        NoticeKind.ERROR -> Triple(Color(0xFFFDE2E2), Color(0xFF8A1F1F), Icons.Filled.Warning)
    }
    Row(
        modifier.fillMaxWidth().background(bg, RoundedCornerShape(12.dp)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = fg, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun <T> ChipRow(
    items: List<T>,
    selected: T?,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { item ->
            FilterChip(
                selected = item == selected,
                onClick = { onSelect(item) },
                label = { Text(label(item)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = VigoColors.Primary,
                    selectedLabelColor = Color.White,
                ),
            )
        }
    }
}

/** Thanh trượt có nhãn, giá trị và nút Reset riêng. */
@Composable
fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit = {},
    onReset: (() -> Unit)? = null,
    valueText: (Float) -> String = { it.roundToInt().toString() },
    steps: Int = 0,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(valueText(value), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = VigoColors.PrimaryDark)
            if (onReset != null) {
                TextButton(onClick = onReset) { Text("Reset") }
            }
        }
        Slider(value = value, onValueChange = onChange, valueRange = range, steps = steps, onValueChangeFinished = onFinished)
    }
}

@Composable
fun ToolButton(icon: ImageVector, label: String, onClick: () -> Unit, enabled: Boolean = true, selected: Boolean = false) {
    val bg by animateColorAsState(if (selected) VigoColors.Primary else VigoColors.Secondary, tween(220), label = "toolBg")
    val fg by animateColorAsState(
        if (selected) Color.White else if (enabled) VigoColors.Text else VigoColors.TextMuted.copy(alpha = 0.5f), tween(220), label = "toolFg",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 4.dp)) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(bg).bouncyClickable(enabled, onClick).semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = fg)
        }
        Text(label, style = MaterialTheme.typography.labelMedium, color = if (enabled) VigoColors.Text else VigoColors.TextMuted)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
    )
}
