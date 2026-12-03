package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.vectorResource

/** The top-level destinations shown in the bottom bar. */
enum class TopLevelTab(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: @Composable () -> ImageVector
) {
    HOME(Routes.HOME, R.string.tab_home, { Icons.Filled.Home }),
    MESSAGES(Routes.MESSAGES, R.string.tab_messages, { ImageVector.vectorResource(R.drawable.ic_chat) }),
    GROUPS(Routes.GROUPS, R.string.tab_groups, { ImageVector.vectorResource(R.drawable.ic_groups) }),
    SEARCH(Routes.SEARCH, R.string.tab_search, { Icons.Filled.Search }),
    NOTIFICATIONS(Routes.NOTIFICATIONS, R.string.tab_notifications, { Icons.Filled.Notifications }),
    PROFILE(Routes.PROFILE, R.string.tab_profile, { Icons.Filled.Person });

    companion object {
        fun fromRoute(route: String?): TopLevelTab? = entries.firstOrNull { it.route == route }
    }
}

/**
 * Shared bottom navigation bar (home / messages / groups / search / alerts / profile).
 * The Alerts tab shows a badge with [notificationCount] when anything is waiting on you, and
 * Messages one with [messageCount] (unread chats plus message requests).
 * Material NavigationBar items are 80dp tall, well above the 48dp touch-target minimum,
 * and always show a text label so meaning never depends on the icon alone.
 */
@Composable
fun AppBottomBar(
    currentTab: TopLevelTab,
    onTabSelected: (TopLevelTab) -> Unit,
    modifier: Modifier = Modifier,
    notificationCount: Int = 0,
    messageCount: Int = 0,
) {
    NavigationBar(modifier = modifier) {
        TopLevelTab.entries.forEach { tab ->
            NavigationBarItem(
                selected = tab == currentTab,
                onClick = { onTabSelected(tab) },
                // The visible label already names the tab, so the icon is decorative for TalkBack.
                icon = {
                    val badgeCount = when (tab) {
                        TopLevelTab.NOTIFICATIONS -> notificationCount
                        TopLevelTab.MESSAGES -> messageCount
                        else -> 0
                    }
                    val badgePlural = if (tab == TopLevelTab.MESSAGES) R.plurals.messages_badge_description
                    else R.plurals.notifications_badge_description
                    BadgedBox(
                        badge = {
                            if (badgeCount > 0) {
                                val description = pluralStringResource(badgePlural, badgeCount, badgeCount)
                                Badge(modifier = Modifier.semantics { contentDescription = description }) {
                                    Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                                }
                            }
                        }
                    ) {
                        Icon(tab.icon(), contentDescription = null)
                    }
                },
                label = { Text(stringResource(tab.labelRes)) }
            )
        }
    }
}
