package com.lh.exoplayertest01.ui.list

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.lh.exoplayertest01.data.RecordingEntity
import com.lh.exoplayertest01.data.RecordingRepository
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecordingListScreen(repository: RecordingRepository, onPlay: (RecordingEntity) -> Unit) {
    val items by repository.allRecordings.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var showRenameDialog by remember { mutableStateOf<RecordingEntity?>(null) }

    if (showRenameDialog != null) {
        RenameDialog(
            item = showRenameDialog!!,
            onDismiss = { showRenameDialog = null },
            onRename = { item, newName ->
                scope.launch {
                    repository.rename(item, newName)
                }
                showRenameDialog = null
            }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items) { item ->
            Column {
                Text(item.name)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(formatDuration(item.duration))
                    Text(formatDate(item.createdAt))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { onPlay(item) }) { Text("播放") }
                    Button(onClick = { showRenameDialog = item }) { Text("重命名") }
                    Button(onClick = { shareRecording(context, item) }) { Text("分享") }
                    Button(onClick = {
                        scope.launch {
                            repository.delete(item)
                        }
                    }) { Text("删除") }
                }
            }
            HorizontalDivider()
        }
    }
}

@Composable
private fun RenameDialog(item: RecordingEntity, onDismiss: () -> Unit, onRename: (RecordingEntity, String) -> Unit) {
    var newName by remember { mutableStateOf(item.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("重命名") },
        text = { TextField(value = newName, onValueChange = { newName = it }) },
        confirmButton = {
            Button(onClick = { onRename(item, newName) }) {
                Text("确定")
            }
        },
        dismissButton = {
            Button(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

private fun shareRecording(context: Context, recording: RecordingEntity) {
    val file = File(recording.path)
    val uri = FileProvider.getUriForFile(context, context.applicationContext.packageName + ".provider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/m4a"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享录音"))
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return "未知时长"
    val s = ms / 1000
    val m = s / 60
    val r = s % 60
    return String.format(Locale.US, "%02d:%02d", m, r)
}

private fun formatDate(ts: Long): String {
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(ts))
}
