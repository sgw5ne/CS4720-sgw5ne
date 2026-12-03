package edu.virginia.cs4720.sgw5ne.finalproject

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import edu.virginia.cs4720.sgw5ne.finalproject.data.ThemeMode
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Settings saved with DataStore. Wait for the first read (milliseconds) so the app
            // doesn't flash the wrong theme.
            val settingsViewModel: SettingsViewModel = viewModel()
            val settings = settingsViewModel.settings.collectAsState().value ?: return@setContent
            val darkTheme = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // Status and navigation bar icons follow the app's theme, not the phone's.
            DisposableEffect(darkTheme) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { darkTheme }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            CompositionLocalProvider(LocalUserSettings provides settings) {
                FinalprojectTheme(darkTheme = darkTheme) {
                    val navController = rememberNavController()
                    val backStackEntry by navController.currentBackStackEntryAsState()
                    // Bottom bar only appears on the top-level tabs, not the login flow.
                    val currentTab = TopLevelTab.fromRoute(backStackEntry?.destination?.route)
                    val badgeViewModel: NotificationBadgeViewModel = viewModel()
                    val notificationCount by badgeViewModel.count.collectAsState()
                    val messagesBadgeViewModel: MessagesBadgeViewModel = viewModel()
                    val messageCount by messagesBadgeViewModel.count.collectAsState()
                    // Shares your friend list with your friends (friends of friends on profiles).
                    viewModel<FriendListSyncViewModel>()
                    // Publishes your busy/free times to your groups while the app is open.
                    viewModel<AvailabilitySyncViewModel>()

                    Scaffold(
                        modifier = Modifier.fillMaxSize(),
                        bottomBar = {
                            if (currentTab != null) {
                                AppBottomBar(
                                    currentTab = currentTab,
                                    onTabSelected = { navController.navigateToTab(it) },
                                    notificationCount = notificationCount,
                                    messageCount = messageCount
                                )
                            }
                        }
                    ) { innerPadding ->
                        AppNavHost(
                            navController = navController,
                            modifier = Modifier.padding(innerPadding)
                        )
                    }
                }
            }
        }
    }
}
