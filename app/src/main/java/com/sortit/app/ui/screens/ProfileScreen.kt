package com.sortit.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sortit.app.data.local.SessionManager
import com.sortit.app.model.UserRole
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItPrimaryLight
import com.sortit.app.ui.theme.SortItSecondary

import androidx.navigation.NavHostController
import kotlinx.coroutines.launch

/**
 * User Profile & RBAC Role Switcher Screen
 * User profile screen displaying credentials, campus affiliation, and session management.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    navController: NavHostController? = null,
    onLogout: () -> Unit = {},
    onNavigateToLogin: () -> Unit = onLogout,
    onNavigateToPrivacy: () -> Unit = { navController?.navigate("privacy_policy") },
    onNavigateToTerms: () -> Unit = { navController?.navigate("terms_of_service") },
    onBack: () -> Unit = { navController?.popBackStack() }
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()

    val authRepo = remember { com.sortit.app.data.AuthRepository() }
    val scope = rememberCoroutineScope()

    val firestore = remember { com.google.firebase.firestore.FirebaseFirestore.getInstance() }
    var profileNotifications by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    val unreadNotifications = remember(profileNotifications) {
        profileNotifications.filter { (it["read"] as? Boolean) == false }
    }
    val readNotifications = remember(profileNotifications) {
        profileNotifications.filter { (it["read"] as? Boolean) == true }
    }

    LaunchedEffect(currentSession.userId, currentSession.role, currentSession.email) {
        val targetUserIds = mutableListOf(currentSession.userId)
        val authUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        if (authUser != null && authUser.email?.trim().equals(currentSession.email.trim(), ignoreCase = true)) {
            if (!targetUserIds.contains(authUser.uid)) {
                targetUserIds.add(authUser.uid)
            }
        }
        if (currentSession.role == UserRole.ADMIN) {
            targetUserIds.add("admin")
        } else if (currentSession.role == UserRole.WORKER) {
            targetUserIds.add("worker")
        }

        firestore.collection("notifications")
            .orderBy("timestamp", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(20)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val filtered = snapshot.documents.mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val uid = data["userId"] as? String ?: ""
                    if (targetUserIds.contains(uid)) {
                        data + mapOf("docId" to doc.id)
                    } else null
                }
                profileNotifications = filtered
            }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Profile Card Header
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(SortItPrimaryLight, SortItPrimary, SortItSecondary))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = currentSession.name.take(1).uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = currentSession.name,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = currentSession.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    color = SortItPrimary.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = currentSession.role.badgeTitle,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = SortItPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceAround
                ) {
                    ProfileMiniStat(title = "Campus ID", value = currentSession.campusId)
                    ProfileMiniStat(
                        title = if (currentSession.role == UserRole.WORKER) "Bins Serviced" else "Eco Score",
                        value = if (currentSession.role == UserRole.WORKER) "${currentSession.binsClearedCount} Bins" else "${currentSession.ecoScore} pts"
                    )
                }
            }
        }

        // Live Notifications & Inquiries for this Profile
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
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

                if (unreadNotifications.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "You're all caught up! No unread notifications or queries.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        unreadNotifications.forEach { notif ->
                            val docId = notif["docId"] as? String ?: ""
                            val title = notif["title"] as? String ?: "Notification"
                            val body = notif["body"] as? String ?: ""
                            val complaintId = notif["complaintId"] as? String ?: ""
                            val isQuestion = title.contains("Question", ignoreCase = true)

                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = SortItPrimary.copy(alpha = 0.08f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (docId.isNotBlank()) {
                                            firestore.collection("notifications").document(docId).update("read", true)
                                        }
                                        if (complaintId.isNotBlank()) {
                                            navController?.navigate("detail/$complaintId")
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
                                                navController?.navigate("detail/$complaintId")
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("View Ticket #${complaintId.take(8)}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Institutional Affiliation & Security Scope (Role traversal locked)
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Institutional Affiliation & Role Lock",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Department: ${currentSession.department}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Active Scope: ${currentSession.role.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Authenticated as ${currentSession.role.displayName}. Role switching is locked. To switch roles, sign out and authenticate.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }
                }
            }
        }

        // Account & Legal Options
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                ProfileOptionRow(
                    icon = Icons.Outlined.Security,
                    title = "Privacy Policy",
                    onClick = onNavigateToPrivacy
                )
                HorizontalDivider()
                ProfileOptionRow(
                    icon = Icons.Outlined.Description,
                    title = "Terms of Service",
                    onClick = onNavigateToTerms
                )
                HorizontalDivider()
                ProfileOptionRow(
                    icon = Icons.Outlined.Login,
                    title = "Switch Account / Login",
                    onClick = {
                        sessionManager.logout()
                        onNavigateToLogin()
                    }
                )
            }
        }

        // Logout Button
        Button(
            onClick = {
                sessionManager.logout()
                Toast.makeText(context, "Logged out", Toast.LENGTH_SHORT).show()
                onNavigateToLogin()
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer
            )
        ) {
            Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Sign Out", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(36.dp))
    }
}

@Composable
private fun ProfileMiniStat(title: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = title, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ProfileOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(icon, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(20.dp))
                Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp))
        }
    }
}