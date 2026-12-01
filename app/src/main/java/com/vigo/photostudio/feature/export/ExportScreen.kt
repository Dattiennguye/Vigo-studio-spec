package com.vigo.photostudio.feature.export

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vigo.photostudio.core.common.SizeMath
import com.vigo.photostudio.core.export.ExportFormat
import com.vigo.photostudio.domain.models.SizeCatalog
import com.vigo.photostudio.navigation.Nav
import com.vigo.photostudio.navigation.Routes
import com.vigo.photostudio.ui.components.BusyOverlay
import com.vigo.photostudio.ui.components.ChipRow
import com.vigo.photostudio.ui.components.EmptyPickState
import com.vigo.photostudio.ui.components.LabeledSlider
import com.vigo.photostudio.ui.components.Notice
import com.vigo.photostudio.ui.components.NoticeKind
import com.vigo.photostudio.ui.components.SectionTitle
import com.vigo.photostudio.ui.components.VigoTopBar
import com.vigo.photostudio.ui.components.rememberSinglePhotoPicker
import com.vigo.photostudio.ui.theme.VigoColors

@Composable
fun ExportScreen(nav: Nav, vm: ExportViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val event by vm.event.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pick = rememberSinglePhotoPicker { vm.pick(it) }
    val createDoc = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        if (uri != null) vm.saveToPicked(uri)
    }
    LaunchedEffect(event) {
        val e = event
        if (e is ExportEvent.Share) {
            vm.consumeEvent()
            val send = Intent(Intent.ACTION_SEND).apply {
                type = e.mime
                putExtra(Intent.EXTRA_STREAM, e.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Chia sẻ ảnh"))
        }
    }

    Box(Modifier.fillMaxSize().background(VigoColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            VigoTopBar("Export Center", onBack = nav.back) {
                if (s.work != null) IconButton(onClick = pick) { Icon(Icons.Filled.PhotoLibrary, "Chọn ảnh khác") }
            }
            if (s.work == null) {
                EmptyPickState("Xuất & chuyển đổi ảnh", "Đổi định dạng JPG / PNG / WebP, chọn DPI, chất lượng và độ phân giải.", pick)
                return@Column
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                s.thumb?.let {
                    Image(
                        it.asImageBitmap(), null, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).padding(16.dp).clip(RoundedCornerShape(12.dp)),
                    )
                }
                Text(
                    "${s.work?.origin} · nguồn ${s.sourceWidth}×${s.sourceHeight} px",
                    style = MaterialTheme.typography.labelLarge, color = VigoColors.TextMuted,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )

                SectionTitle("Định dạng")
                ChipRow(ExportFormat.values().toList(), s.format, { it.label }, vm::setFormat)
                if (s.work?.hasAlpha == true && !s.format.supportsAlpha) {
                    Notice("JPG không hỗ trợ nền trong suốt — vùng trong suốt sẽ thành nền trắng. Chọn PNG hoặc WebP để giữ trong suốt.", NoticeKind.WARNING, Modifier.padding(16.dp, 8.dp))
                }
                if (s.format.lossy && !(s.format == ExportFormat.WEBP && s.webpLossless)) {
                    LabeledSlider("Chất lượng", s.quality.toFloat(), 10f..100f, { vm.setQuality(it.toInt()) }, vm::commitQuality)
                }
                if (s.format == ExportFormat.WEBP) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("WebP không nén mất dữ liệu (lossless)", modifier = Modifier.weight(1f))
                        Switch(s.webpLossless, vm::setWebpLossless)
                    }
                }

                SectionTitle("DPI")
                var customDpi by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ChipRow(listOf(72) + SizeCatalog.dpiOptions, s.dpi, { "$it" }, vm::setDpi, Modifier.weight(1f))
                }
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        customDpi, { customDpi = it.filter(Char::isDigit).take(4) },
                        label = { Text("DPI khác") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(140.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { customDpi.toIntOrNull()?.let(vm::setDpi) }) { Text("Áp dụng") }
                }
                if (s.format == ExportFormat.WEBP) {
                    Text("WebP không có trường DPI chuẩn: DPI chỉ dùng để tính kích thước pixel.", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted, modifier = Modifier.padding(16.dp, 4.dp))
                }

                SectionTitle("Độ phân giải")
                val modes = if (s.work?.physicalSize != null) SizeMode.values().toList() else listOf(SizeMode.ORIGINAL, SizeMode.LONG_EDGE)
                ChipRow(modes, s.sizeMode, { it.label }, vm::setSizeMode)
                if (s.sizeMode == SizeMode.LONG_EDGE) {
                    var edge by remember(s.longEdge) { mutableStateOf(s.longEdge.toString()) }
                    Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(edge, { edge = it.filter(Char::isDigit).take(5) }, label = { Text("Cạnh dài (px)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(160.dp))
                        TextButton(onClick = { edge.toIntOrNull()?.let(vm::setLongEdge) }) { Text("Áp dụng") }
                    }
                }
                val t = s.target
                val ps = s.work?.physicalSize
                Text(
                    buildString {
                        append("Ảnh xuất: ${t.width} × ${t.height} px")
                        if (ps != null) append(" · in ${"%.1f".format(ps.widthMm / 10)}×${"%.1f".format(ps.heightMm / 10)} cm")
                        else append(" · in ở ${s.dpi} DPI ≈ ${"%.1f".format(t.width / s.dpi.toFloat() * 2.54f)}×${"%.1f".format(t.height / s.dpi.toFloat() * 2.54f)} cm")
                    },
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp, 8.dp),
                )
                if (s.isUpscale) {
                    Notice("Kích thước xuất lớn hơn ảnh nguồn (${s.sourceWidth}×${s.sourceHeight} px). Ảnh sẽ được phóng to — việc này không tạo thêm chi tiết thật.", NoticeKind.WARNING, Modifier.padding(horizontal = 16.dp))
                }
                s.sourceDpi?.let { d ->
                    if (d < 250) Notice("Ảnh nguồn chỉ tương đương ≈ ${d.toInt()} DPI ở kích thước in này — bản in có thể không sắc nét.", NoticeKind.WARNING, Modifier.padding(16.dp, 8.dp))
                }
                if (t.width.toLong() * t.height > SizeMath.MAX_TOTAL_PX) {
                    Notice("Kích thước vượt giới hạn ${SizeMath.MAX_TOTAL_PX / 1_000_000} MP.", NoticeKind.ERROR, Modifier.padding(16.dp, 8.dp))
                }
                Spacer(Modifier.height(12.dp))
            }
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = vm::saveToGallery, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Save, null); Spacer(Modifier.width(6.dp)); Text("Lưu vào thư viện ảnh")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { createDoc.launch(vm.suggestedFileName()) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Folder, null); Spacer(Modifier.width(6.dp)); Text("Lưu vào…")
                    }
                    OutlinedButton(onClick = vm::share, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.Share, null); Spacer(Modifier.width(6.dp)); Text("Chia sẻ")
                    }
                }
            }
        }
        s.savedName?.let {
            AlertDialog(
                onDismissRequest = vm::dismiss,
                title = { Text("Đã xuất ảnh") },
                text = { Text(it) },
                confirmButton = { TextButton(onClick = vm::dismiss) { Text("OK") } },
                dismissButton = { TextButton(onClick = { vm.dismiss(); nav.go(Routes.HISTORY) }) { Text("Xem lịch sử") } },
            )
        }
        s.error?.let {
            AlertDialog(onDismissRequest = vm::dismiss, confirmButton = { TextButton(onClick = vm::dismiss) { Text("OK") } }, title = { Text("Không xuất được") }, text = { Text(it) })
        }
        s.busy?.let { BusyOverlay(it) }
    }
}
