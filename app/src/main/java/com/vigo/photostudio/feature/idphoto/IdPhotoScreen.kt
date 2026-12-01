package com.vigo.photostudio.feature.idphoto

import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vigo.photostudio.core.image.FrameGeometry
import com.vigo.photostudio.domain.models.BackgroundColors
import com.vigo.photostudio.domain.models.FitMode
import com.vigo.photostudio.domain.models.LengthUnit
import com.vigo.photostudio.domain.models.SizeCatalog
import com.vigo.photostudio.navigation.Nav
import com.vigo.photostudio.navigation.Routes
import com.vigo.photostudio.ui.components.BusyLayer
import com.vigo.photostudio.ui.components.ChipRow
import com.vigo.photostudio.ui.components.EmptyPickState
import com.vigo.photostudio.ui.components.Notice
import com.vigo.photostudio.ui.components.NoticeKind
import com.vigo.photostudio.ui.components.SectionTitle
import com.vigo.photostudio.ui.components.VigoTopBar
import com.vigo.photostudio.ui.components.VigoButton
import com.vigo.photostudio.ui.components.rememberSinglePhotoPicker
import com.vigo.photostudio.ui.theme.VigoColors

@Composable
fun IdPhotoScreen(nav: Nav, vm: IdPhotoViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val event by vm.events.collectAsStateWithLifecycle()
    val pick = rememberSinglePhotoPicker { vm.pick(it) }
    var showCustom by remember { mutableStateOf(false) }

    LaunchedEffect(event) {
        when (event) {
            IdPhotoEvent.GoExport -> { vm.consumeEvent(); nav.go(Routes.EXPORT) }
            IdPhotoEvent.GoPrint -> { vm.consumeEvent(); nav.go(Routes.PRINT) }
            null -> Unit
        }
    }

    Box(Modifier.fillMaxSize().background(VigoColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            VigoTopBar("Photo ID", onBack = nav.back) {
                if (s.preview != null) IconButton(onClick = pick) { Icon(Icons.Filled.PhotoLibrary, "Đổi ảnh") }
            }
            val preview = s.preview
            if (preview == null) {
                EmptyPickState("Làm ảnh thẻ", "Chọn ảnh chân dung rõ mặt, đủ sáng. Ảnh gốc sẽ không bị thay đổi.", pick)
                return@Column
            }
            // Khung co giãn mượt khi đổi kích thước; màu nền chuyển dần
            val aspect by animateFloatAsState(s.aspect, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow), label = "aspect")
            val frameBg by animateColorAsState(Color(s.backgroundColor ?: 0xFFE9E1DC.toInt()), tween(350), label = "frameBg")
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("scroll")) {
                // Khung ảnh theo đúng tỷ lệ preset
                BoxWithConstraints(
                    Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val frameWidth = minOf(maxWidth, 320.dp)
                    Box(
                        Modifier
                            .width(frameWidth)
                            .aspectRatio(aspect)
                            .border(2.dp, VigoColors.Primary, RoundedCornerShape(4.dp))
                            .background(frameBg)
                            .testTag("idFrame")
                    ) {
                        val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
                        Canvas(
                            Modifier.fillMaxSize().pointerInput(s.aspect, s.fitMode) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()
                                    // Đổi sang đơn vị khung (bề rộng khung = 1, gốc ở tâm)
                                    vm.gesture(pan.x / w, pan.y / w, zoom, (centroid.x - w / 2f) / w, (centroid.y - h / 2f) / w)
                                }
                            }
                        ) {
                            val img = if (s.backgroundColor != null && s.cutout != null) s.cutout!! else preview
                            val pl = FrameGeometry.placement(s.transform, img.width, img.height, aspect, size.width)
                            val m = Matrix().apply { setScale(pl.scale, pl.scale); postTranslate(pl.tx, pl.ty) }
                            drawIntoCanvas { it.nativeCanvas.drawBitmap(img, m, paint) }
                            drawGuides(s.guide.headTop, s.guide.chin, s.guide.shoulder, s.guide.safeMargin)
                        }
                    }
                }
                Text(
                    "Kéo để di chuyển · chụm 2 ngón để phóng to/thu nhỏ",
                    style = MaterialTheme.typography.labelMedium, color = VigoColors.TextMuted,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center) {
                    TextButton(onClick = vm::autoCenter) { Icon(Icons.Filled.CenterFocusStrong, null); Spacer(Modifier.width(4.dp)); Text("Căn giữa tự động") }
                    TextButton(onClick = vm::resetPosition) { Icon(Icons.Filled.RestartAlt, null); Spacer(Modifier.width(4.dp)); Text("Đặt lại") }
                }

                val dpi = s.effectiveDpi
                val (kind, text) = when {
                    dpi >= 300 -> NoticeKind.INFO to "Độ phân giải thực ≈ ${dpi.toInt()} DPI ở ${s.selected.name} — đủ để in sắc nét."
                    dpi >= 200 -> NoticeKind.WARNING to "Độ phân giải thực ≈ ${dpi.toInt()} DPI — in được nhưng chưa đạt 300 DPI. Hãy thu nhỏ ảnh trong khung hoặc dùng ảnh gốc lớn hơn."
                    else -> NoticeKind.ERROR to "Độ phân giải thực chỉ ≈ ${dpi.toInt()} DPI — ảnh gốc không đủ chi tiết cho kích thước in này. Xuất ở DPI cao hơn sẽ không tạo thêm chi tiết thật."
                }
                Notice(text, kind, Modifier.padding(horizontal = 16.dp))

                SectionTitle("Kích thước")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChipRow(s.sizes, s.selected, { "${it.name} · ${it.ratioLabel}" }, vm::selectSize, Modifier.weight(1f))
                    IconButton(onClick = { showCustom = true }) { Icon(Icons.Filled.Add, "Kích thước tùy chỉnh") }
                }
                if (s.selected.isCustom) {
                    TextButton(onClick = { vm.deleteCustom(s.selected) }, modifier = Modifier.padding(start = 8.dp)) { Text("Xóa kích thước tùy chỉnh này") }
                }

                SectionTitle("Chế độ khung")
                ChipRow(FitMode.values().toList(), s.fitMode, { if (it == FitMode.FILL) "Fill · phủ kín khung" else "Fit · hiện toàn bộ ảnh" }, vm::setFitMode)

                SectionTitle("Nền")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ColorDot(null, "Giữ nền", s.backgroundColor == null) { vm.setBackground(null) }
                    BackgroundColors.presets.forEach { (name, c) ->
                        ColorDot(c, name, s.backgroundColor == c) { vm.setBackground(c) }
                    }
                }

                SectionTitle("Đường hướng dẫn")
                ChipRow(SizeCatalog.guideProfiles, s.guide, { it.name }, vm::setGuide)
                if (s.guide.note.isNotEmpty()) {
                    Text(s.guide.note, style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, modifier = Modifier.padding(16.dp, 8.dp))
                }
                Spacer(Modifier.height(16.dp))
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VigoButton("Xem", vm::showFinalPreview, Modifier.weight(1f), icon = Icons.Filled.Visibility, outlined = true)
                VigoButton("Ghép in", { vm.finish(toPrint = true) }, Modifier.weight(1f), outlined = true)
                VigoButton("Lưu", { vm.finish(toPrint = false) }, Modifier.weight(1f))
            }
        }

        s.finalPreview?.let { fp ->
            AlertDialog(
                onDismissRequest = vm::closeFinalPreview,
                confirmButton = { TextButton(onClick = { vm.finish(false) }) { Text("Lưu ảnh") } },
                dismissButton = { TextButton(onClick = vm::closeFinalPreview) { Text("Đóng") } },
                title = { Text("Ảnh thẻ ${s.selected.name}") },
                text = {
                    Image(fp.asImageBitmap(), null, Modifier.fillMaxWidth().aspectRatio(fp.width / fp.height.toFloat()).border(1.dp, VigoColors.Secondary))
                },
            )
        }
        if (showCustom) CustomSizeDialog(onDismiss = { showCustom = false }, onSave = { n, w, h, u, d ->
            val err = vm.saveCustomSize(n, w, h, u, d)
            if (err == null) showCustom = false
            err
        })
        s.error?.let { AlertDialog(onDismissRequest = vm::dismissMessage, confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK") } }, title = { Text("Không thực hiện được") }, text = { Text(it) }) }
        s.message?.let { AlertDialog(onDismissRequest = vm::dismissMessage, confirmButton = { TextButton(onClick = vm::dismissMessage) { Text("OK") } }, text = { Text(it) }) }
        BusyLayer(s.busy)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGuides(headTop: Float, chin: Float, shoulder: Float, safe: Float) {
    if (headTop < 0) return
    val w = size.width
    val h = size.height
    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
    val guide = Color(0xCCFFFFFF)
    val accent = Color(0xFFE8834F)
    drawLine(guide, Offset(w / 2, 0f), Offset(w / 2, h), strokeWidth = 1.5f, pathEffect = dash)
    drawLine(accent, Offset(0f, headTop * h), Offset(w, headTop * h), strokeWidth = 2f, pathEffect = dash)
    drawLine(accent, Offset(0f, chin * h), Offset(w, chin * h), strokeWidth = 2f, pathEffect = dash)
    drawLine(guide, Offset(0f, shoulder * h), Offset(w, shoulder * h), strokeWidth = 1.5f, pathEffect = dash)
    // Vùng mặt dạng oval giữa đỉnh đầu và cằm
    val ovalH = (chin - headTop) * h
    val ovalW = ovalH * 0.72f
    drawOval(guide, Offset(w / 2 - ovalW / 2, headTop * h), Size(ovalW, ovalH), style = Stroke(1.5f, pathEffect = dash))
    val m = safe * w
    drawRect(Color(0x88FFFFFF), Offset(m, m), Size(w - 2 * m, h - 2 * m), style = Stroke(1f))
}

@Composable
private fun ColorDot(color: Int?, label: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.selectable(selected = selected, onClick = onClick),
    ) {
        Box(
            Modifier.size(42.dp)
                .border(if (selected) 3.dp else 1.dp, if (selected) VigoColors.Primary else VigoColors.Secondary, CircleShape)
                .padding(4.dp)
                .background(if (color != null) Color(color) else VigoColors.Secondary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (color == null) Text("—", color = VigoColors.TextMuted)
        }
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
fun CustomSizeDialog(
    onDismiss: () -> Unit,
    onSave: (String, Double?, Double?, LengthUnit, Int?) -> String?,
) {
    var name by remember { mutableStateOf("") }
    var w by remember { mutableStateOf("3.5") }
    var h by remember { mutableStateOf("4.5") }
    var dpi by remember { mutableStateOf("300") }
    var unit by remember { mutableStateOf(LengthUnit.CM) }
    var lock by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val ratio = remember(w, h) { (w.toDoubleOrNull() ?: 0.0) / (h.toDoubleOrNull() ?: 1.0) }
    val num = KeyboardOptions(keyboardType = KeyboardType.Decimal)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Kích thước tùy chỉnh") },
        confirmButton = {
            TextButton(onClick = {
                error = onSave(name, w.replace(',', '.').toDoubleOrNull(), h.replace(',', '.').toDoubleOrNull(), unit, dpi.toIntOrNull())
            }) { Text("Lưu") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Tên (tùy chọn)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(w, { v ->
                        w = v
                        if (lock) v.replace(',', '.').toDoubleOrNull()?.let { nw -> if (ratio > 0) h = "%.2f".format(nw / ratio).replace(',', '.') }
                    }, label = { Text("Rộng") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                    OutlinedTextField(h, { v ->
                        h = v
                        if (lock) v.replace(',', '.').toDoubleOrNull()?.let { nh -> w = "%.2f".format(nh * ratio).replace(',', '.') }
                    }, label = { Text("Cao") }, singleLine = true, keyboardOptions = num, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LengthUnit.values().forEach { u ->
                        val sel = u == unit
                        Text(
                            u.label,
                            color = if (sel) Color.White else VigoColors.Text,
                            modifier = Modifier
                                .background(if (sel) VigoColors.Primary else VigoColors.Secondary, RoundedCornerShape(8.dp))
                                .clickable { unit = u }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                OutlinedTextField(dpi, { dpi = it.filter(Char::isDigit) }, label = { Text("DPI") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { lock = !lock }) {
                    androidx.compose.material3.Checkbox(checked = lock, onCheckedChange = { lock = it })
                    Text("Khóa tỷ lệ")
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
    )
}
