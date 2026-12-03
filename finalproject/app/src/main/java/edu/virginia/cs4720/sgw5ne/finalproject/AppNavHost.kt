package edu.virginia.cs4720.sgw5ne.finalproject

import edu.virginia.cs4720.sgw5ne.finalproject.data.UserSettings
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import edu.virginia.cs4720.sgw5ne.finalproject.data.AuthRepository
import edu.virginia.cs4720.sgw5ne.finalproject.data.ChatKey

/** Route names for every screen in the app. */
object Routes {
    // Auth flow (no bottom bar)
    const val LOGIN_MENU = "login_menu"
    const val LOGIN = "login"
    const val SIGN_UP = "sign_up"
    /** After a first Google sign-in: the new account picks its username. */
    const val CHOOSE_USERNAME = "choose_username"

    // Top-level tabs (bottom bar visible)
    const val HOME = "home"
    const val MESSAGES = "messages"
    const val GROUPS = "groups"
    const val SEARCH = "search"
    const val NOTIFICATIONS = "notifications"
    const val PROFILE = "profile"

    // Detail screens and forms (no bottom bar). Patterns hold {arguments}.
    const val GROUP = "group/{${GroupDetailViewModel.ARG_GROUP_ID}}"
    const val EVENT = "event/{${EventDetailsViewModel.ARG_EVENT_ID}}"
    const val FRIENDS = "friends"
    const val CALENDAR = "calendar"
    const val CATEGORIES = "categories"
    const val AVAILABILITY = "availability"
    const val EDIT_EVENT = "edit_event/{${AddEventViewModel.ARG_EVENT_ID}}"
    const val USER = "user/{${UserProfileViewModel.ARG_UID}}"
    const val CHAT = "chat/{${ChatViewModel.ARG_KIND}}/{${ChatViewModel.ARG_ID}}"
    const val MESSAGE_REQUESTS = "message_requests"
    const val EDIT_PROFILE = "edit_profile"
    const val SETTINGS = "settings"
    const val GROUP_AVAILABILITY = "group/{${GroupDetailViewModel.ARG_GROUP_ID}}/availability"
    const val ADD_EVENT = "add_event?${AddEventViewModel.ARG_GROUP_ID}={${AddEventViewModel.ARG_GROUP_ID}}"

    fun group(groupId: String) = "group/$groupId"
    fun event(eventId: String) = "event/$eventId"
    fun groupAvailability(groupId: String) = "group/$groupId/availability"
    fun user(uid: String) = "user/$uid"
    fun editEvent(eventId: String) = "edit_event/$eventId"
    fun chat(key: ChatKey) = when (key) {
        is ChatKey.Group -> "chat/${ChatViewModel.KIND_GROUP}/${key.groupId}"
        is ChatKey.Direct -> "chat/${ChatViewModel.KIND_DIRECT}/${key.otherUid}"
    }
    /** [groupId] preselects that group in the form; null = personal event. */
    fun addEvent(groupId: String? = null) =
        if (groupId == null) "add_event" else "add_event?${AddEventViewModel.ARG_GROUP_ID}=$groupId"
}

/**
 * The app's navigation graph. Starts at the Log In Menu (a project requirement),
 * or straight at Home if Firebase still has a signed-in user from last time.
 * NavController keeps its back stack across rotation and process death on its own.
 */
@Composable
fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    val authRepository = remember { AuthRepository() }
    val startDestination = remember {
        if (authRepository.currentUser != null) Routes.HOME else Routes.LOGIN_MENU
    }
    // A Google sign-up the app was closed in the middle of: signed in, but no username yet.
    // (Network trouble counts as "has one": Home copes, and the next launch checks again.)
    LaunchedEffect(Unit) {
        if (authRepository.currentUser != null && authRepository.usesGoogle &&
            runCatching { !authRepository.hasProfile() }.getOrDefault(false)
        ) {
            navController.navigate(Routes.CHOOSE_USERNAME) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
    ) {
        composable(Routes.LOGIN_MENU) {
            val (googleState, onGoogleClick) = googleSignIn(navController)
            LoginMenuScreen(
                onLogInClick = { navController.navigate(Routes.LOGIN) },
                onSignUpClick = { navController.navigate(Routes.SIGN_UP) },
                googleState = googleState,
                onGoogleClick = onGoogleClick
            )
        }

        composable(Routes.LOGIN) {
            val viewModel: LoginViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            // Leave for Home only once Firebase confirms the sign-in.
            LaunchedEffect(uiState.isSignedIn) {
                if (uiState.isSignedIn) navController.goToHomeClearingAuth()
            }
            val (googleState, onGoogleClick) = googleSignIn(navController)
            LoginScreen(
                uiState = uiState,
                googleState = googleState,
                onGoogleClick = onGoogleClick,
                onLogInClick = viewModel::logIn,
                onForgotPasswordClick = viewModel::sendPasswordReset,
                // Swap Log In for Sign Up instead of stacking them, so Back
                // always returns to the Log In Menu rather than bouncing between the two.
                onSignUpClick = {
                    navController.navigate(Routes.SIGN_UP) {
                        popUpTo(Routes.LOGIN) { inclusive = true }
                    }
                },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(Routes.SIGN_UP) {
            val viewModel: SignUpViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.isSignedIn) {
                if (uiState.isSignedIn) navController.goToHomeClearingAuth()
            }
            val (googleState, onGoogleClick) = googleSignIn(navController)
            SignUpScreen(
                uiState = uiState,
                googleState = googleState,
                onGoogleClick = onGoogleClick,
                onSignUpClick = viewModel::signUp,
                onLogInClick = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.SIGN_UP) { inclusive = true }
                    }
                },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(Routes.CHOOSE_USERNAME) {
            val viewModel: ChooseUsernameViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.isDone, uiState.isCancelled) {
                when {
                    uiState.isDone -> navController.goToHomeClearingAuth()
                    uiState.isCancelled -> navController.navigate(Routes.LOGIN_MENU) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                }
            }
            ChooseUsernameScreen(
                uiState = uiState,
                suggestion = viewModel.suggestion,
                onContinueClick = viewModel::submit,
                onCancelClick = viewModel::cancel
            )
        }

        composable(Routes.HOME) {
            val viewModel: HomeViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            HomeScreen(
                uiState = uiState,
                onEventClick = { navController.navigate(Routes.event(it.id)) }
            )
        }

        composable(Routes.AVAILABILITY) {
            val viewModel: AvailabilityViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            AvailabilityScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onNewBlockClick = viewModel::newBlock,
                onBlockClick = viewModel::edit,
                onSave = viewModel::save,
                onDelete = viewModel::delete,
                onDismissEditor = viewModel::dismissEditor
            )
        }

        composable(Routes.GROUP_AVAILABILITY) {
            val viewModel: GroupAvailabilityViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            GroupAvailabilityScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onShowDate = viewModel::showDate,
                onEditMineClick = { navController.navigate(Routes.AVAILABILITY) }
            )
        }

        composable(Routes.NOTIFICATIONS) {
            val viewModel: NotificationsViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            NotificationsScreen(
                uiState = uiState,
                onAcceptFriend = viewModel::acceptFriend,
                onDeclineFriend = viewModel::declineFriend,
                onJoinGroup = viewModel::joinGroup,
                onDeclineInvite = viewModel::declineInvite,
                onApproveInvite = viewModel::approveInvite,
                onRejectInvite = viewModel::rejectInvite,
                onMessageShown = viewModel::onMessageShown,
                onUserClick = { navController.navigate(Routes.user(it.uid)) }
            )
        }

        composable(Routes.PROFILE) {
            val viewModel: ProfileViewModel = viewModel()
            // Deleting a Google account opens Google's account picker over the Activity.
            val activityContext = LocalActivity.current ?: LocalContext.current
            val uiState by viewModel.uiState.collectAsState()
            ProfileScreen(
                uiState = uiState,
                onAddEventClick = { navController.navigate(Routes.addEvent()) },
                onLogOutClick = {
                    viewModel.logOut()
                    // Clear the whole back stack so Back can't return to signed-in screens.
                    navController.navigate(Routes.LOGIN_MENU) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                },
                onEventClick = { navController.navigate(Routes.event(it.id)) },
                onFriendsClick = { navController.navigate(Routes.FRIENDS) },
                onCalendarClick = { navController.navigate(Routes.CALENDAR) },
                onChangeUsernameClick = viewModel::editUsername,
                onSaveUsername = viewModel::changeUsername,
                onDismissUsername = viewModel::dismissUsernameEditor,
                onEditProfileClick = { navController.navigate(Routes.EDIT_PROFILE) },
                onAppSettingsClick = { navController.navigate(Routes.SETTINGS) },
                onDeleteAccountClick = viewModel::confirmDeleteAccount,
                onConfirmDeleteAccount = viewModel::deleteAccount,
                onConfirmDeleteWithGoogle = { viewModel.deleteAccountWithGoogle(activityContext) },
                onDismissDeleteAccount = viewModel::dismissDeleteAccount
            )
            // The account is gone (and signed out): back to the start, with no way back.
            LaunchedEffect(uiState.isAccountDeleted) {
                if (uiState.isAccountDeleted) {
                    navController.navigate(Routes.LOGIN_MENU) {
                        popUpTo(navController.graph.id) { inclusive = true }
                    }
                }
            }
        }

        composable(Routes.SETTINGS) {
            val viewModel: SettingsViewModel = viewModel()
            val settings by viewModel.settings.collectAsState()
            SettingsScreen(
                settings = settings ?: UserSettings(),
                onBackClick = { navController.popBackStack() },
                onThemeChange = viewModel::setTheme,
                onWeekStartChange = viewModel::setWeekStart,
                onHomeEventsChange = viewModel::setHomeEvents,
                onReset = viewModel::reset
            )
        }
        composable(Routes.EDIT_PROFILE) {
            val viewModel: EditProfileViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.isSaved) {
                if (uiState.isSaved) navController.popBackStack()
            }
            EditProfileScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onPhotoPicked = viewModel::uploadPhoto,
                onRemovePhoto = viewModel::removePhoto,
                onSave = viewModel::save,
                onMessageShown = viewModel::messageShown
            )
        }

        composable(Routes.FRIENDS) {
            val viewModel: FriendsViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            FriendsScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onFindFriendsClick = { navController.navigateToTab(TopLevelTab.SEARCH) },
                onFriendClick = { navController.navigate(Routes.user(it.uid)) }
            )
        }

        composable(Routes.CALENDAR) {
            val viewModel: CalendarViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            CalendarScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onSelectDate = viewModel::selectDate,
                onShowMonth = viewModel::showMonth,
                onTodayClick = viewModel::goToToday,
                onShowMineChange = viewModel::setShowMine,
                onShowSharedChange = viewModel::setShowShared,
                onCategoriesClick = { navController.navigate(Routes.CATEGORIES) },
                onAvailabilityClick = { navController.navigate(Routes.AVAILABILITY) },
                onAddEventClick = { navController.navigate(Routes.addEvent()) },
                onEventClick = { navController.navigate(Routes.event(it.id)) }
            )
        }

        composable(Routes.CATEGORIES) {
            val viewModel: CategoriesViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            CategoriesScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onNewCategoryClick = viewModel::newCategory,
                onCategoryClick = viewModel::edit,
                onSave = viewModel::save,
                onDelete = viewModel::delete,
                onDismissEditor = viewModel::dismissEditor
            )
        }

        composable(
            Routes.ADD_EVENT,
            arguments = listOf(
                navArgument(AddEventViewModel.ARG_GROUP_ID) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) {
            val viewModel: AddEventViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            // Back to where we came from once saved; that screen's live listener already shows it.
            LaunchedEffect(uiState.isSaved) {
                if (uiState.isSaved) navController.popBackStack()
            }
            AddEventScreen(
                uiState = uiState,
                onSaveClick = viewModel::save,
                onCancelClick = { navController.popBackStack() },
                onGroupChange = viewModel::watchGroup,
                onSeeAvailabilityClick = { navController.navigate(Routes.groupAvailability(it)) }
            )
        }

        // The same form, filled in with an existing event (organizer only).
        composable(Routes.EDIT_EVENT) {
            val viewModel: AddEventViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.isSaved) {
                if (uiState.isSaved) navController.popBackStack()
            }
            AddEventScreen(
                uiState = uiState,
                onSaveClick = viewModel::save,
                onCancelClick = { navController.popBackStack() },
                onGroupChange = viewModel::watchGroup,
                onSeeAvailabilityClick = { navController.navigate(Routes.groupAvailability(it)) }
            )
        }

        composable(Routes.MESSAGES) {
            val viewModel: MessagesViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            MessagesScreen(
                uiState = uiState,
                onChatClick = { navController.navigate(Routes.chat(it)) },
                onRequestsClick = { navController.navigate(Routes.MESSAGE_REQUESTS) },
                onNewMessageTo = { navController.navigate(Routes.chat(ChatKey.Direct(it.uid))) }
            )
        }

        composable(Routes.MESSAGE_REQUESTS) {
            val viewModel: MessagesViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            MessageRequestsScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onRequestClick = { navController.navigate(Routes.chat(ChatKey.Direct(it.from.uid))) }
            )
        }

        composable(Routes.CHAT) {
            val viewModel: ChatViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.isClosed) {
                if (uiState.isClosed) navController.popBackStack()
            }
            ChatScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onTitleClick = {
                    when (val key = viewModel.key) {
                        is ChatKey.Group -> navController.navigate(Routes.group(key.groupId))
                        is ChatKey.Direct -> navController.navigate(Routes.user(key.otherUid))
                    }
                },
                onSend = viewModel::send,
                onAcceptRequest = viewModel::acceptRequest,
                onDeleteRequest = viewModel::deleteRequest,
                onMessageShown = viewModel::messageShown,
                onSendMedia = viewModel::sendPhoto,
                onStartVoice = viewModel::startRecording,
                onStopVoice = viewModel::stopRecording
            )
        }

        composable(Routes.USER) {
            val viewModel: UserProfileViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            UserProfileScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onAddFriendClick = viewModel::addFriend,
                onAcceptFriendClick = viewModel::acceptFriend,
                onRemoveFriendClick = viewModel::removeFriend,
                onMessageClick = { navController.navigate(Routes.chat(ChatKey.Direct(uiState.uid))) },
                onGroupClick = { navController.navigate(Routes.group(it)) },
                onUserClick = { navController.navigate(Routes.user(it.uid)) }
            )
        }

        composable(Routes.GROUPS) {
            val viewModel: GroupsViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            GroupsScreen(
                uiState = uiState,
                onGroupClick = { navController.navigate(Routes.group(it.id)) },
                // The group page lists members, so both open it.
                onMembersClick = { navController.navigate(Routes.group(it.id)) },
                onNewGroupClick = viewModel::openCreateDialog,
                onCreateGroup = viewModel::createGroup,
                onDismissCreateDialog = viewModel::dismissCreateDialog,
                onCreateNameChange = viewModel::createNameChanged,
                onCreatedMessageShown = viewModel::onCreatedMessageShown
            )
        }

        composable(Routes.SEARCH) {
            val viewModel: SearchViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            SearchScreen(
                uiState = uiState,
                onQueryChange = viewModel::onQueryChange,
                onAddFriend = viewModel::addFriend,
                onAcceptRequest = viewModel::acceptRequestFrom,
                onDeclineRequest = viewModel::declineRequest,
                onCancelRequest = viewModel::cancelRequest,
                onActionErrorShown = viewModel::onActionErrorShown,
                onUserClick = { navController.navigate(Routes.user(it.uid)) }
            )
        }

        composable(Routes.GROUP) {
            val viewModel: GroupDetailViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.hasLeft) {
                if (uiState.hasLeft) navController.popBackStack()
            }
            GroupDetailScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onNewEventClick = { navController.navigate(Routes.addEvent(viewModel.groupId)) },
                onEventClick = { navController.navigate(Routes.event(it.id)) },
                onAvailabilityClick = { navController.navigate(Routes.groupAvailability(viewModel.groupId)) },
                onChatClick = { navController.navigate(Routes.chat(ChatKey.Group(viewModel.groupId))) },
                onMemberClick = { navController.navigate(Routes.user(it)) },
                onInviteFriendsClick = viewModel::openInviteDialog,
                onInviteFriend = viewModel::inviteFriend,
                onDismissInviteDialog = viewModel::dismissInviteDialog,
                onSettingsClick = viewModel::openSettings,
                onRequireAdminApprovalChange = viewModel::setRequireAdminApproval,
                onDismissSettings = viewModel::dismissSettings,
                onMessageShown = viewModel::onMessageShown,
                manage = GroupManagement(
                    onRename = viewModel::rename,
                    onLeave = viewModel::leave,
                    onRemoveMember = viewModel::removeMember,
                    onSetAdmin = viewModel::setAdmin,
                    onTransferOwnership = viewModel::transferOwnership,
                    onDeleteGroup = viewModel::deleteGroup,
                )
            )
        }

        composable(Routes.EVENT) {
            val viewModel: EventDetailsViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsState()
            LaunchedEffect(uiState.isDeleted) {
                if (uiState.isDeleted) navController.popBackStack()
            }
            EventDetailsScreen(
                uiState = uiState,
                onBackClick = { navController.popBackStack() },
                onJoinClick = viewModel::join,
                onLeaveClick = viewModel::leave,
                onDeleteClick = viewModel::delete,
                onUploadMedia = viewModel::upload,
                onDeleteMedia = viewModel::deleteMedia,
                onMediaMessageShown = viewModel::mediaMessageShown,
                onEditClick = { uiState.event?.let { navController.navigate(Routes.editEvent(it.id)) } }
            )
        }
    }
}

/**
 * The "Continue with Google" button's state and click handler for one auth screen. When the
 * sign-in finishes, a returning account goes Home and a new one goes on to pick a username,
 * either way with the auth screens cleared so Back can't return to them.
 */
@Composable
private fun googleSignIn(navController: NavHostController): Pair<GoogleSignInUiState, () -> Unit> {
    val viewModel: GoogleSignInViewModel = viewModel()
    val state by viewModel.uiState.collectAsState()
    // Google's account picker opens over the Activity.
    val activityContext = LocalActivity.current ?: LocalContext.current
    LaunchedEffect(state.result) {
        when (state.result) {
            GoogleSignInResult.SIGNED_IN -> navController.goToHomeClearingAuth()
            GoogleSignInResult.NEEDS_USERNAME -> navController.navigate(Routes.CHOOSE_USERNAME) {
                popUpTo(navController.graph.id) { inclusive = true }
            }
            null -> Unit
        }
    }
    return state to { viewModel.signIn(activityContext) }
}

/** After logging in, Home becomes the root so Back exits the app instead of returning to login. */
private fun NavHostController.goToHomeClearingAuth() {
    navigate(Routes.HOME) {
        popUpTo(graph.id) { inclusive = true }
    }
}

/**
 * Standard bottom-bar navigation: one copy of each tab, tab state saved/restored
 * when switching, and Back from any tab returns to Home.
 * Tabs whose screens aren't built yet are ignored instead of crashing.
 */
fun NavHostController.navigateToTab(tab: TopLevelTab) {
    if (graph.findNode(tab.route) == null) return
    navigate(tab.route) {
        // Home (not the graph's start, the Log In Menu) is the root once logged in.
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
