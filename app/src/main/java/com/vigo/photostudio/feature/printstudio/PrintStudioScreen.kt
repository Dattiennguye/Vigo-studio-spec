package com.vigo.photostudio.feature.printstudio

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.drawscope.withTransform
import com.vigo.photostudio.ui.components.animationsDisabled
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.vigo.photostudio.ui.components.bouncyClickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vigo.photostudio.core.common.SizeMath
import com.vigo.photostudio.domain.models.SizeCatalog
import com.vigo.photostudio.navigation.Nav
import com.vigo.photostudio.navigation.Routes
import com.vigo.photostudio.ui.components.BusyLayer
import com.vigo.photostudio.ui.components.ChipRow
import com.vigo.photostudio.ui.components.LabeledSlider
import com.vigo.photostudio.ui.components.Notice
import com.vigo.photostudio.ui.components.NoticeKind
import com.vigo.photostudio.ui.components.SectionTitle
import com.vigo.photostudio.ui.components.ToolButton
import com.vigo.photostudio.ui.components.VigoTopBar
import com.vigo.photostudio.ui.components.VigoButton
import com.vigo.photostudio.ui.components.rememberMultiPhotoPicker
import com.vigo.photostudio.ui.theme.VigoColors
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun PrintStudioScreen(nav: Nav, vm: PrintStudioViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val done by vm.done.collectAsStateWithLifecycle()
    val pick = rememberMultiPhotoPicker(12) { vm.addImages(it) }
    var customPaper by remember { mutableStateOf(false) }
    LaunchedEffect(done) { if (done) { vm.consumeDone(); nav.go(Routes.EXPORT) } }

    Box(Modifier.fillMaxSize().background(VigoColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            VigoTopBar("Print Studio", onBack = nav.back)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).testTag("scroll")) {
                PaperPreview(s, vm::tapSlot)
                val layout = s.layout
                Text(
                    if (layout == null) "" else
                        "${s.paper.name}: ${s.filledCount}/${layout.capacity} ảnh · lưới ${layout.columns}×${layout.rows}" +
                            if (layout.rotated) " · ảnh xoay 90° để xếp nhiều hơn" else "",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp),
                )
                if (layout != null && layout.capacity == 0) {
                    Notice("Ảnh ${s.photo.name} không vừa giấy ${s.paper.name} với lề hiện tại.", NoticeKind.WARNING, Modifier.padding(16.dp))
                }
                if (s.selectedSlot != null) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        ToolButton(Icons.Filled.ContentCopy, "Nhân bản", vm::duplicateSelected)
                        ToolButton(Icons.Filled.SwapHoriz, "Đổi ảnh", vm::cycleSelectedImage, enabled = s.images.size > 1)
                        ToolButton(Icons.Filled.Delete, "Xóa", vm::clearSelected)
                        ToolButton(Icons.Filled.Close, "Bỏ chọn", { vm.tapSlot(s.selectedSlot!!) })
                    }
                    Text("Chạm một ô khác để đổi chỗ hai ô.", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, modifier = Modifier.align(Alignment.CenterHorizontally))
                } else if (s.images.isNotEmpty()) {
                    Text("Chạm một ô để chọn, nhân bản, xóa hoặc di chuyển.", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, modifier = Modifier.align(Alignment.CenterHorizontally).padding(4.dp))
                }

                SectionTitle("Ảnh")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    s.images.forEach { im ->
                        Box {
                            Image(im.thumb.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)))
                            Box(
                                Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape)
                                    .background(Color(0x99000000)).bouncyClickable { vm.removeImage(im.id) }
                                    .semantics { contentDescription = "Bỏ ảnh" },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Close, null, tint = Color.White, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                    Surface(onClick = pick, shape = RoundedCornerShape(10.dp), color = VigoColors.Secondary, modifier = Modifier.size(64.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Add, "Thêm ảnh", tint = VigoColors.Primary) }
                    }
                }
                if (s.images.isNotEmpty()) TextButton(onClick = vm::fillAll, modifier = Modifier.padding(start = 8.dp)) { Text("Lấp đầy toàn trang") }

                SectionTitle("Kích thước ảnh thành phẩm")
                ChipRow(listOfNotNull(s.photo.takeIf { p -> s.sizes.none { it.id == p.id } }) + s.sizes, s.photo, { it.name }, vm::setPhoto)
                SectionTitle("Khổ giấy")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChipRow(SizeCatalog.papers + listOfNotNull(s.paper.takeIf { it.id == "custom" }), s.paper, { it.name }, vm::setPaper, Modifier.weight(1f))
                    IconButton(onClick = { customPaper = true }) { Icon(Icons.Filled.Add, "Khổ giấy tùy chỉnh") }
                }
                Spacer(Modifier.height(8.dp))
                LabeledSlider("Lề giấy", s.marginMm, 0f..20f, vm::setMargin, valueText = { "%.1f mm".format(it) }, steps = 39)
                LabeledSlider("Khoảng cách giữa ảnh", s.gapMm, 0f..10f, vm::setGap, valueText = { "%.1f mm".format(it) }, steps = 19)
                SettingSwitch("Tự động xếp tối đa", s.autoMax, vm::setAutoMax)
                if (!s.autoMax) {
                    val countRange = 1f..max(1, s.layout?.capacity ?: 1).toFloat().coerceAtLeast(2f)
                    LabeledSlider("Số lượng bản in", s.requestedCount.toFloat().coerceIn(countRange), countRange,
                        { vm.setCount(it.roundToInt()) }, valueText = { it.roundToInt().toString() })
                }
                SettingSwitch("Cho phép xoay ảnh nếu xếp được nhiều hơn", s.allowRotate, vm::setAllowRotate)
                SectionTitle("Độ phân giải xuất")
                ChipRow(listOf(300, 600), s.dpi, { "$it DPI" }, vm::setDpi)
                val px = SizeMath.toPixels(s.paper.size, s.dpi)
                Text("Trang xuất: ${px.width} × ${px.height} px (${"%.1f".format(px.megapixels)} MP)", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, modifier = Modifier.padding(16.dp, 6.dp))
                Spacer(Modifier.height(12.dp))
            }
            VigoButton(
                "Xuất trang in", vm::finish,
                Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 8.dp),
                enabled = s.filledCount > 0,
            )
        }
        if (customPaper) CustomPaperDialog({ customPaper = false }) { w, h ->
            val e = vm.setCustomPaper(w, h)
            if (e == null) customPaper = false
            e
        }
        s.error?.let {
            AlertDialog(onDismissRequest = vm::dismissError, confirmButton = { TextButton(onClick = vm::dismissError) { Text("OK") } }, text = { Text(it) })
        }
        BusyLayer(s.busy)
    }
}

@Composable
private fun SettingSwitch(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(value, onChange)
    }
}

/** Xem trước toàn trang theo đúng tỷ lệ giấy; ô ảnh vẽ phủ kín (cắt giữa), xoay nếu cần. */
@Composable
private fun PaperPreview(s: PrintUiState, onTap: (Int) -> Unit) {
    val layout = s.layout ?: return
    val paper = layout.paper
    BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        val maxH = 380.dp
        val aspect = (paper.widthMm / paper.heightMm).toFloat()
        val w = minOf(maxWidth, maxH * aspect)
        val paint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
        // Hiệu ứng "chia ảnh": mỗi khi bố cục đổi, các ô hiện lần lượt
        val still = animationsDisabled()
        val deal = remember(layout) { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(layout) { if (!still) deal.animateTo(1f, tween(420 + 28 * layout.slots.size, easing = FastOutSlowInEasing)) }
        Surface(shadowElevation = 6.dp, shape = RoundedCornerShape(2.dp), color = Color.White, modifier = Modifier.width(w).aspectRatio(aspect)) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(layout) {
                    detectTapGestures { pos ->
                        val k = size.width / paper.widthMm.toFloat()
                        layout.slots.firstOrNull { sl ->
                            pos.x >= sl.xMm * k && pos.x <= (sl.xMm + sl.widthMm) * k && pos.y >= sl.yMm * k && pos.y <= (sl.yMm + sl.heightMm) * k
                        }?.let { onTap(it.index) }
                    }
                }
            ) {
                val k = size.width / paper.widthMm.toFloat()
                // Vùng lề (chỉ hiển thị, không in)
                val m = s.marginMm * k
                drawRect(Color(0x22E8834F), Offset(m, m), Size(size.width - 2 * m, size.height - 2 * m), style = Stroke(1f))
                val n = layout.slots.size
                layout.slots.forEach { sl ->
                    val l = (sl.xMm * k).toFloat(); val t = (sl.yMm * k).toFloat()
                    val r = ((sl.xMm + sl.widthMm) * k).toFloat(); val b = ((sl.yMm + sl.heightMm) * k).toFloat()
                    val pIn = ((deal.value * (n + 3) - sl.index) / 3f).coerceIn(0f, 1f)
                    if (pIn <= 0f) return@forEach
                    val pop = 0.7f + 0.3f * pIn
                    paint.alpha = (255 * pIn).toInt()
                    withTransform({ scale(pop, pop, Offset((l + r) / 2f, (t + b) / 2f)) }) {
                    val imgIdx = s.slots.getOrNull(sl.index)
                    val img = imgIdx?.let { s.images.getOrNull(it)?.thumb }
                    if (img == null) {
                        drawRect(Color(0xFFF2E7E1), Offset(l, t), Size(r - l, b - t), alpha = pIn)
                    } else {
                        val dest = RectF(l, t, r, b)
                        val tw = if (sl.rotated) dest.height() else dest.width()
                        val th = if (sl.rotated) dest.width() else dest.height()
                        val sc = max(tw / img.width, th / img.height)
                        val mtx = Matrix().apply {
                            setTranslate(-img.width / 2f, -img.height / 2f)
                            postScale(sc, sc)
                            if (sl.rotated) postRotate(90f)
                            postTranslate(dest.centerX(), dest.centerY())
                        }
                        drawIntoCanvas { c ->
                            c.nativeCanvas.save()
                            c.nativeCanvas.clipRect(dest)
                            c.nativeCanvas.drawBitmap(img, mtx, paint)
                            c.nativeCanvas.restore()
                        }
                    }
                    if (sl.index == s.selectedSlot) {
                        drawRect(Color(0xFFE8834F), Offset(l, t), Size(r - l, b - t), style = Stroke(4f))
                    }
                    }
                }
                paint.alpha = 255
            }
        }
    }
}

@Composable
private fun CustomPaperDialog(onDismiss: () -> Unit, onSave: (Double?, Double?) -> String?) {
    var w by remember { mutableStateOf("100") }
    var h by remember { mutableStateOf("150") }
    var err by remember { mutableStateOf<String?>(null) }
    val kb = KeyboardOptions(keyboardType = KeyboardType.Decimal)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Khổ giấy tùy chỉnh (mm)") },
        confirmButton = { TextButton(onClick = { err = onSave(w.replace(',', '.').toDoubleOrNull(), h.replace(',', '.').toDoubleOrNull()) }) { Text("Dùng") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Hủy") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(w, { w = it }, label = { Text("Rộng (mm)") }, singleLine = true, keyboardOptions = kb)
                OutlinedTextField(h, { h = it }, label = { Text("Cao (mm)") }, singleLine = true, keyboardOptions = kb)
                err?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
    )
}
