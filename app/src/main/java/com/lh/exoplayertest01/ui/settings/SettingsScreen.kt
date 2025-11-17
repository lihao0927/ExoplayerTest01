package com.lh.exoplayertest01.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lh.exoplayertest01.data.RecordingSettingsDefaults
import com.lh.exoplayertest01.data.SettingsRepository
import com.lh.exoplayertest01.data.SourceType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(repository: SettingsRepository) {
    val current by repository.settings.collectAsState(initial = RecordingSettingsDefaults.default)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Text("采样率") }
        item {
            val options = listOf(44100, 48000)
            ToggleRow(
                labels = options.map { "$it Hz" },
                selectedIndex = options.indexOf(current.sampleRate),
                scope = scope,
                onSelected = { idx -> scope.launch { repository.updateSampleRate(options[idx]) } }
            )
        }
        item { Text("声道") }
        item {
            val options = listOf(1, 2)
            ToggleRow(
                labels = options.map { if (it == 1) "Mono" else "Stereo" },
                selectedIndex = options.indexOf(current.channelCount),
                scope = scope,
                onSelected = { idx -> scope.launch { repository.updateChannelCount(options[idx]) } }
            )
        }
        item { Text("AAC 码率") }
        item {
            val options = listOf(96, 128, 160, 192)
            ToggleRow(
                labels = options.map { "$it kbps" },
                selectedIndex = options.indexOf(current.bitrateKbps),
                scope = scope,
                onSelected = { idx -> scope.launch { repository.updateBitrateKbps(options[idx]) } }
            )
        }
        item { Text("输入源") }
        item {
            val options = listOf(SourceType.PlaybackCapture, SourceType.Microphone)
            ToggleRow(
                labels = listOf("系统回放捕获", "麦克风"),
                selectedIndex = options.indexOf(current.sourceType),
                scope = scope,
                onSelected = { idx -> scope.launch { repository.updateSourceType(options[idx]) } }
            )
        }
        item {
            val kbPerMinute = (current.bitrateKbps * 60) / 8
            Column {
                Text("当前配置：${current.sampleRate} Hz · ${if (current.channelCount == 1) "Mono" else "Stereo"} · ${current.bitrateKbps} kbps")
                Spacer(Modifier.height(8.dp))
                Text("体积估算：约 ${kbPerMinute} KB/分钟")
            }
        }
    }
}

@Composable
private fun ToggleRow(labels: List<String>, selectedIndex: Int, scope: CoroutineScope, onSelected: (Int) -> Unit) {
    var selected by remember { mutableStateOf(selectedIndex.coerceIn(0, labels.lastIndex)) }
    LaunchedEffect(selectedIndex) { selected = selectedIndex.coerceIn(0, labels.lastIndex) }
    Row(modifier = Modifier.wrapContentWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { index, label ->
            FilterChip(
                selected = selected == index,
                onClick = { selected = index; onSelected(index) },
                label = { Text(label) }
            )
        }
    }
}