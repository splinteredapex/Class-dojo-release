package com.splinteredapex.calmdojo.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.splinteredapex.calmdojo.data.Attachment
import com.splinteredapex.calmdojo.ui.theme.CalmTheme

private sealed interface Screen {
    data object Feed : Screen
    data object Todo : Screen
    data object Timeline : Screen
    data object Settings : Screen
    data object Web : Screen
    data class Media(val items: List<Attachment>, val index: Int) : Screen
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CalmTheme {
                var screen by remember { mutableStateOf<Screen>(Screen.Feed) }

                // Forced update check every time the app comes to the foreground.
                LifecycleEventEffect(Lifecycle.Event.ON_START) {
                    vm.checkForUpdate()
                    vm.markOpened()
                }

                val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
                LaunchedEffect(vm.signedIn) {
                    if (vm.signedIn && Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }

                if (!vm.signedIn) {
                    LoginScreen(onDone = vm::onSignedIn)
                } else {
                    val snackbar = remember { SnackbarHostState() }
                    val tab = screen in listOf(Screen.Feed, Screen.Todo, Screen.Timeline)
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbar) },
                        contentWindowInsets = WindowInsets(0),
                        bottomBar = {
                            if (tab) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                                NavigationBarItem(selected = screen == Screen.Feed, onClick = { screen = Screen.Feed },
                                    icon = { Icon(Icons.Default.Home, null) }, label = { Text("Feed") })
                                NavigationBarItem(selected = screen == Screen.Todo, onClick = { screen = Screen.Todo },
                                    icon = {
                                        BadgedBox(badge = { if (vm.openActionCount > 0) Badge { Text("${vm.openActionCount}") } }) {
                                            Icon(Icons.Default.CheckCircle, null)
                                        }
                                    }, label = { Text("To do") })
                                NavigationBarItem(selected = screen == Screen.Timeline, onClick = { screen = Screen.Timeline },
                                    icon = { Icon(Icons.Default.DateRange, null) }, label = { Text("Timeline") })
                            }
                        }
                    ) { pad ->
                        Box(Modifier.padding(pad).consumeWindowInsets(pad)) {
                            AnimatedContent(screen, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "nav") { s ->
                                when (s) {
                                    Screen.Feed -> FeedScreen(vm, snackbar,
                                        onOpenSettings = { screen = Screen.Settings },
                                        onOpenMedia = { items, i -> screen = Screen.Media(items, i) })
                                    Screen.Todo -> TodoScreen(vm)
                                    Screen.Timeline -> TimelineScreen(vm)
                                    Screen.Settings -> SettingsScreen(vm, onBack = { screen = Screen.Feed }, onOpenWeb = { screen = Screen.Web })
                                    Screen.Web -> WebFallbackScreen(onBack = { screen = Screen.Settings })
                                    is Screen.Media -> MediaViewer(s.items, s.index, onClose = { screen = Screen.Feed })
                                }
                            }
                        }
                    }
                    BackHandler(enabled = screen == Screen.Todo || screen == Screen.Timeline) { screen = Screen.Feed }
                }

                vm.update?.let { info -> UpdateDialog(info, onLater = { vm.update = null }) }
            }
        }
    }
}
