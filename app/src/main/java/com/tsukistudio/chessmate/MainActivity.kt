package com.tsukistudio.chessmate

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tsukistudio.chessmate.analysis.ChessMateViewModel
import com.tsukistudio.chessmate.ui.screens.AboutScreen
import com.tsukistudio.chessmate.ui.screens.BoardScreen
import com.tsukistudio.chessmate.ui.screens.CaptureScreen
import com.tsukistudio.chessmate.ui.screens.HomeScreen
import com.tsukistudio.chessmate.ui.screens.SettingsScreen
import com.tsukistudio.chessmate.ui.theme.ChessColors
import com.tsukistudio.chessmate.ui.theme.ChessMateTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ChessMateTheme {
                Surface(color = ChessColors.Background, modifier = Modifier.fillMaxSize()) {
                    AppRoot()
                }
            }
        }
    }
}

private enum class Dest(val label: String) {
    HOME("Home"),
    BOARD("Board"),
    CAPTURE("Read"),
    SETTINGS("Engine"),
    ABOUT("About")
}

@Composable
private fun AppRoot() {
    val vm: ChessMateViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val capture by vm.capture.collectAsStateWithLifecycle()
    var dest by remember { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        val message = state.message
        if (message != null) {
            snackbar.showSnackbar(message)
            vm.clearMessage()
        }
    }

    Scaffold(
        containerColor = ChessColors.Background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = ChessColors.Surface) {
                Dest.values().forEachIndexed { index, item ->
                    NavigationBarItem(
                        modifier = Modifier.testTag("nav_" + item.name.lowercase()),
                        selected = dest == index,
                        onClick = { dest = index },
                        icon = { Text(item.label.take(1), color = ChessColors.Emerald, fontSize = 13.sp) },
                        label = { Text(item.label, fontSize = 10.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (Dest.values()[dest]) {
                Dest.HOME -> HomeScreen(state, vm, onOpenBoard = { dest = 1 }, onOpenSettings = { dest = 3 })
                Dest.BOARD -> BoardScreen(state, vm)
                Dest.CAPTURE -> CaptureScreen(state, capture, vm, onOpenBoard = { dest = 1 })
                Dest.SETTINGS -> SettingsScreen(state, vm)
                Dest.ABOUT -> AboutScreen()
            }
        }
    }

    if (state.showFirstRunWarning) {
        AlertDialog(
            onDismissRequest = { },
            title = { Text("Before you analyse", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "ChessMate AI runs a real chess engine on this phone for studying and analysing your own " +
                        "games.\n\nUsing it during a rated or competitive game on Lichess, chess.com or anywhere " +
                        "else is cheating. Both sites detect engine assistance and close accounts for it.\n\n" +
                        "The app has a Guarded mode that hides recommendations for exactly that reason.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.acceptWarning() }) { Text("I understand") }
            }
        )
    }
}
