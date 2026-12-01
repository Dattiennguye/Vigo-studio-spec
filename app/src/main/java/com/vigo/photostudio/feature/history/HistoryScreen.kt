package com.vigo.photostudio.feature.history

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.vigo.photostudio.core.image.BitmapLoader
import com.vigo.photostudio.data.repository.Workspace
import com.vigo.photostudio.domain.interfaces.ExportRecord
import com.vigo.photostudio.domain.interfaces.HistoryRepository
import com.vigo.photostudio.navigation.Nav
import com.vigo.photostudio.navigation.Routes
import com.vigo.photostudio.ui.components.VigoTopBar
import com.vigo.photostudio.ui.theme.VigoColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repo: HistoryRepository,
    private val loader: BitmapLoader,
    private val workspace: Workspace,
) : ViewModel() {
    val items: StateFlow<List<ExportRecord>> = repo.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun thumbnail(uri: String): ImageBitmap? =
        runCatching { loader.decode(Uri.parse(uri), 240).bitmap.asImageBitmap() }.getOrNull()

    fun delete(id: Long) = viewModelScope.launch { repo.delete(id) }
    fun clear() = viewModelScope.launch { repo.clear() }
    fun reopen(r: ExportRecord) = workspace.setSource(Uri.parse(r.uri), r.fileName)
}

@Composable
fun HistoryScreen(nav: Nav, vm: HistoryViewModel = hiltViewModel()) {
    val items by vm.items.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmClear by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    Column(Modifier.fillMaxSize().background(VigoColors.Background)) {
        VigoTopBar("Lịch sử xuất ảnh", onBack = nav.back) {
            if (items.isNotEmpty()) IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.DeleteSweep, "Xóa lịch sử") }
        }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Chưa có ảnh nào được xuất.", color = VigoColors.TextMuted)
            }
            return@Column
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items, key = { it.id }) { r ->
                var thumb by remember(r.uri) { mutableStateOf<ImageBitmap?>(null) }
                var missing by remember(r.uri) { mutableStateOf(false) }
                LaunchedEffect(r.uri) {
                    thumb = vm.thumbnail(r.uri)
                    missing = thumb == null
                }
                Surface(
                    shape = RoundedCornerShape(16.dp), color = VigoColors.Surface,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(enabled = !missing) {
                        val view = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(r.uri), r.mime)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(view) }
                    },
                ) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)).background(VigoColors.Secondary)) {
                            thumb?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.fileName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${r.width}×${r.height} px · ${r.dpi} DPI · ${r.sizeBytes / 1024} KB", style = MaterialTheme.typography.bodyMedium, color = VigoColors.TextMuted)
                            Text(
                                if (missing) "File không còn tồn tại" else "${r.module} · ${fmt.format(Date(r.createdAt))}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (missing) VigoColors.Error else VigoColors.TextMuted,
                            )
                        }
                        if (!missing) IconButton(onClick = { vm.reopen(r); nav.go(Routes.EDITOR) }) { Icon(Icons.Filled.Edit, "Chỉnh tiếp") }
                        IconButton(onClick = { vm.delete(r.id) }) { Icon(Icons.Filled.Delete, "Xóa khỏi lịch sử") }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Xóa lịch sử?") },
            text = { Text("Chỉ xóa danh sách trong ứng dụng. Các file ảnh đã lưu vẫn còn trong thư viện.") },
            confirmButton = { TextButton(onClick = { vm.clear(); confirmClear = false }) { Text("Xóa") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Hủy") } },
        )
    }
}
