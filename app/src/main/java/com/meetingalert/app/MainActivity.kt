package com.meetingalert.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.meetingalert.app.notifications.AlertNotificationManager
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.meetingalert.app.BuildConfig
import com.meetingalert.app.core.designsystem.LoadingStateView
import com.meetingalert.app.core.designsystem.MeetingAlertTheme
import com.meetingalert.app.core.navigation.DeepLinkValidator
import com.meetingalert.app.core.navigation.NavRoute
import com.meetingalert.app.data.session.SessionLifecycleCoordinator
import com.meetingalert.app.domain.repository.AuthRepository
import com.meetingalert.app.domain.repository.MentionEventRepository
import com.meetingalert.app.domain.repository.PreferencesRepository
import com.meetingalert.app.presentation.alerts.AlertsScreen
import com.meetingalert.app.presentation.auth.ForgotPasswordScreen
import com.meetingalert.app.presentation.auth.RegisterScreen
import com.meetingalert.app.presentation.auth.SignInScreen
import com.meetingalert.app.presentation.dashboard.DashboardScreen
import com.meetingalert.app.presentation.history.HistoryScreen
import com.meetingalert.app.presentation.history.SessionDetailScreen
import com.meetingalert.app.presentation.keywords.KeywordsScreen
import com.meetingalert.app.presentation.meetingprofiles.MeetingProfilesScreen
import com.meetingalert.app.presentation.onboarding.OnboardingScreen
import com.meetingalert.app.presentation.profile.UserProfileScreen
import com.meetingalert.app.presentation.settings.NotificationSettingsScreen
import com.meetingalert.app.presentation.settings.SettingsScreen
import com.meetingalert.app.presentation.simulator.SimulatorScreen
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class MainAppState(
    val isReady: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val isAuthenticated: Boolean = false,
    val unacknowledgedAlerts: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MainViewModel @Inject constructor(
    authRepository: AuthRepository,
    preferencesRepository: PreferencesRepository,
    eventRepository: MentionEventRepository,
    private val sessionLifecycleCoordinator: SessionLifecycleCoordinator
) : ViewModel() {

    private val unackFlow = authRepository.currentUser
        .onEach { user ->
            if (user != null) {
                sessionLifecycleCoordinator.onAuthenticatedSessionActive(user)
            }
        }
        .flatMapLatest { user ->
            if (user == null) flowOf(0) else eventRepository.observeUnacknowledgedCount(user.userId)
        }

    val appState: StateFlow<MainAppState> = combine(
        preferencesRepository.onboardingCompleted,
        authRepository.currentUser,
        unackFlow
    ) { onboardingDone, user, unack ->
        MainAppState(
            isReady = true,
            onboardingCompleted = onboardingDone,
            isAuthenticated = user != null,
            unacknowledgedAlerts = unack
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MainAppState())
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val pendingDeepLinkEventId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractDeepLink(intent)
        setContent {
            MeetingAlertRoot(
                deepLinkEventId = pendingDeepLinkEventId.value,
                onDeepLinkConsumed = { pendingDeepLinkEventId.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        val rawEventId = intent?.getStringExtra(AlertNotificationManager.EXTRA_EVENT_ID)
        val validEventId = DeepLinkValidator.sanitizeEventId(rawEventId)
        if (validEventId != null) {
            pendingDeepLinkEventId.value = validEventId
        }
    }
}

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector
)

private val bottomTabs = listOf(
    BottomTab(NavRoute.Dashboard.route, "Home", Icons.Outlined.Home),
    BottomTab(NavRoute.MeetingProfiles.route, "Profiles", Icons.Outlined.FolderSpecial),
    BottomTab(NavRoute.Alerts.route, "Alerts", Icons.Outlined.Notifications),
    BottomTab(NavRoute.History.route, "History", Icons.Outlined.History),
    BottomTab(NavRoute.Settings.route, "Settings", Icons.Outlined.Settings)
)

@Composable
private fun MeetingAlertRoot(
    deepLinkEventId: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    viewModel: MainViewModel = hiltViewModel()
) {
    val state by viewModel.appState.collectAsStateWithLifecycle()
    val activity = LocalActivity.current as? ComponentActivity
    DisposableEffect(activity) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        onDispose {}
    }

    MeetingAlertTheme {
        if (!state.isReady) {
            LoadingStateView()
            return@MeetingAlertTheme
        }

        val navController = rememberNavController()
        val startDestination = when {
            !state.onboardingCompleted -> NavRoute.Onboarding.route
            !state.isAuthenticated -> NavRoute.Auth.route
            else -> NavRoute.Dashboard.route
        }

        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination

        fun navigateToTab(route: String) {
            if (route == NavRoute.Dashboard.route) {
                val popped = navController.popBackStack(NavRoute.Dashboard.route, inclusive = false)
                if (!popped) {
                    navController.navigate(NavRoute.Dashboard.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                        }
                        launchSingleTop = true
                    }
                }
            } else {
                navController.navigate(route) {
                    popUpTo(NavRoute.Dashboard.route) {
                        saveState = true
                        inclusive = false
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }

        LaunchedEffect(deepLinkEventId, state.isReady, state.onboardingCompleted, state.isAuthenticated) {
            if (deepLinkEventId != null && state.isReady && state.onboardingCompleted && state.isAuthenticated) {
                if (currentDestination?.route != NavRoute.Alerts.route) {
                    navigateToTab(NavRoute.Alerts.route)
                }
            }
        }
        val showBottomBar = bottomTabs.any { tab ->
            currentDestination?.hierarchy?.any { it.route == tab.route } == true
        }

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showBottomBar) {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            bottomTabs.forEach { tab ->
                                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(tab.route) },
                                    icon = {
                                        if (tab.route == NavRoute.Alerts.route && state.unacknowledgedAlerts > 0) {
                                            BadgedBox(badge = { Badge { Text("${state.unacknowledgedAlerts}") } }) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = startDestination,
                modifier = Modifier.padding(innerPadding)
            ) {
                composable(NavRoute.Onboarding.route) {
                    OnboardingScreen(
                        onFinished = {
                            navController.navigate(NavRoute.Auth.route) {
                                popUpTo(NavRoute.Onboarding.route) { inclusive = true }
                            }
                        }
                    )
                }
                composable(NavRoute.Auth.route) {
                    SignInScreen(
                        onAuthenticated = {
                            navController.navigate(NavRoute.Dashboard.route) {
                                popUpTo(NavRoute.Auth.route) { inclusive = true }
                            }
                        },
                        onNavigateToRegister = {
                            navController.navigate(NavRoute.Register.route) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateToForgotPassword = {
                            navController.navigate(NavRoute.ForgotPassword.route) {
                                launchSingleTop = true
                            }
                        }
                    )
                }
                composable(NavRoute.Register.route) {
                    RegisterScreen(
                        onAuthenticated = {
                            navController.navigate(NavRoute.Dashboard.route) {
                                popUpTo(NavRoute.Auth.route) { inclusive = true }
                            }
                        },
                        onBackToSignIn = {
                            navController.popBackStack()
                        }
                    )
                }
                composable(NavRoute.ForgotPassword.route) {
                    ForgotPasswordScreen(
                        onBackToSignIn = {
                            navController.popBackStack()
                        }
                    )
                }
                composable(NavRoute.Dashboard.route) {
                    DashboardScreen(
                        onOpenProfile = { navController.navigate(NavRoute.UserProfile.route) },
                        onOpenMeetingProfiles = { navigateToTab(NavRoute.MeetingProfiles.route) },
                        onOpenAlerts = { navigateToTab(NavRoute.Alerts.route) },
                        onOpenNotificationSettings = { navController.navigate(NavRoute.NotificationSettings.route) },
                        onOpenSimulator = { navController.navigate(NavRoute.Simulator.route) }
                    )
                }
                composable(NavRoute.MeetingProfiles.route) {
                    MeetingProfilesScreen(
                        onBack = { navigateToTab(NavRoute.Dashboard.route) },
                        onOpenKeywords = { profileId ->
                            navController.navigate(NavRoute.Keywords.createRoute(profileId))
                        }
                    )
                }
                composable(
                    route = NavRoute.Keywords.route,
                    arguments = listOf(navArgument("profileId") { type = NavType.StringType })
                ) {
                    KeywordsScreen(onBack = { navController.popBackStack() })
                }
                composable(NavRoute.Alerts.route) {
                    AlertsScreen(
                        onBack = { navigateToTab(NavRoute.Dashboard.route) },
                        deepLinkEventId = deepLinkEventId,
                        onDeepLinkConsumed = onDeepLinkConsumed
                    )
                }
                composable(NavRoute.History.route) {
                    HistoryScreen(
                        onBack = { navigateToTab(NavRoute.Dashboard.route) },
                        onOpenSession = { sessionId ->
                            navController.navigate(NavRoute.SessionDetail.createRoute(sessionId))
                        }
                    )
                }
                composable(
                    route = NavRoute.SessionDetail.route,
                    arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
                ) {
                    SessionDetailScreen(onBack = { navController.popBackStack() })
                }
                composable(NavRoute.UserProfile.route) {
                    UserProfileScreen(onBack = { navController.popBackStack() })
                }
                composable(NavRoute.NotificationSettings.route) {
                    NotificationSettingsScreen(onBack = { navController.popBackStack() })
                }
                composable(NavRoute.Settings.route) {
                    SettingsScreen(
                        onBack = { navigateToTab(NavRoute.Dashboard.route) },
                        onOpenProfile = { navController.navigate(NavRoute.UserProfile.route) },
                        onOpenNotificationSettings = { navController.navigate(NavRoute.NotificationSettings.route) },
                        onSignedOut = {
                            navController.navigate(NavRoute.Auth.route) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    )
                }
                if (BuildConfig.DEBUG) {
                    composable(NavRoute.Simulator.route) {
                        SimulatorScreen(onBack = { navController.popBackStack() })
                    }
                }
            }
        }
    }
}
