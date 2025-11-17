package com.lh.exoplayertest01

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.lh.exoplayertest01.data.RecordingRepository
import com.lh.exoplayertest01.data.SettingsRepository
import com.lh.exoplayertest01.ui.home.HomeScreen
import com.lh.exoplayertest01.ui.list.RecordingListScreen
import com.lh.exoplayertest01.ui.player.PlayerScreen
import com.lh.exoplayertest01.ui.settings.SettingsScreen
import com.lh.exoplayertest01.ui.theme.ExoplayerTest01Theme
import com.lh.exoplayertest01.viewmodel.RecordingViewModel
import com.lh.exoplayertest01.viewmodel.RecordingViewModelFactory
import java.net.URLDecoder
import java.net.URLEncoder

sealed class Screen(val route: String, val title: String) {
    object Home : Screen("home", "主页")
    object Settings : Screen("settings", "设置")
    object RecordingList : Screen("list", "录音列表")
    object Player : Screen("player/{path}", "播放器") {
        fun createRoute(path: String): String {
            val encodedPath = URLEncoder.encode(path, "UTF-8")
            return "player/$encodedPath"
        }
    }
}

class MainActivity : ComponentActivity() {
    private val recordingViewModel: RecordingViewModel by viewModels { RecordingViewModelFactory(this) }
    
    // Repositories are now provided by the Application class
    private val settingsRepository: SettingsRepository by lazy { (application as MainApplication).settingsRepository }
    private val recordingRepository: RecordingRepository by lazy { (application as MainApplication).recordingRepository }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContent {
            ExoplayerTest01Theme {
                val navController = rememberNavController()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val currentDestination = navBackStackEntry?.destination
                val currentScreen = when (currentDestination?.route) {
                    Screen.Home.route -> Screen.Home
                    Screen.Settings.route -> Screen.Settings
                    Screen.RecordingList.route -> Screen.RecordingList
                    Screen.Player.route -> Screen.Player
                    else -> Screen.Home
                }

                val canPop = navController.previousBackStackEntry != null
                Scaffold(modifier = Modifier.fillMaxSize(), topBar = {
                    TopAppBar(
                        title = { Text(currentScreen.title) },
                        actions = {
                            if (!canPop) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { navController.navigate(Screen.Home.route) }) { Text("主页") }
                                    Button(onClick = { navController.navigate(Screen.Settings.route) }) { Text("设置") }
                                    Button(onClick = { navController.navigate(Screen.RecordingList.route) }) { Text("录音列表") }
                                }
                            }
                        },
                        navigationIcon = {
                            if (canPop) {
                                IconButton(onClick = { navController.popBackStack() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                                }
                            }
                        }
                    )
                }) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = Screen.Home.route,
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        composable(Screen.Home.route) {
                            HomeScreen(settingsRepository = settingsRepository, viewModel = recordingViewModel)
                        }
                        composable(Screen.Settings.route) {
                            SettingsScreen(repository = settingsRepository)
                        }
                        composable(Screen.RecordingList.route) {
                            RecordingListScreen(repository = recordingRepository, onPlay = { item ->
                                navController.navigate(Screen.Player.createRoute(item.path))
                            })
                        }
                        composable(
                            Screen.Player.route,
                            arguments = listOf(navArgument("path") { type = NavType.StringType })
                        ) { backStackEntry ->
                            val path = backStackEntry.arguments?.getString("path") ?: ""
                            val decodedPath = URLDecoder.decode(path, "UTF-8")
                            PlayerScreen(path = decodedPath, onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}