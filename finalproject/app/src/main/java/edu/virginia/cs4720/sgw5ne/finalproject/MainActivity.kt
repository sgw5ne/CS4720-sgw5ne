package edu.virginia.cs4720.sgw5ne.finalproject

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FinalprojectTheme {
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
