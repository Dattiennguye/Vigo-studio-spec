package com.vigo.photostudio.feature.freeedit

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vigo.photostudio.domain.models.BackgroundColors
import com.vigo.photostudio.domain.models.NormRect
import com.vigo.photostudio.navigation.Nav
import com.vigo.photostudio.navigation.Routes
import com.vigo.photostudio.ui.components.BusyLayer
import com.vigo.photostudio.ui.components.ChipRow
import com.vigo.photostudio.ui.components.EmptyPickState
import com.vigo.photostudio.ui.components.LabeledSlider
import com.vigo.photostudio.ui.components.ToolButton
import com.vigo.photostudio.ui.components.VigoTopBar
import com.vigo.photostudio.ui.components.VigoButton
import com.vigo.photostudio.ui.components.rememberSinglePhotoPicker
import com.vigo.photostudio.ui.theme.VigoColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun FreeEditScreen(nav: Nav, vm: FreeEditViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val done by vm.done.collectAsStateWithLifecycle()
    val pick = rememberSinglePhotoPicker { vm.pick(it) }
    val pickLayer = rememberSinglePhotoPicker { vm.addLayer(it) }
    LaunchedEffect(done) { if (done) { vm.consumeDone(); nav.go(Routes.EXPORT) } }

    Box(Modifier.fillMaxSize().background(VigoColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            VigoTopBar("Free Edit", onBack = nav.back) {
                IconButton(onClick = vm::undo, enabled = s.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Hoàn tác") }
                IconButton(onClick = vm::redo, enabled = s.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "Làm lại") }
                if (s.source != null) IconButton(onClick = pick) { Icon(Icons.Filled.PhotoLibrary, "Đổi ảnh") }
            }
            if (s.source == null) {
                EmptyPickState("Chỉnh sửa tự do", "Cắt, xoay góc, lật, đổi kích thước, chèn ảnh phụ. Không giới hạn bởi preset ảnh thẻ.", pick)
                return@Column
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(16.dp)).background(VigoColors.Canvas)) {
                if (s.tab == FreeTab.CROP) {
                    s.canvasPreview?.let { CropView(it, s.params.crop, s.ratio.ratio, onChange = { r -> vm.preview(s.params.copy(crop = r)) }, onEnd = vm::commitCurrent) }
                } else {
                    s.rendered?.let { r ->
                        LayerView(r, s, onMove = { id, cx, cy -> vm.updateLayer(id, false) { it.copy(centerX = cx, centerY = cy) } }, onEnd = vm::commitCurrent)
                    }
                }
            }
            val out = s.outputSize
            Text(
                "Đầu ra: ${out.width} × ${out.height} px",
                style = MaterialTheme.typography.labelLarge, color = VigoColors.TextMuted,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            ChipRow(FreeTab.values().toList(), s.tab, { it.label }, vm::setTab, Modifier.padding(vertical = 6.dp))
            Column(Modifier.padding(bottom = 4.dp)) {
                when (s.tab) {
                    FreeTab.CROP -> ChipRow(CropRatio.values().toList(), s.ratio, { it.label }, vm::setRatio)
                    FreeTab.ROTATE -> {
                        val base = (s.params.rotation / 90f).roundToInt() * 90f
                        val fine = s.params.rotation - base
                        LabeledSlider("Góc tinh chỉnh", fine, -45f..45f, { vm.setFineRotation(base, it) }, vm::commitCurrent,
                            onReset = { vm.setFineRotation(base, 0f); vm.commitCurrent() }, valueText = { "%.1f°".format(it) })
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            ToolButton(Icons.Filled.RotateLeft, "-90°", { vm.rotateBy(-90f) })
                            ToolButton(Icons.Filled.RotateRight, "+90°", { vm.rotateBy(90f) })
                            ToolButton(Icons.Filled.Flip, "Lật ngang", vm::flipH, selected = s.params.flipHorizontal)
                            ToolButton(Icons.Filled.Flip, "Lật dọc", vm::flipV, selected = s.params.flipVertical)
                        }
                    }
                    FreeTab.RESIZE -> ResizePanel(s, vm)
                    FreeTab.LAYERS -> LayersPanel(s, vm, pickLayer)
                    FreeTab.BACKGROUND -> {
                        ChipRow(
                            BackgroundColors.presets.map { it.first } + "Trong suốt",
                            if (s.params.transparentBackground) "Trong suốt" else BackgroundColors.presets.firstOrNull { it.second == s.params.backgroundColor }?.first,
                            { it },
                            { name ->
                                val c = BackgroundColors.presets.firstOrNull { it.first == name }?.second
                                if (c == null) vm.setTransparent() else vm.setBackgroundColor(c)
                            },
                        )
                        Text(
                            "Màu nền lấp vùng trống khi xoay góc, và nằm dưới ảnh phụ có vùng trong suốt.",
                            style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, modifier = Modifier.padding(16.dp, 8.dp),
                        )
                    }
                }
            }
            VigoButton("Lưu thành bản chỉnh sửa mới", vm::finish, Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 8.dp))
        }
        s.error?.let {
            AlertDialog(onDismissRequest = vm::dismissError, confirmButton = { TextButton(onClick = vm::dismissError) { Text("OK") } }, text = { Text(it) })
        }
        BusyLayer(s.busy)
    }
}

/** Vùng cắt: kéo góc để đổi kích thước, kéo bên trong để di chuyển. */
@Composable
private fun CropView(bmp: Bitmap, crop: NormRect, ratio: Float?, onChange: (NormRect) -> Unit, onEnd: () -> Unit) {
    val latestCrop by androidx.compose.runtime.rememberUpdatedState(crop)
    Canvas(
        Modifier.fillMaxSize().pointerInput(bmp.width, bmp.height, ratio) {
            val iw = bmp.width.toFloat(); val ih = bmp.height.toFloat()
            var handle = -1 // 0..3 góc, 4 = di chuyển
            detectDragGestures(
                onDragStart = { pos ->
                    val sc = min(size.width / iw, size.height / ih)
                    val ox = (size.width - iw * sc) / 2f; val oy = (size.height - ih * sc) / 2f
                    val c = latestCrop
                    val corners = listOf(
                        Offset(ox + c.left * iw * sc, oy + c.top * ih * sc),
                        Offset(ox + c.right * iw * sc, oy + c.top * ih * sc),
                        Offset(ox + c.left * iw * sc, oy + c.bottom * ih * sc),
                        Offset(ox + c.right * iw * sc, oy + c.bottom * ih * sc),
                    )
                    val near = corners.indexOfFirst { (it - pos).getDistance() < 48f }
                    handle = if (near >= 0) near else 4
                },
                onDrag = { change, drag ->
                    change.consume()
                    val sc = min(size.width / iw, size.height / ih)
                    val dx = drag.x / (iw * sc); val dy = drag.y / (ih * sc)
                    onChange(adjustCrop(latestCrop, handle, dx, dy, ratio, iw / ih))
                },
                onDragEnd = onEnd,
            )
        }
    ) {
        val iw = bmp.width.toFloat(); val ih = bmp.height.toFloat()
        val sc = min(size.width / iw, size.height / ih)
        val dw = iw * sc; val dh = ih * sc
        val ox = (size.width - dw) / 2f; val oy = (size.height - dh) / 2f
        drawImage(bmp.asImageBitmap(), dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()), dstSize = IntSize(dw.roundToInt(), dh.roundToInt()))
        val l = ox + crop.left * dw; val t = oy + crop.top * dh
        val r = ox + crop.right * dw; val b = oy + crop.bottom * dh
        val shade = Color(0x99000000)
        drawRect(shade, Offset(ox, oy), Size(dw, t - oy))
        drawRect(shade, Offset(ox, b), Size(dw, oy + dh - b))
        drawRect(shade, Offset(ox, t), Size(l - ox, b - t))
        drawRect(shade, Offset(r, t), Size(ox + dw - r, b - t))
        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(2.5f))
        for (k in 1..2) {
            drawLine(Color(0x88FFFFFF), Offset(l + (r - l) * k / 3f, t), Offset(l + (r - l) * k / 3f, b), 1f)
            drawLine(Color(0x88FFFFFF), Offset(l, t + (b - t) * k / 3f), Offset(r, t + (b - t) * k / 3f), 1f)
        }
        listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b)).forEach { drawCircle(Color(0xFFE8834F), 12f, it) }
    }
}

/** Điều chỉnh vùng cắt; [imgAspect] = rộng/cao của khung ảnh để giữ tỷ lệ theo pixel thật. */
internal fun adjustCrop(c: NormRect, handle: Int, dx: Float, dy: Float, ratio: Float?, imgAspect: Float): NormRect {
    val minSize = 0.05f
    if (handle == 4) {
        val w = c.width; val h = c.height
        val nl = (c.left + dx).coerceIn(0f, 1f - w)
        val nt = (c.top + dy).coerceIn(0f, 1f - h)
        return NormRect(nl, nt, nl + w, nt + h)
    }
    var l = c.left; var t = c.top; var r = c.right; var b = c.bottom
    when (handle) {
        0 -> { l += dx; t += dy }
        1 -> { r += dx; t += dy }
        2 -> { l += dx; b += dy }
        3 -> { r += dx; b += dy }
    }
    l = l.coerceIn(0f, r - minSize); r = r.coerceIn(l + minSize, 1f)
    t = t.coerceIn(0f, b - minSize); b = b.coerceIn(t + minSize, 1f)
    if (ratio != null) {
        // Chiều cao chuẩn hóa tương ứng với bề rộng: (w·imgAspect)/h_norm = ratio
        var w = r - l
        var h = w * imgAspect / ratio
        val maxH = if (handle <= 1) b else 1f - t
        if (h > maxH) { h = maxH; w = h * ratio / imgAspect }
        if (handle == 0 || handle == 2) l = r - w else r = l + w
        if (handle <= 1) t = b - h else b = t + h
    }
    return NormRect(max(0f, l), max(0f, t), min(1f, r), min(1f, b))
}

/** Xem kết quả; kéo để di chuyển lớp ảnh phụ đang chọn. */
@Composable
private fun LayerView(bmp: Bitmap, s: FreeEditUiState, onMove: (Long, Float, Float) -> Unit, onEnd: () -> Unit) {
    val sel = s.selectedLayer
    val latest by androidx.compose.runtime.rememberUpdatedState(s.params.layers)
    val ready = s.renderedFor == s.params
    Canvas(
        Modifier.fillMaxSize()
            .testTag("freePreview")
            .semantics { stateDescription = if (ready) "ready" else "rendering" }
            .pointerInput(sel, s.tab, bmp.width, bmp.height) {
            if (sel == null || s.tab != FreeTab.LAYERS) return@pointerInput
            val iw = bmp.width.toFloat(); val ih = bmp.height.toFloat()
            detectDragGestures(onDragEnd = onEnd) { change, drag ->
                change.consume()
                val sc = min(size.width / iw, size.height / ih)
                val layer = latest.firstOrNull { it.id == sel } ?: return@detectDragGestures
                onMove(sel, (layer.centerX + drag.x / (iw * sc)).coerceIn(0f, 1f), (layer.centerY + drag.y / (ih * sc)).coerceIn(0f, 1f))
            }
        }
    ) {
        val iw = bmp.width.toFloat(); val ih = bmp.height.toFloat()
        val sc = min(size.width / iw, size.height / ih)
        val dw = iw * sc; val dh = ih * sc
        val ox = (size.width - dw) / 2f; val oy = (size.height - dh) / 2f
        if (s.params.transparentBackground) drawRect(Color(0xFFDDDDDD), Offset(ox, oy), Size(dw, dh))
        drawImage(bmp.asImageBitmap(), dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()), dstSize = IntSize(dw.roundToInt(), dh.roundToInt()))
        val layer = s.params.layers.firstOrNull { it.id == sel }
        val lb = layer?.let { s.layerPreviews[it.id] }
        if (layer != null && lb != null && s.tab == FreeTab.LAYERS) {
            val w = layer.widthFraction * dw
            val h = w * lb.height / lb.width
            val cx = ox + layer.centerX * dw; val cy = oy + layer.centerY * dh
            drawRect(Color(0xFFE8834F), Offset(cx - w / 2, cy - h / 2), Size(w, h), style = Stroke(3f))
        }
    }
}

@Composable
private fun ResizePanel(s: FreeEditUiState, vm: FreeEditViewModel) {
    val cur = s.outputSize
    var w by remember(cur) { mutableStateOf(cur.width.toString()) }
    var h by remember(cur) { mutableStateOf(cur.height.toString()) }
    var lock by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    val ratio = cur.width.toFloat() / cur.height
    val kb = KeyboardOptions(keyboardType = KeyboardType.Number)
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(w, { v ->
                w = v.filter(Char::isDigit)
                if (lock) w.toIntOrNull()?.let { h = max(1, (it / ratio).roundToInt()).toString() }
            }, label = { Text("Rộng (px)") }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
            OutlinedTextField(h, { v ->
                h = v.filter(Char::isDigit)
                if (lock) h.toIntOrNull()?.let { w = max(1, (it * ratio).roundToInt()).toString() }
            }, label = { Text("Cao (px)") }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(lock, { lock = it }); Text("Khóa tỷ lệ")
            Spacer(Modifier.weight(1f))
            if (s.params.outputSize != null) TextButton(onClick = vm::clearResize) { Text("Bỏ resize") }
            OutlinedButton(onClick = { err = vm.applyResize(w.toIntOrNull(), h.toIntOrNull()) }) { Text("Áp dụng") }
        }
        val native = com.vigo.photostudio.core.image.Renderers.freeEditCropSize(max(1, s.fullWidth), max(1, s.fullHeight), s.params)
        val up = (w.toIntOrNull() ?: 0) > native.first * 1.01 || (h.toIntOrNull() ?: 0) > native.second * 1.01
        if (up) Text("Lớn hơn vùng ảnh gốc (${native.first}×${native.second}) — phóng to không tạo thêm chi tiết thật.", color = VigoColors.Warning, style = MaterialTheme.typography.bodyMedium)
        if (!lock && abs(((w.toIntOrNull() ?: 1).toFloat() / (h.toIntOrNull() ?: 1)) - ratio) > 0.01f) {
            Text("Tỷ lệ đã mở khóa: ảnh sẽ bị kéo giãn.", color = VigoColors.Warning, style = MaterialTheme.typography.bodyMedium)
        }
        err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun LayersPanel(s: FreeEditUiState, vm: FreeEditViewModel, pickLayer: () -> Unit) {
    val layer = s.params.layers.firstOrNull { it.id == s.selectedLayer }
    Column {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = pickLayer) { Icon(Icons.Filled.AddPhotoAlternate, null); Spacer(Modifier.width(6.dp)); Text("Chèn ảnh") }
            Spacer(Modifier.width(8.dp))
            if (layer != null) IconButton(onClick = { vm.deleteLayer(layer.id) }) { Icon(Icons.Filled.Delete, "Xóa lớp") }
        }
        if (s.params.layers.isNotEmpty()) {
            ChipRow(s.params.layers.map { it.id }, s.selectedLayer, { id -> "Ảnh ${s.params.layers.indexOfFirst { it.id == id } + 1}" }, { vm.selectLayer(it) }, Modifier.padding(top = 6.dp))
        }
        if (layer != null) {
            LabeledSlider("Kích thước", layer.widthFraction * 100, 5f..100f, { v -> vm.updateLayer(layer.id, false) { it.copy(widthFraction = v / 100f) } }, vm::commitCurrent, valueText = { "${it.roundToInt()}%" })
            LabeledSlider("Độ trong suốt", layer.opacity * 100, 0f..100f, { v -> vm.updateLayer(layer.id, false) { it.copy(opacity = v / 100f) } }, vm::commitCurrent, valueText = { "${it.roundToInt()}%" })
            LabeledSlider("Xoay", layer.rotation, -180f..180f, { v -> vm.updateLayer(layer.id, false) { it.copy(rotation = v) } }, vm::commitCurrent, valueText = { "${it.roundToInt()}°" })
            Text("Kéo trên ảnh để di chuyển ảnh phụ.", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, modifier = Modifier.padding(horizontal = 16.dp))
        } else {
            Text("Chèn logo, chữ ký, ảnh nhỏ… lên ảnh chính.", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, modifier = Modifier.padding(16.dp, 8.dp))
        }
    }
}
