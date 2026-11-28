package com.sortit.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sortit.app.data.PreferencesDataStore
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.util.AlarmScheduler
import kotlinx.coroutines.launch

/**
 * User Settings & Accessibility Screen
 * Application settings for theme selection, notifications, and preferences.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateToPrivacy: () -> Unit,
    onNavigateToTerms: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { com.sortit.app.data.local.SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()
    val prefs = remember { PreferencesDataStore(context) }
    val alarmScheduler = remember { AlarmScheduler(context) }

    val isDark by prefs.isDarkMode.collectAsState(initial = false)
    val notificationsEnabled by prefs.notificationsEnabled.collectAsState(initial = true)
    val userName by prefs.userName.collectAsState(initial = "Campus Student")
    val storedCampus by prefs.campusName.collectAsState(initial = currentSession.department)

    var showCampusDialog by remember { mutableStateOf(false) }
    val activeCampus = currentSession.department.ifBlank { storedCampus }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "App Settings",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        // Preferences Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Preferences",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SortItPrimary
                )

                // Dark Theme Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = if (isDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                            contentDescription = null,
                            tint = SortItPrimary
                        )
                        Column {
                            Text("Dark Theme", fontWeight = FontWeight.SemiBold)
                            Text("High contrast dark UI mode", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                    Switch(
                        checked = isDark,
                        onCheckedChange = { checked ->
                            scope.launch { prefs.setDarkMode(checked) }
                        }
                    )
                }

                HorizontalDivider()

                // Daily Segregation Reminder
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.Notifications, contentDescription = null, tint = SortItPrimary)
                        Column {
                            Text("Daily Eco Reminders", fontWeight = FontWeight.SemiBold)
                            Text("Lunchtime waste sorting prompt", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                    Switch(
                        checked = notificationsEnabled,
                        onCheckedChange = { checked ->
                            scope.launch {
                                prefs.setNotificationsEnabled(checked)
                                if (checked) {
                                    // Schedule a daily prompt (AlarmManager)
                                    alarmScheduler.scheduleReminder("student_user", "Time to sort! Did you segregate today's canteen waste?", 1000 * 60 * 60 * 4)
                                    Toast.makeText(context, "Daily Eco Reminder scheduled", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }

                HorizontalDivider()

                // Campus Location Selector
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCampusDialog = true },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.School, contentDescription = null, tint = SortItPrimary)
                        Column {
                            Text("University Campus", fontWeight = FontWeight.SemiBold)
                            Text(activeCampus, style = MaterialTheme.typography.bodySmall, color = SortItPrimary)
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
                }
            }
        }

        // Legal & Google Play Store Compliance
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Legal & Play Store Policies",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = SortItPrimary
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onNavigateToPrivacy),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.PrivacyTip, contentDescription = null, tint = SortItPrimary)
                        Text("Privacy Policy (On-Device Data Safety)", fontWeight = FontWeight.Medium)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onNavigateToTerms),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Description, contentDescription = null, tint = SortItPrimary)
                        Text("Terms of Service", fontWeight = FontWeight.Medium)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.Gray)
                }
            }
        }
    }

    // Campus selection dialog
    if (showCampusDialog) {
        val campuses = listOf("Lovely Professional University (LPU Main)", "North Science & Tech Campus", "Uni-Mall & Law Gate Hub", "Hostel Quads & Sports Complex")
        AlertDialog(
            onDismissRequest = { showCampusDialog = false },
            title = { Text("Select Campus") },
            text = {
                Column {
                    campuses.forEach { campus ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    sessionManager.updateCampus(campus)
                                    scope.launch { prefs.setCampusName(campus) }
                                    Toast.makeText(context, "Active campus updated: $campus", Toast.LENGTH_SHORT).show()
                                    showCampusDialog = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = activeCampus == campus,
                                onClick = {
                                    sessionManager.updateCampus(campus)
                                    scope.launch { prefs.setCampusName(campus) }
                                    Toast.makeText(context, "Active campus updated: $campus", Toast.LENGTH_SHORT).show()
                                    showCampusDialog = false
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(campus, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCampusDialog = false }) { Text("Close") }
            }
        )
    }
}
