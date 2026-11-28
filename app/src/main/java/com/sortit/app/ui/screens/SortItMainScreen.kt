@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.util.UUID
import com.sortit.app.data.local.SessionManager
import com.sortit.app.model.UserRole
import com.sortit.app.model.WasteCategory
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItPrimaryLight
import com.sortit.app.ui.theme.SortItSecondary

sealed class SortItNavTab(
    val route: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    object Home : SortItNavTab("tab_home", "Home", Icons.Filled.Home, Icons.Outlined.Home)
    object Scan : SortItNavTab("tab_scan", "AI Scan", Icons.Filled.CameraAlt, Icons.Outlined.PhotoCamera)
    object WorkerOps : SortItNavTab("tab_worker_ops", "Shift Ops", Icons.Filled.CleaningServices, Icons.Outlined.CleaningServices)
    object AdminCenter : SortItNavTab("tab_admin_center", "Overview", Icons.Filled.AdminPanelSettings, Icons.Outlined.AdminPanelSettings)
    object Bins : SortItNavTab("tab_bins", "Campus Bins", Icons.Filled.Place, Icons.Outlined.Place)
    object Guide : SortItNavTab("tab_guide", "Guide", Icons.Filled.MenuBook, Icons.Outlined.MenuBook)
    object History : SortItNavTab("tab_history", "History", Icons.Filled.History, Icons.Outlined.History)
}

/**
 * Top-Level App Container with Material 3 NavigationBar, Scaffold & Dynamic RBAC Roles
 * Top-level scaffold managing navigation bars and role-aware routing.
 */
@Composable
fun SortItMainScreen() {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()
    val isLoggedIn by sessionManager.isLoggedIn.collectAsState()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    var selectedGuideCategory by remember { mutableStateOf<WasteCategory?>(null) }
    val firestore = remember { FirebaseFirestore.getInstance() }
    var unreadNotifications by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var showNotificationsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(currentSession.userId, currentSession.role, isLoggedIn) {
        if (!isLoggedIn) return@LaunchedEffect
        val targetIds = mutableListOf(currentSession.userId)
        if (currentSession.role == UserRole.ADMIN) {
            targetIds.add("admin")
        } else if (currentSession.role == UserRole.WORKER) {
            targetIds.add("worker")
        }

        firestore.collection("notifications")
            .orderBy("timestamp", Query.Direction.DESCENDING)
            .limit(30)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val list = snapshot.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val uid = data["userId"] as? String ?: ""
                    val isRead = data["read"] as? Boolean ?: false
                    if (!isRead && targetIds.contains(uid)) {
                        data + mapOf("docId" to doc.id)
                    } else null
                }
                unreadNotifications = list
            }
    }

    // Dynamic Navigation Tabs based on RBAC Role
    val currentTabs = remember(currentSession.role) {
        when (currentSession.role) {
            UserRole.STUDENT -> listOf(
                SortItNavTab.Home,
                SortItNavTab.Scan,
                SortItNavTab.Bins,
                SortItNavTab.Guide,
                SortItNavTab.History
            )
            UserRole.WORKER -> listOf(
                SortItNavTab.WorkerOps,
                SortItNavTab.Bins,
                SortItNavTab.Guide,
                SortItNavTab.History
            )
            UserRole.ADMIN -> listOf(
                SortItNavTab.AdminCenter,
                SortItNavTab.Bins,
                SortItNavTab.Guide,
                SortItNavTab.History
            )
        }
    }

    val isTopLevelTab = isLoggedIn && currentTabs.any { it.route == currentRoute }

    Scaffold(
        topBar = {
            if (isTopLevelTab) {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Recycling,
                                contentDescription = null,
                                tint = SortItPrimary,
                                modifier = Modifier.size(28.dp)
                            )
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "SortIt",
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = SortItPrimary
                                    )
                                    Surface(
                                        color = SortItPrimary.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = when (currentSession.role) {
                                                UserRole.STUDENT -> "🎓 Student"
                                                UserRole.WORKER -> "👷 Worker"
                                                UserRole.ADMIN -> "🛡️ Admin"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SortItPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (currentSession.name.isNotBlank()) currentSession.name else "Campus Member",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = rememberRipple(bounded = false, radius = 22.dp)
                                ) { showNotificationsDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Campus Notifications & Queries",
                                tint = SortItPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            if (unreadNotifications.isNotEmpty()) {
                                val countText = if (unreadNotifications.size > 99) "99+" else unreadNotifications.size.toString()
                                Surface(
                                    shape = CircleShape,
                                    color = Color(0xFFDC2626),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = (-3).dp, y = 5.dp)
                                        .sizeIn(minWidth = 18.dp, minHeight = 18.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = countText,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            lineHeight = 10.sp,
                                            style = androidx.compose.ui.text.TextStyle(
                                                platformStyle = androidx.compose.ui.text.PlatformTextStyle(
                                                    includeFontPadding = false
                                                )
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        IconButton(onClick = { navController.navigate("profile") }) {
                            Icon(Icons.Outlined.AccountCircle, contentDescription = "User Profile", tint = SortItPrimary)
                        }
                        IconButton(onClick = { navController.navigate("settings") }) {
                            Icon(Icons.Outlined.Settings, contentDescription = "Settings")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            }
        },
        bottomBar = {
            if (isTopLevelTab) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp
                ) {
                    currentTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.title
                                )
                            },
                            label = {
                                Text(
                                    text = if (tab == SortItNavTab.Bins) "Bins" else tab.title,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = SortItPrimary,
                                selectedTextColor = SortItPrimary,
                                indicatorColor = SortItPrimary.copy(alpha = 0.15f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        val roleStartDestination = when (currentSession.role) {
            UserRole.STUDENT -> SortItNavTab.Home.route
            UserRole.WORKER -> SortItNavTab.WorkerOps.route
            UserRole.ADMIN -> SortItNavTab.AdminCenter.route
        }

        NavHost(
            navController = navController,
            startDestination = if (!isLoggedIn) "login" else roleStartDestination,
            modifier = Modifier.padding(innerPadding)
        ) {
            // Student Dashboard
            composable(SortItNavTab.Home.route) {
                HomeScreen(
                    onNavigateToScan = {
                        navController.navigate(SortItNavTab.Scan.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToGuide = { category ->
                        selectedGuideCategory = category
                        navController.navigate(SortItNavTab.Guide.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToLocator = {
                        navController.navigate(SortItNavTab.Bins.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToHistory = {
                        navController.navigate(SortItNavTab.History.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                        }
                    },
                    onNavigateToLeaderboard = {
                        navController.navigate("leaderboard")
                    },
                    onNavigateToQuiz = {
                        navController.navigate("quiz")
                    },
                    onNavigateToReport = {
                        navController.navigate("report")
                    },
                    onNavigateToTrack = {
                        navController.navigate("track")
                    },
                    onNavigateToCalculator = {
                        navController.navigate("calculator")
                    },
                    onNavigateToDrives = {
                        navController.navigate("drives")
                    }
                )
            }

            // Campus Worker Dashboard
            composable(SortItNavTab.WorkerOps.route) {
                WorkerDashboardScreen(
                    onNavigateToBins = {
                        navController.navigate(SortItNavTab.Bins.route)
                    },
                    onNavigateToGuide = {
                        navController.navigate(SortItNavTab.Guide.route)
                    },
                    onNavigateToProfile = {
                        navController.navigate("profile")
                    },
                    onNavigateToTrack = {
                        navController.navigate("track")
                    },
                    onNavigateToDrives = {
                        navController.navigate("drives")
                    },
                    onNavigateToCalculator = {
                        navController.navigate("calculator")
                    },
                    onNavigateToComplaintDetail = { complaintId ->
                        navController.navigate("detail/$complaintId")
                    }
                )
            }

            // Campus Admin Dashboard
            composable(SortItNavTab.AdminCenter.route) {
                AdminDashboardScreen(
                    navController = navController,
                    onNavigateToBins = {
                        navController.navigate(SortItNavTab.Bins.route)
                    },
                    onNavigateToGuide = {
                        navController.navigate(SortItNavTab.Guide.route)
                    },
                    onNavigateToProfile = {
                        navController.navigate("profile")
                    },
                    onNavigateToTrack = {
                        navController.navigate("track")
                    },
                    onNavigateToLeaderboard = {
                        navController.navigate("leaderboard")
                    },
                    onNavigateToDrives = {
                        navController.navigate("drives")
                    },
                    onNavigateToCalculator = {
                        navController.navigate("calculator")
                    },
                    onNavigateToAnalytics = {
                        navController.navigate("admin_analytics")
                    }
                )
            }

            // Shared Feature Screens
            composable(SortItNavTab.Scan.route) {
                WasteClassifierScreen(
                    onNavigateToGuide = {
                        navController.navigate(SortItNavTab.Guide.route)
                    },
                    onNavigateBack = {
                        val homeRoute = when (currentSession.role) {
                            UserRole.STUDENT -> SortItNavTab.Home.route
                            UserRole.WORKER -> SortItNavTab.WorkerOps.route
                            UserRole.ADMIN -> SortItNavTab.AdminCenter.route
                        }
                        navController.navigate(homeRoute)
                    }
                )
            }

            composable(SortItNavTab.Bins.route) {
                CampusBinLocatorScreen()
            }

            composable(SortItNavTab.Guide.route) {
                WasteGuideScreen(
                    initialCategory = selectedGuideCategory
                )
            }

            composable(SortItNavTab.History.route) {
                HistoryScreen()
            }

            // Authentication & Account Routes
            composable("login") {
                LoginScreen(
                    onLoginSuccess = {
                        val homeRoute = when (currentSession.role) {
                            UserRole.STUDENT -> SortItNavTab.Home.route
                            UserRole.WORKER -> SortItNavTab.WorkerOps.route
                            UserRole.ADMIN -> SortItNavTab.AdminCenter.route
                        }
                        navController.navigate(homeRoute) {
                            popUpTo("login") { inclusive = true }
                        }
                    },
                    onNavigateToRegister = {
                        navController.navigate("register")
                    }
                )
            }

            composable("register") {
                RegisterScreen(
                    onRegisterSuccess = {
                        val homeRoute = when (currentSession.role) {
                            UserRole.STUDENT -> SortItNavTab.Home.route
                            UserRole.WORKER -> SortItNavTab.WorkerOps.route
                            UserRole.ADMIN -> SortItNavTab.AdminCenter.route
                        }
                        navController.navigate(homeRoute) {
                            popUpTo("register") { inclusive = true }
                        }
                    },
                    onNavigateToLogin = {
                        navController.popBackStack()
                    }
                )
            }

            composable("profile") {
                ProfileScreen(
                    navController = navController,
                    onNavigateToLogin = {
                        navController.navigate("login") {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onNavigateToPrivacy = {
                        navController.navigate("privacy_policy")
                    },
                    onNavigateToTerms = {
                        navController.navigate("terms_of_service")
                    },
                    onBack = {
                        navController.popBackStack()
                    }
                )
            }

            composable("settings") {
                SettingsScreen(
                    onNavigateToPrivacy = { navController.navigate("privacy_policy") },
                    onNavigateToTerms = { navController.navigate("terms_of_service") }
                )
            }

            composable("privacy_policy") {
                PrivacyPolicyScreen(onBack = { navController.popBackStack() })
            }

            composable("terms_of_service") {
                TermsOfServiceScreen(onBack = { navController.popBackStack() })
            }

            // Campus sustainability features and tools
            composable("leaderboard") {
                LeaderboardScreen(onBack = { navController.popBackStack() })
            }

            composable("quiz") {
                EcoQuizScreen(
                    onBack = { navController.popBackStack() },
                    onNavigateToLeaderboard = { navController.navigate("leaderboard") }
                )
            }

            composable("calculator") {
                EcoCalculatorScreen(onBack = { navController.popBackStack() })
            }

            composable("drives") {
                CampusDrivesScreen(onBack = { navController.popBackStack() })
            }

            composable("admin_analytics") {
                AdminAnalyticsScreen(onBack = { navController.popBackStack() })
            }

            composable("report") {
                ReportScreen(navController = navController)
            }

            composable("report_issue") {
                ReportScreen(navController = navController)
            }

            composable("track") {
                TrackScreen(navController = navController)
            }

            composable("track_issues") {
                TrackScreen(navController = navController)
            }

            composable("home") {
                val homeRoute = when (currentSession.role) {
                    UserRole.STUDENT -> SortItNavTab.Home.route
                    UserRole.WORKER -> SortItNavTab.WorkerOps.route
                    UserRole.ADMIN -> SortItNavTab.AdminCenter.route
                }
                navController.navigate(homeRoute)
            }

            composable(
                route = "detail/{complaintId}",
                arguments = listOf(androidx.navigation.navArgument("complaintId") { type = androidx.navigation.NavType.StringType })
            ) { backStackEntry ->
                val complaintId = backStackEntry.arguments?.getString("complaintId") ?: ""
                ComplaintDetailScreen(complaintId = complaintId, navController = navController)
            }
        }
    }

    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(20.dp))
                        Text("Inquiries & Alerts", fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                        if (unreadNotifications.isNotEmpty()) {
                            Surface(
                                color = Color(0xFFEF4444),
                                shape = CircleShape
                            ) {
                                Text(
                                    text = "${unreadNotifications.size}",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (unreadNotifications.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                unreadNotifications.forEach { notif ->
                                    val docId = notif["docId"] as? String ?: ""
                                    if (docId.isNotBlank()) {
                                        firestore.collection("notifications").document(docId).update("read", true)
                                    }
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Mark all read", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = SortItPrimary)
                        }
                    }
                }
            },
            text = {
                if (unreadNotifications.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "You're all caught up! No unread notifications or queries.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.Gray,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                    ) {
                        items(unreadNotifications, key = { it["docId"] as? String ?: UUID.randomUUID().toString() }) { notif ->
                            val docId = notif["docId"] as? String ?: ""
                            val title = notif["title"] as? String ?: "Notification"
                            val body = notif["body"] as? String ?: ""
                            val complaintId = notif["complaintId"] as? String ?: ""
                            val isQuestion = title.contains("Question", ignoreCase = true)

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = SortItPrimary.copy(alpha = 0.08f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (docId.isNotBlank()) {
                                            firestore.collection("notifications").document(docId).update("read", true)
                                        }
                                        if (complaintId.isNotBlank()) {
                                            showNotificationsDialog = false
                                            navController.navigate("detail/$complaintId")
                                        }
                                    }
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = if (isQuestion) Icons.Default.HelpOutline else Icons.Default.Info,
                                                contentDescription = null,
                                                tint = if (isQuestion) Color(0xFFF59E0B) else SortItPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                        }
                                        if (docId.isNotBlank()) {
                                            TextButton(
                                                onClick = {
                                                    firestore.collection("notifications").document(docId).update("read", true)
                                                },
                                                contentPadding = PaddingValues(0.dp)
                                            ) {
                                                Text("Mark Read", fontSize = 11.sp, color = SortItPrimary)
                                            }
                                        }
                                    }
                                    Text(
                                        text = body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (complaintId.isNotBlank()) {
                                        Button(
                                            onClick = {
                                                if (docId.isNotBlank()) {
                                                    firestore.collection("notifications").document(docId).update("read", true)
                                                }
                                                showNotificationsDialog = false
                                                navController.navigate("detail/$complaintId")
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text("View Ticket #${complaintId.take(8)}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showNotificationsDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}
