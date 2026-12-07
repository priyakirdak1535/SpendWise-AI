package com.spendwise.ai

import android.content.ActivityNotFoundException
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.spendwise.ai.ui.AppViewModel
import com.spendwise.ai.ui.analytics.AnalyticsScreen
import com.spendwise.ai.ui.assistant.AssistantScreen
import com.spendwise.ai.ui.auth.AuthScreen
import com.spendwise.ai.ui.budget.BudgetScreen
import com.spendwise.ai.ui.calendar.CalendarScreen
import com.spendwise.ai.ui.home.HomeScreen
import com.spendwise.ai.ui.more.MoreScreen
import com.spendwise.ai.ui.privacy.PrivacyActions
import com.spendwise.ai.ui.privacy.PrivacyPolicyScreen
import com.spendwise.ai.ui.privacy.PrivacyScreen
import com.spendwise.ai.ui.privacy.SecurityInfoScreen
import com.spendwise.ai.ui.reports.ReportsScreen
import com.spendwise.ai.ui.theme.SW
import com.spendwise.ai.ui.transactions.TransactionsScreen

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Home("home", "Home", Icons.Filled.Home),
    Calendar("calendar", "Calendar", Icons.Filled.DateRange),
    Transactions("transactions", "Transactions", Icons.AutoMirrored.Filled.List),
    Analytics("analytics", "Analytics", Icons.Filled.Star),
    More("more", "More", Icons.Filled.Menu),
}

private const val BUDGET = "budget"
private const val ASSISTANT = "assistant"
private const val PRIVACY = "privacy"
private const val POLICY = "policy"
private const val SECURITY = "security"
private const val REPORTS = "reports"
private const val AUTH = "auth"

private fun titleFor(route: String?): String = when (route) {
    Tab.Home.route -> "SpendWise AI"
    Tab.Calendar.route -> "Spending Calendar"
    Tab.Transactions.route -> "Transactions"
    Tab.Analytics.route -> "Analytics"
    Tab.More.route -> "More"
    BUDGET -> "Budget Planner"
    ASSISTANT -> "AI Advisor"
    REPORTS -> "Reports & PDF Export"
    AUTH -> "Account & Cloud Sync"
    PRIVACY -> "Privacy & Security"
    POLICY -> "Privacy Policy"
    SECURITY -> "Security Information"
    else -> "SpendWise AI"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpendWiseApp(vm: AppViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val chat by vm.chat.collectAsStateWithLifecycle()
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val context = LocalContext.current
    val isTab = Tab.values().any { it.route == route }

    // Coming back from Android settings: re-check whether notification access was granted.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshPermission() }

    fun navigateTab(tabRoute: String) {
        nav.navigate(tabRoute) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val actions = PrivacyActions(
        enableMonitoring = vm::enableMonitoring,
        disableMonitoring = vm::disableMonitoring,
        openAndroidSettings = {
            try { context.startActivity(vm.settingsIntent()) } catch (_: ActivityNotFoundException) { /* no settings screen available on this device */ }
        },
        saveConsents = vm::saveConsents,
        setIncludeSample = vm::setIncludeSample,
        clearTransactions = vm::clearTransactions,
        deleteEverything = vm::deleteEverything,
        openPolicy = { nav.navigate(POLICY) },
        openSecurity = { nav.navigate(SECURITY) },
        openAuth = { nav.navigate(AUTH) },
    )

    Scaffold(
        containerColor = SW.Background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        titleFor(route),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = SW.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    if (!isTab) {
                        IconButton(onClick = { nav.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = SW.Text)
                        }
                    }
                },
                actions = {
                    if (isTab) {
                        IconButton(onClick = { nav.navigate(AUTH) }) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(SW.Lavender),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = "Account & Cloud Sync", tint = SW.Violet, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = { nav.navigate(PRIVACY) }) {
                            Box(
                                Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(SW.MintSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = "Privacy and security", tint = SW.Emerald, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SW.Background,
                    titleContentColor = SW.Text,
                    navigationIconContentColor = SW.Text,
                ),
            )
        },
        bottomBar = {
            if (isTab) {
                NavigationBar(
                    containerColor = SW.Card,
                    tonalElevation = 0.dp,
                    modifier = Modifier.border(1.dp, SW.OutlineSoft, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)),
                ) {
                    Tab.values().forEach { tab ->
                        val selected = route == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTab(tab.route) },
                            icon = { Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(21.dp)) },
                            label = {
                                Text(
                                    tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SW.Emerald,
                                selectedTextColor = SW.Emerald,
                                indicatorColor = SW.MintSoft,
                                unselectedIconColor = SW.Muted,
                                unselectedTextColor = SW.Muted,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        val m = Modifier.padding(padding)
        NavHost(
            navController = nav,
            startDestination = Tab.Home.route,
            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(220)) { it / 16 } },
            exitTransition = { fadeOut(tween(180)) },
            popEnterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(220)) { -it / 16 } },
            popExitTransition = { fadeOut(tween(180)) + slideOutHorizontally(tween(180)) { it / 16 } },
        ) {
            composable(Tab.Home.route) {
                HomeScreen(
                    s = state,
                    onSeeAllTransactions = { navigateTab(Tab.Transactions.route) },
                    onOpenAssistant = { nav.navigate(ASSISTANT) },
                    onOpenCalendar = { navigateTab(Tab.Calendar.route) },
                    onOpenBudget = { nav.navigate(BUDGET) },
                    onOpenReports = { nav.navigate(REPORTS) },
                    modifier = m,
                )
            }
            composable(Tab.Calendar.route) {
                CalendarScreen(state, modifier = m)
            }
            composable(Tab.Transactions.route) {
                TransactionsScreen(state, onAdd = { vm.addManual(it) }, modifier = m)
            }
            composable(Tab.Analytics.route) {
                AnalyticsScreen(state, onOpenReports = { nav.navigate(REPORTS) }, modifier = m)
            }
            composable(Tab.More.route) {
                MoreScreen(
                    s = state,
                    onOpenBudget = { nav.navigate(BUDGET) },
                    onOpenAssistant = { nav.navigate(ASSISTANT) },
                    onOpenReports = { nav.navigate(REPORTS) },
                    onOpenPrivacy = { nav.navigate(PRIVACY) },
                    onOpenAuth = { nav.navigate(AUTH) },
                    onOpenSecurity = { nav.navigate(SECURITY) },
                    onOpenPolicy = { nav.navigate(POLICY) },
                    modifier = m,
                )
            }
            composable(BUDGET) { BudgetScreen(state, onSave = { vm.saveProfile(it) }, modifier = m) }
            composable(ASSISTANT) { AssistantScreen(chat, state.enoughData, onAsk = vm::ask, modifier = m) }
            composable(REPORTS) { ReportsScreen(state, modifier = m) }
            composable(AUTH) { AuthScreen(state, vm.apiClient, onStatusChanged = { vm.refreshPermission() }, modifier = m) }
            composable(PRIVACY) { PrivacyScreen(state, actions, modifier = m) }
            composable(POLICY) { PrivacyPolicyScreen(modifier = m) }
            composable(SECURITY) { SecurityInfoScreen(state.security, modifier = m) }
        }
    }
}
