package com.vigo.photostudio.feature.background

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixOff
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vigo.photostudio.domain.models.BackgroundChoice
import com.vigo.photostudio.domain.models.BackgroundColors
import com.vigo.photostudio.navigation.Nav
import com.vigo.photostudio.navigation.Routes
import com.vigo.photostudio.ui.components.BusyLayer
import com.vigo.photostudio.ui.components.EmptyPickState
import com.vigo.photostudio.ui.components.LabeledSlider
import com.vigo.photostudio.ui.components.Notice
import com.vigo.photostudio.ui.components.NoticeKind
import com.vigo.photostudio.ui.components.SectionTitle
import com.vigo.photostudio.ui.components.ToolButton
import com.vigo.photostudio.ui.components.VigoTopBar
import com.vigo.photostudio.ui.components.animationsDisabled
import com.vigo.photostudio.ui.components.VigoButton
import com.vigo.photostudio.ui.components.rememberSinglePhotoPicker
import com.vigo.photostudio.ui.theme.VigoColors
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun BackgroundScreen(nav: Nav, vm: BackgroundViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val done by vm.done.collectAsStateWithLifecycle()
    val pick = rememberSinglePhotoPicker { vm.pick(it) }
    val pickBg = rememberSinglePhotoPicker { vm.setBackground(BackgroundChoice.Image(it)) }
    var customColor by remember { mutableStateOf<Int?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    LaunchedEffect(done) { if (done) { vm.consumeDone(); nav.go(Routes.EXPORT) } }

    Box(Modifier.fillMaxSize().background(VigoColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            VigoTopBar("Background Studio", onBack = nav.back) {
                IconButton(onClick = vm::undo, enabled = s.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Hoàn tác") }
                IconButton(onClick = vm::redo, enabled = s.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "Làm lại") }
                if (s.source != null) IconButton(onClick = pick) { Icon(Icons.Filled.PhotoLibrary, "Đổi ảnh") }
            }
            val src = s.source
            if (src == null) {
                EmptyPickState("Tách & thay nền", "Tách người khỏi nền ngay trên máy, không tải ảnh lên Internet.", pick)
                return@Column
            }
            if (s.modelFailed) {
                Notice("Mô hình tách nền không chạy được trên thiết bị này nên không có kết quả tách nền. Ứng dụng không tạo kết quả giả.", NoticeKind.ERROR, Modifier.padding(16.dp))
            }
            val shown = s.composite ?: src
            // Kết quả tách nền hiện dần lên trên ảnh gốc
            val revealAnim by animateFloatAsState(if (s.composite != null) 1f else 0f, tween(650), label = "reveal")
            val reveal = if (animationsDisabled()) (if (s.composite != null) 1f else 0f) else revealAnim
            val transparent = s.edit.background is BackgroundChoice.Transparent
            val currentStroke = remember { mutableStateListOf<Offset>() }

            // Vùng hiển thị ảnh (Fit) + vẽ cọ
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(16.dp)).background(VigoColors.Canvas)
            ) {
                val imgW = shown.width.toFloat()
                val imgH = shown.height.toFloat()
                val ready = s.composite != null && s.compositeFor == s.edit
                Canvas(
                    Modifier.fillMaxSize()
                        .testTag("bgPreview")
                        .semantics { stateDescription = if (ready) "ready" else "rendering" }
                        .pointerInput(s.brush, s.brushSize, shown.width, shown.height) {
                        if (s.brush == BrushTool.NONE) return@pointerInput
                        val scale = min(size.width / imgW, size.height / imgH)
                        val ox = (size.width - imgW * scale) / 2f
                        val oy = (size.height - imgH * scale) / 2f
                        fun toNorm(o: Offset) = ((o.x - ox) / (imgW * scale)) to ((o.y - oy) / (imgH * scale))
                        detectDragGestures(
                            onDragStart = { currentStroke.clear(); currentStroke.add(it) },
                            onDrag = { change, _ -> currentStroke.add(change.position) },
                            onDragEnd = {
                                vm.addStroke(currentStroke.map(::toNorm))
                                currentStroke.clear()
                            },
                            onDragCancel = { currentStroke.clear() },
                        )
                    }
                ) {
                    val scale = min(size.width / imgW, size.height / imgH)
                    val dw = imgW * scale
                    val dh = imgH * scale
                    val ox = (size.width - dw) / 2f
                    val oy = (size.height - dh) / 2f
                    val dOff = IntOffset(ox.roundToInt(), oy.roundToInt())
                    val dSize = IntSize(dw.roundToInt(), dh.roundToInt())
                    val comp = s.composite
                    if (comp == null || reveal < 1f) {
                        drawImage(src.asImageBitmap(), dstOffset = dOff, dstSize = dSize)
                    }
                    if (comp != null) {
                        if (transparent) drawChecker(Offset(ox, oy), Size(dw, dh), alpha = reveal)
                        drawImage(comp.asImageBitmap(), dstOffset = dOff, dstSize = dSize, alpha = reveal)
                    }
                    val r = s.brushSize * min(dw, dh)
                    val col = if (s.brush == BrushTool.ERASE) Color(0xAAFF5A5A) else Color(0xAA5AC8FF)
                    currentStroke.forEach { drawCircle(col, r, it) }
                }
            }

            // Cọ
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                ToolButton(Icons.Filled.PanTool, "Xem", { vm.setBrush(BrushTool.NONE) }, selected = s.brush == BrushTool.NONE)
                ToolButton(Icons.Filled.AutoFixOff, "Xóa", { vm.setBrush(BrushTool.ERASE) }, enabled = s.rawMask != null, selected = s.brush == BrushTool.ERASE)
                ToolButton(Icons.Filled.Brush, "Khôi phục", { vm.setBrush(BrushTool.RESTORE) }, enabled = s.rawMask != null, selected = s.brush == BrushTool.RESTORE)
                Spacer(Modifier.weight(1f))
                if (s.edit.strokes.isNotEmpty()) TextButton(onClick = vm::clearStrokes) { Text("Bỏ nét cọ") }
            }
            Column(Modifier.weight(0.9f, fill = false).padding(bottom = 4.dp)) {
                if (s.brush != BrushTool.NONE) {
                    LabeledSlider("Cỡ cọ", s.brushSize * 100, 1f..15f, { vm.setBrushSize(it / 100f) })
                } else {
                    LabeledSlider("Làm mềm biên (Feather)", s.edit.refine.feather, 0f..100f,
                        { vm.previewRefine(s.edit.refine.copy(feather = it)) }, vm::commitRefine)
                    LabeledSlider("Co / giãn biên", s.edit.refine.edgeShift, -100f..100f,
                        { vm.previewRefine(s.edit.refine.copy(edgeShift = it)) }, vm::commitRefine)
                }
                SectionTitle("Nền")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BackgroundColors.presets.forEach { (name, c) ->
                        Swatch(Color(c), name, s.edit.background == BackgroundChoice.Solid(c)) { vm.setBackground(BackgroundChoice.Solid(c)) }
                    }
                    Swatch(null, "Trong suốt", transparent) { vm.setBackground(BackgroundChoice.Transparent) }
                    customColor?.let { c ->
                        Swatch(Color(c), "Tùy chọn", s.edit.background == BackgroundChoice.Solid(c)) { vm.setBackground(BackgroundChoice.Solid(c)) }
                    }
                    Swatch(VigoColors.Secondary, "Màu…", false, icon = true) { showPicker = true }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { pickBg() }) {
                        Box(Modifier.size(40.dp).background(VigoColors.Secondary, CircleShape)
                            .border(if (s.edit.background is BackgroundChoice.Image) 3.dp else 0.dp, VigoColors.Primary, CircleShape),
                            contentAlignment = Alignment.Center) { Icon(Icons.Filled.Image, null) }
                        Text("Ảnh nền", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            VigoButton(
                "Xong · Xuất ảnh", vm::finish,
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 8.dp),
                enabled = s.rawMask != null,
            )
        }
        if (showPicker) {
            ColorPickerDialog(onDismiss = { showPicker = false }, onPick = { c ->
                customColor = c
                showPicker = false
                vm.setBackground(BackgroundChoice.Solid(c))
            })
        }
        s.error?.let {
            AlertDialog(onDismissRequest = vm::dismissError, confirmButton = { TextButton(onClick = vm::dismissError) { Text("OK") } }, title = { Text("Thông báo") }, text = { Text(it) })
        }
        BusyLayer(s.busy)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChecker(origin: Offset, sz: Size, alpha: Float = 1f) {
    val cell = 16f
    val cols = (sz.width / cell).toInt() + 1
    val rows = (sz.height / cell).toInt() + 1
    drawRect(Color.White, origin, sz, alpha = alpha)
    for (r in 0 until rows) for (c in 0 until cols) {
        if ((r + c) % 2 == 0) continue
        val x = origin.x + c * cell
        val y = origin.y + r * cell
        val w = min(cell, origin.x + sz.width - x)
        val h = min(cell, origin.y + sz.height - y)
        if (w > 0 && h > 0) drawRect(Color(0xFFDDDDDD), Offset(x, y), Size(w, h), alpha = alpha)
    }
}

@Composable
private fun Swatch(color: Color?, label: String, selected: Boolean, icon: Boolean = false, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Canvas(Modifier.size(40.dp)) {
            if (color == null) {
                drawChecker(Offset.Zero, size)
            } else {
                drawCircle(color)
            }
            if (icon) drawCircle(Color(0xFFE8834F), radius = size.minDimension / 6)
            drawCircle(if (selected) Color(0xFFE8834F) else Color(0x22000000), style = Stroke(if (selected) 6f else 2f))
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

/** Chọn màu tùy chỉnh bằng 3 thanh trượt RGB. */
@Composable
fun ColorPickerDialog(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var r by remember { mutableStateOf(232f) }
    var g by remember { mutableStateOf(131f) }
    var b by remember { mutableStateOf(79f) }
    val argb = (0xFF shl 24) or (r.toInt() shl 16) or (g.toInt() shl 8) or b.toInt()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Màu nền tùy chọn") },
        confirmButton = { TextButton(onClick = { onPick(argb) }) { Text("Dùng màu này") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
        text = {
            Column {
                Box(Modifier.fillMaxWidth().padding(bottom = 8.dp).size(48.dp).background(Color(argb), RoundedCornerShape(12.dp)))
                Text("#%06X".format(argb and 0xFFFFFF), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(4.dp))
                LabeledSlider("Đỏ", r, 0f..255f, { r = it })
                LabeledSlider("Xanh lá", g, 0f..255f, { g = it })
                LabeledSlider("Xanh dương", b, 0f..255f, { b = it })
            }
        },
    )
}
