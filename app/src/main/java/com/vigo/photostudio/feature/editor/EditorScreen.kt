package com.vigo.photostudio.feature.editor

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import com.vigo.photostudio.ui.components.bouncyClickable
import com.vigo.photostudio.ui.components.animationsDisabled
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vigo.photostudio.domain.models.AdjustTool
import com.vigo.photostudio.domain.models.SharpenLevel
import com.vigo.photostudio.navigation.Nav
import com.vigo.photostudio.navigation.Routes
import com.vigo.photostudio.ui.components.BusyLayer
import com.vigo.photostudio.ui.components.ChipRow
import com.vigo.photostudio.ui.components.EmptyPickState
import com.vigo.photostudio.ui.components.LabeledSlider
import com.vigo.photostudio.ui.components.VigoTopBar
import com.vigo.photostudio.ui.components.VigoButton
import com.vigo.photostudio.ui.components.rememberSinglePhotoPicker
import com.vigo.photostudio.ui.theme.VigoColors

@Composable
fun EditorScreen(nav: Nav, vm: EditorViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val done by vm.done.collectAsStateWithLifecycle()
    val pick = rememberSinglePhotoPicker { vm.pick(it) }
    LaunchedEffect(done) { if (done) { vm.consumeDone(); nav.go(Routes.EXPORT) } }

    Box(Modifier.fillMaxSize().background(VigoColors.Background)) {
        Column(Modifier.fillMaxSize()) {
            VigoTopBar("Photo Editor", onBack = nav.back) {
                IconButton(onClick = vm::undo, enabled = s.canUndo) { Icon(Icons.AutoMirrored.Filled.Undo, "Hoàn tác") }
                IconButton(onClick = vm::redo, enabled = s.canRedo) { Icon(Icons.AutoMirrored.Filled.Redo, "Làm lại") }
                if (s.source != null) IconButton(onClick = pick) { Icon(Icons.Filled.PhotoLibrary, "Đổi ảnh") }
            }
            val src = s.source
            if (src == null) {
                EmptyPickState("Chỉnh sửa ảnh", "Sáng, màu, tương phản, độ nét, giảm nhiễu. Mọi chỉnh sửa đều hoàn tác được.", pick)
                return@Column
            }
            // Vùng ảnh: giữ để so sánh trước / sau
            Box(
                Modifier.weight(1f).fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(16.dp)).background(VigoColors.Canvas)
                    .pointerInput(Unit) {
                        detectTapGestures(onPress = {
                            vm.setComparing(true)
                            tryAwaitRelease()
                            vm.setComparing(false)
                        })
                    },
                contentAlignment = Alignment.Center,
            ) {
                val shown = if (s.comparing) src else (s.rendered ?: src)
                Image(shown.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                Text(
                    if (s.comparing) "Ảnh gốc" else "Giữ để so sánh",
                    color = Color.White, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.TopCenter).padding(8.dp).background(Color(0x66000000), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
                )
                if (s.rendering && !animationsDisabled()) LinearProgressIndicator(Modifier.fillMaxWidth().align(Alignment.BottomCenter))
            }

            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = vm::rotate) { Icon(Icons.Filled.RotateRight, "Xoay 90°") }
                IconButton(onClick = vm::flip) { Icon(Icons.Filled.Flip, "Lật ngang") }
                Text("Đen trắng", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
                Switch(checked = s.adjustments.grayscale, onCheckedChange = { vm.toggleGrayscale() }, modifier = Modifier.padding(start = 6.dp))
                Spacer(Modifier.weight(1f))
                TextButton(onClick = vm::resetAll) { Text("Reset toàn bộ") }
            }

            val tool = s.tool
            LabeledSlider(
                label = tool.label,
                value = tool.get(s.adjustments),
                range = tool.min..tool.max,
                onChange = { vm.setValue(tool, it) },
                onFinished = vm::commit,
                onReset = { vm.resetTool(tool) },
            )
            if (tool == AdjustTool.SHARPNESS) {
                ChipRow(SharpenLevel.values().toList(), s.adjustments.sharpenLevel, { it.label }, vm::setSharpenLevel)
                Spacer(Modifier.height(6.dp))
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AdjustTool.values().forEach { t ->
                    val v = t.get(s.adjustments)
                    val selected = t == tool
                    val chipBg by animateColorAsState(if (selected) VigoColors.Primary else VigoColors.Surface, tween(220), label = "chipBg")
                    val chipFg by animateColorAsState(if (selected) Color.White else VigoColors.Text, tween(220), label = "chipFg")
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(chipBg)
                            .bouncyClickable { vm.selectTool(t) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(t.label, style = MaterialTheme.typography.labelMedium, color = chipFg)
                        Text(
                            if (v == 0f) "·" else v.toInt().toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) Color.White else VigoColors.PrimaryDark,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp, 8.dp)) {
                VigoButton("Xong · Xuất ảnh", vm::finish, Modifier.fillMaxWidth(), icon = Icons.Filled.Check)
            }
        }
        s.error?.let {
            AlertDialog(onDismissRequest = vm::dismissError, confirmButton = { TextButton(onClick = vm::dismissError) { Text("OK") } }, title = { Text("Lỗi") }, text = { Text(it) })
        }
        BusyLayer(s.busy)
    }
}
