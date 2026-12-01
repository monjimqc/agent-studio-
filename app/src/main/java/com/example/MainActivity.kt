package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.StudioTab
import com.example.ui.components.SessionCacheBottomSheet
import com.example.ui.components.StudioBottomBar
import com.example.ui.components.StudioHeader
import com.example.ui.screens.AudioVoiceScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.CreativeMediaScreen
import com.example.ui.screens.GroundingHistoryScreen
import com.example.ui.screens.MadawiLabScreen
import com.example.ui.screens.VisionScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                GeminiStudioApp()
            }
        }
    }
}

@Composable
fun GeminiStudioApp(viewModel: StudioViewModel = viewModel()) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.snackbarMessage) {
        uiState.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissSnackbar()
        }
    }

    Scaffold(
        topBar = {
            StudioHeader(
                currentTab = uiState.currentTab,
                selectedModel = uiState.selectedChatModel,
                isThinkingMode = uiState.isHighThinking,
                isOfflineMode = uiState.isOfflineMode,
                preferCacheFirst = uiState.preferOfflineCacheFirst,
                cachedCount = uiState.cachedResponseCount,
                onOpenCacheSettings = { viewModel.openSettingsSheet() }
            )
        },
        bottomBar = {
            StudioBottomBar(
                currentTab = uiState.currentTab,
                onTabSelected = { viewModel.setTab(it) }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Crossfade(
                targetState = uiState.currentTab,
                label = "StudioTabCrossfade"
            ) { tab ->
                when (tab) {
                    StudioTab.CHAT -> ChatScreen(viewModel = viewModel, uiState = uiState)
                    StudioTab.CREATIVE -> CreativeMediaScreen(viewModel = viewModel, uiState = uiState)
                    StudioTab.VISION -> VisionScreen(viewModel = viewModel, uiState = uiState)
                    StudioTab.AUDIO -> AudioVoiceScreen(viewModel = viewModel, uiState = uiState)
                    StudioTab.GROUNDING -> GroundingHistoryScreen(viewModel = viewModel, uiState = uiState)
                    StudioTab.MADAWI -> MadawiLabScreen(viewModel = viewModel, uiState = uiState)
                }
            }
        }
    }

    if (uiState.isSettingsSheetOpen) {
        SessionCacheBottomSheet(
            uiState = uiState,
            onDismiss = { viewModel.closeSettingsSheet() },
            onToggleOfflineCache = { viewModel.toggleOfflineCache(it) },
            onTogglePreferCacheFirst = { viewModel.togglePreferCacheFirst(it) },
            onToggleForceOffline = { viewModel.toggleForceOfflineMode(it) },
            onSelectTtlHours = { viewModel.setCacheTtlHours(it) },
            onClearCache = { viewModel.clearAiResponseCache() },
            onResetSettings = { viewModel.resetSessionSettings() }
        )
    }
}

@Composable
fun Greeting(name: String, modifier: Modifier = Modifier) {
    Text(text = "Hello $name!", modifier = modifier)
}

@Preview(showBackground = true)
@Composable
fun GreetingPreview() {
    MyApplicationTheme { Greeting("Android") }
}
