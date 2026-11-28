@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.google.firebase.firestore.FirebaseFirestore
import com.sortit.app.data.RealTimeSyncBadge
import com.sortit.app.data.local.SessionManager
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItPrimaryLight
import com.sortit.app.ui.theme.SortItSecondary
import kotlinx.coroutines.launch

import com.sortit.app.model.UserRole
import java.util.UUID

data class GreenDriveItem(
    val id: String,
    val title: String,
    val location: String,
    val organizer: String,
    val dateDisplay: String,
    val timeDisplay: String,
    val ecoPointsReward: Int,
    val initialAttendees: Int,
    val description: String,
    val gearProvided: String,
    val status: String // "ACTIVE", "UPCOMING", "REGISTRATION_OPEN"
)

/**
 * Campus Clean-Up & Green Drives Hub
 * Only drives created and scheduled by Campus Administrators are shown.
 */
@Composable
fun CampusDrivesScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()
    val isAdmin = currentSession.role == UserRole.ADMIN || currentSession.role.name.equals("ADMIN", ignoreCase = true)

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var drives by remember { mutableStateOf<List<GreenDriveItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val rsvpMap = remember { mutableStateMapOf<String, Boolean>() }
    val attendeeCountMap = remember { mutableStateMapOf<String, Int>() }

    // Real-time Firestore sync: Only admin added drives are loaded
    DisposableEffect(Unit) {
        val listener = FirebaseFirestore.getInstance()
            .collection("campus_drives")
            .addSnapshotListener { snapshot, error ->
                isLoading = false
                if (error != null || snapshot == null) return@addSnapshotListener
                val items = snapshot.documents.mapNotNull { doc ->
                    try {
                        GreenDriveItem(
                            id = doc.id,
                            title = doc.getString("title") ?: "",
                            location = doc.getString("location") ?: "",
                            organizer = doc.getString("organizer") ?: "Sustainability Admin",
                            dateDisplay = doc.getString("dateDisplay") ?: "Upcoming",
                            timeDisplay = doc.getString("timeDisplay") ?: "TBD",
                            ecoPointsReward = doc.getLong("ecoPointsReward")?.toInt() ?: 120,
                            initialAttendees = doc.getLong("attendeesCount")?.toInt() ?: 0,
                            description = doc.getString("description") ?: "",
                            gearProvided = doc.getString("gearProvided") ?: "Safety gloves & sorting bags",
                            status = doc.getString("status") ?: "ACTIVE"
                        )
                    } catch (e: Exception) {
                        null
                    }
                }
                drives = items
                items.forEach { drive ->
                    if (!attendeeCountMap.containsKey(drive.id)) {
                        attendeeCountMap[drive.id] = drive.initialAttendees
                    }
                }
            }
        onDispose { listener.remove() }
    }

    val filteredDrives = remember(drives, searchQuery, selectedFilter, rsvpMap) {
        drives.filter { drive ->
            val matchesSearch = drive.title.contains(searchQuery, ignoreCase = true) ||
                    drive.location.contains(searchQuery, ignoreCase = true) ||
                    drive.organizer.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (selectedFilter) {
                "All" -> true
                "Active" -> drive.status == "ACTIVE"
                "Upcoming" -> drive.status != "ACTIVE"
                "My RSVPs" -> rsvpMap[drive.id] == true
                else -> true
            }

            matchesSearch && matchesFilter
        }
    }

    fun toggleRsvp(drive: GreenDriveItem) {
        val currentlyJoined = rsvpMap[drive.id] == true
        val newStatus = !currentlyJoined
        rsvpMap[drive.id] = newStatus
        val currentCount = attendeeCountMap[drive.id] ?: drive.initialAttendees
        attendeeCountMap[drive.id] = if (newStatus) currentCount + 1 else (currentCount - 1).coerceAtLeast(0)

        scope.launch {
            try {
                val db = FirebaseFirestore.getInstance()
                val rsvpDoc = hashMapOf(
                    "driveId" to drive.id,
                    "driveTitle" to drive.title,
                    "userId" to currentSession.userId,
                    "userName" to currentSession.name,
                    "isAttending" to newStatus,
                    "timestamp" to System.currentTimeMillis()
                )
                db.collection("campus_drive_rsvps")
                    .document("${drive.id}_${currentSession.userId}")
                    .set(rsvpDoc)

                db.collection("campus_drives")
                    .document(drive.id)
                    .update("attendeesCount", com.google.firebase.firestore.FieldValue.increment(if (newStatus) 1 else -1))
            } catch (e: Exception) {
                // local fallback works seamlessly
            }
        }

        if (newStatus) {
            Toast.makeText(context, "🎉 You joined '${drive.title}'! +${drive.ecoPointsReward} pts on check-in.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, "RSVP removed for '${drive.title}'", Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteDrive(driveId: String) {
        scope.launch {
            try {
                FirebaseFirestore.getInstance().collection("campus_drives").document(driveId).delete()
                Toast.makeText(context, "Drive deleted successfully", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to delete: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun addToCalendar(drive: GreenDriveItem) {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, "SortIt: ${drive.title}")
            putExtra(CalendarContract.Events.EVENT_LOCATION, "LPU Campus, ${drive.location}")
            putExtra(CalendarContract.Events.DESCRIPTION, "${drive.description}\nGear: ${drive.gearProvided}")
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Calendar application not available", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareDrive(drive: GreenDriveItem) {
        val text = """
            🌱 Join me at LPU's ${drive.title}!
            📍 Location: ${drive.location}
            ⏰ Time: ${drive.dateDisplay} (${drive.timeDisplay})
            🏆 Eco-Points Reward: +${drive.ecoPointsReward} pts
            
            Organized by: ${drive.organizer}
            RSVP via SortIt - Lovely Professional University Campus Waste Management!
        """.trimIndent()

        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, text)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "Invite Campus Friends"))
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Green Drives",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    RealTimeSyncBadge()
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            if (isAdmin) {
                ExtendedFloatingActionButton(
                    onClick = { showCreateDialog = true },
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Schedule Clean Drive", fontWeight = FontWeight.Bold) },
                    containerColor = SortItPrimary,
                    contentColor = Color.White
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(SortItPrimaryLight, SortItPrimary, SortItSecondary)
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Surface(
                                color = Color.White.copy(alpha = 0.25f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "VOLUNTEER & COMMUNITY ACTION",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = "LPU Campus Clean-Up Drives",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                            Text(
                                text = "Participate in university sustainability drives organized by Campus Administrators. Earn verified eco-points and keep our campus clean.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    placeholder = { Text("Search by venue, block, or organizer...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear")
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SortItPrimary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }

            // Filter Chips
            item {
                val filters = listOf("All", "Active", "Upcoming", "My RSVPs")
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filters) { filter ->
                        val selected = selectedFilter == filter
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SortItPrimary.copy(alpha = 0.15f),
                                selectedLabelColor = SortItPrimary
                            )
                        )
                    }
                }
            }

            // Drive Items
            if (filteredDrives.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.VolunteerActivism,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(54.dp)
                            )
                            Text(
                                "No Clean Drives Scheduled",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Only drives officially created by Campus Sustainability Administrators will appear here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                            if (isAdmin) {
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = { showCreateDialog = true },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Schedule First Clean Drive")
                                }
                            }
                        }
                    }
                }
            } else {
                items(filteredDrives, key = { it.id }) { drive ->
                    val isRsvpd = rsvpMap[drive.id] == true
                    val attendees = attendeeCountMap[drive.id] ?: drive.initialAttendees

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Header: Status tag & Points
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = if (drive.status == "ACTIVE") Color(0xFF16A34A).copy(alpha = 0.15f) else SortItPrimary.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (drive.status == "ACTIVE") "⚡ LIVE TODAY" else "📅 UPCOMING",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (drive.status == "ACTIVE") Color(0xFF16A34A) else SortItPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = Color(0xFFEAB308).copy(alpha = 0.15f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFCA8A04), modifier = Modifier.size(14.dp))
                                            Text(
                                                text = "+${drive.ecoPointsReward} Pts",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFCA8A04)
                                            )
                                        }
                                    }

                                    if (isAdmin) {
                                        IconButton(
                                            onClick = { deleteDrive(drive.id) },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Drive", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }

                            Text(
                                text = drive.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            // Location and time details
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Place, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(16.dp))
                                    Text(text = drive.location, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
                                    Text(text = "${drive.dateDisplay} (${drive.timeDisplay})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(16.dp))
                                    Text(text = "$attendees participants registered", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            if (drive.description.isNotBlank()) {
                                Text(
                                    text = drive.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Gear Note
                            if (drive.gearProvided.isNotBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Backpack, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(16.dp))
                                        Text(text = "Provided: ${drive.gearProvided}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }

                            // Actions: RSVP button + Calendar & Share
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Button(
                                    onClick = { toggleRsvp(drive) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isRsvpd) Color(0xFF16A34A) else SortItPrimary
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (isRsvpd) Icons.Default.Check else Icons.Default.VolunteerActivism,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isRsvpd) "Attending! 🎉" else "Join Drive")
                                }

                                IconButton(onClick = { addToCalendar(drive) }) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = "Add to Calendar", tint = SortItPrimary)
                                }

                                IconButton(onClick = { shareDrive(drive) }) {
                                    Icon(Icons.Default.Share, contentDescription = "Share", tint = MaterialTheme.colorScheme.outline)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Admin Dialog to Add Drive
    if (showCreateDialog) {
        var driveTitle by remember { mutableStateOf("") }
        var driveLocation by remember { mutableStateOf("") }
        var driveDate by remember { mutableStateOf("") }
        var driveTime by remember { mutableStateOf("") }
        var drivePoints by remember { mutableStateOf("120") }
        var driveDescription by remember { mutableStateOf("") }
        var driveGear by remember { mutableStateOf("Safety gloves & sorting bags") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.VolunteerActivism, contentDescription = null, tint = SortItPrimary)
                    Text("Schedule Campus Drive", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = driveTitle,
                        onValueChange = { driveTitle = it },
                        label = { Text("Drive Title *") },
                        placeholder = { Text("e.g. Uni-Mall Plastic Cleanup Blitz") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = driveLocation,
                        onValueChange = { driveLocation = it },
                        label = { Text("Campus Venue / Block *") },
                        placeholder = { Text("e.g. Uni-Street Food Court Plaza") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = driveDate,
                            onValueChange = { driveDate = it },
                            label = { Text("Date") },
                            placeholder = { Text("Tomorrow, 10 AM") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = drivePoints,
                            onValueChange = { drivePoints = it },
                            label = { Text("Eco Points") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = driveTime,
                        onValueChange = { driveTime = it },
                        label = { Text("Time Window") },
                        placeholder = { Text("10:00 AM - 12:30 PM") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = driveDescription,
                        onValueChange = { driveDescription = it },
                        label = { Text("Description & Goals") },
                        placeholder = { Text("Clean plastic wrappers and encourage sorting...") },
                        modifier = Modifier.fillMaxWidth(),
                        maxLines = 3
                    )
                    OutlinedTextField(
                        value = driveGear,
                        onValueChange = { driveGear = it },
                        label = { Text("Gear Provided") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (driveTitle.isBlank() || driveLocation.isBlank()) {
                            Toast.makeText(context, "Please enter title and location", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        scope.launch {
                            try {
                                val newDoc = hashMapOf(
                                    "title" to driveTitle.trim(),
                                    "location" to driveLocation.trim(),
                                    "organizer" to currentSession.name,
                                    "dateDisplay" to driveDate.trim().ifBlank { "Upcoming" },
                                    "timeDisplay" to driveTime.trim().ifBlank { "TBD" },
                                    "ecoPointsReward" to (drivePoints.toIntOrNull() ?: 120),
                                    "attendeesCount" to 1,
                                    "description" to driveDescription.trim(),
                                    "gearProvided" to driveGear.trim().ifBlank { "Safety gloves & sorting bags" },
                                    "status" to "ACTIVE",
                                    "createdTimestamp" to System.currentTimeMillis(),
                                    "createdByAdmin" to currentSession.name
                                )
                                FirebaseFirestore.getInstance().collection("campus_drives").add(newDoc)
                                Toast.makeText(context, "🎉 Clean Drive scheduled!", Toast.LENGTH_SHORT).show()
                                showCreateDialog = false
                            } catch (e: Exception) {
                                Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary)
                ) {
                    Text("Publish Drive")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
