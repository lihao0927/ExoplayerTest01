package com.lh.exoplayertest01.ui.player

import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lh.exoplayertest01.MainApplication
import com.lh.exoplayertest01.util.M4aToAacParser
import com.lh.exoplayertest01.viewmodel.PlayerViewModel
import com.lh.exoplayertest01.viewmodel.PlayerViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch

@Composable
fun PlayerScreen(path: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as MainApplication
    val viewModel: PlayerViewModel = viewModel(
        factory = PlayerViewModelFactory(app.recordingRepository, context)
    )

    val recordedDuration by viewModel.recordedDuration.collectAsState()
    val exoPlayerDuration by viewModel.exoPlayerDuration.collectAsState()

    LaunchedEffect(path) {
        viewModel.loadRecording(path)
        Log.i("lihao", "PlayerScreen: $path")
        GlobalScope.launch(Dispatchers.IO) {

            M4aToAacParser.parseAacFile(path)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Duration Comparison", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))

        Text("Recorded Duration (from DB):", fontWeight = FontWeight.SemiBold)
        Text("$recordedDuration ms")

        Spacer(Modifier.height(16.dp))

        Text("ExoPlayer Parsed Duration:", fontWeight = FontWeight.SemiBold)
        Text("$exoPlayerDuration ms")
        
        // TODO: Add player controls (Play, Pause, Seekbar, etc.) later
    }
}
