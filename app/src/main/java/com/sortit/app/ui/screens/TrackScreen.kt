@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.google.firebase.auth.FirebaseAuth
import com.sortit.app.data.ComplaintRepository
import com.sortit.app.data.RealTimeSyncBadge
import com.sortit.app.data.local.SessionManager
import com.sortit.app.data.models.Complaint
import com.sortit.app.data.models.IssueType
import com.sortit.app.data.models.Status
import com.sortit.app.model.UserRole
import com.sortit.app.ui.theme.SortItPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * Fully Responsive Campus Incident Tracking & Ticket Management Screen
 * Synchronized with Firebase Firestore and Room SQLite
 */
@Composable
fun TrackScreen(
    navController: NavHostController,
    onBack: () -> Unit = { navController.popBackStack() }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ComplaintRepository() }
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()

    val currentUserId = remember(currentSession.userId, currentSession.email) {
        val authUser = FirebaseAuth.getInstance().currentUser
        if (authUser != null && authUser.email?.trim().equals(currentSession.email.trim(), ignoreCase = true)) {
            authUser.uid
        } else {
            currentSession.userId
        }
    }

    val isWorker = currentSession.role == UserRole.WORKER
    val isStaffOrAdmin = currentSession.role == UserRole.ADMIN

    // Purge any legacy sample seed complaints in Firestore
    LaunchedEffect(Unit) {
        scope.launch {
            repo.purgeSampleSeedComplaints()
        }
    }

    val allComplaints by repo.getAllComplaints().collectAsState(initial = emptyList())
    var viewMode by remember { mutableStateOf(if (isWorker || currentSession.role == UserRole.STUDENT) "MY" else "ALL") }
    var searchQuery by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf<Status?>(null) }

    val activeList = remember(allComplaints, viewMode, currentUserId, currentSession, isWorker) {
        if (isWorker) {
            // Strict role isolation: Each worker account ONLY sees issues assigned to them
            allComplaints.filter { isAssignedToThisWorker(it, currentSession) }
        } else if (currentSession.role == UserRole.STUDENT) {
            // Strict privacy: A student ONLY ever sees their own submissions
            allComplaints.filter {
                it.reportedBy == currentUserId ||
                (currentSession.userId.isNotBlank() && it.reportedBy == currentSession.userId) ||
                (it.userEmail.isNotBlank() && it.userEmail.equals(currentSession.email, ignoreCase = true))
            }
        } else if (viewMode == "MY") {
            allComplaints.filter {
                it.reportedBy == currentUserId ||
                (currentSession.userId.isNotBlank() && it.reportedBy == currentSession.userId) ||
                (it.userEmail.isNotBlank() && it.userEmail.equals(currentSession.email, ignoreCase = true))
            }
        } else {
            allComplaints
        }
    }

    val filtered = remember(activeList, searchQuery, filterStatus) {
        activeList
            .filter { c ->
                searchQuery.isBlank() ||
                        c.issueType.name.contains(searchQuery, ignoreCase = true) ||
                        c.description.contains(searchQuery, ignoreCase = true) ||
                        c.location.contains(searchQuery, ignoreCase = true)
            }
            .filter { c -> filterStatus == null || c.status == filterStatus }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (isWorker) "My Assigned Work Orders" else if (isStaffOrAdmin) "Incident Command Desk" else "Campus Incident Tickets",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
            if (currentSession.role == UserRole.STUDENT) {
                ExtendedFloatingActionButton(
                    onClick = { navController.navigate("report") },
                    containerColor = SortItPrimary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Report Issue", fontWeight = FontWeight.Bold)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(8.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by issue, location or block…") },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = SortItPrimary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, null)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SortItPrimary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            Spacer(Modifier.height(10.dp))

            if (currentSession.role == UserRole.ADMIN) {
                // Segmented View Toggle (My Tickets vs All Campus Tickets) - Admin Only
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = viewMode == "MY",
                        onClick = { viewMode = "MY" },
                        label = { Text("My Submissions", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SortItPrimary.copy(alpha = 0.15f),
                            selectedLabelColor = SortItPrimary
                        )
                    )

                    FilterChip(
                        selected = viewMode == "ALL",
                        onClick = { viewMode = "ALL" },
                        label = { Text("All Campus (${allComplaints.size})", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SortItPrimary.copy(alpha = 0.15f),
                            selectedLabelColor = SortItPrimary
                        )
                    )
                }

                Spacer(Modifier.height(6.dp))
            }

            // Status Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = filterStatus == null,
                        onClick = { filterStatus = null },
                        label = { Text("All Status", fontSize = 11.sp) }
                    )
                }
                items(Status.entries.toTypedArray()) { s ->
                    val color = when (s) {
                        Status.SUBMITTED -> Color(0xFFF59E0B)
                        Status.IN_PROGRESS -> Color(0xFF0284C7)
                        Status.RESOLVED -> Color(0xFF16A34A)
                    }
                    FilterChip(
                        selected = filterStatus == s,
                        onClick = { filterStatus = if (filterStatus == s) null else s },
                        label = {
                            Text(
                                s.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
                                fontSize = 11.sp
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = color.copy(alpha = 0.18f),
                            selectedLabelColor = color
                        )
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Ticket Cards List
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.ConfirmationNumber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = if (viewMode == "MY") "No incident tickets submitted by you yet" else "No tickets match your filters",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { navController.navigate("report") },
                            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Report a Bin or Hazard")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 80.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(filtered, key = { it.id }) { complaint ->
                        TrackComplaintCard(
                            complaint = complaint,
                            onClick = { navController.navigate("detail/${complaint.id}") }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TrackComplaintCard(complaint: Complaint, onClick: () -> Unit) {
    val context = LocalContext.current
    val imageUri = complaint.imageUri

    val isFileOrContent = imageUri.isNotEmpty() &&
            (imageUri.startsWith("content://") ||
                    imageUri.startsWith("file://") ||
                    File(imageUri).exists())

    var base64Bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(imageUri) {
        if (!isFileOrContent && imageUri.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                try {
                    val rawBase64 = if (imageUri.contains(",")) imageUri.substringAfter(",") else imageUri
                    val bytes = Base64.decode(rawBase64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } catch (e: Exception) { null }
            }.let { base64Bitmap = it }
        }
    }

    val statusColor = when (complaint.status) {
        Status.SUBMITTED -> Color(0xFFF59E0B)
        Status.IN_PROGRESS -> Color(0xFF0284C7)
        Status.RESOLVED -> Color(0xFF16A34A)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Photo thumbnail or issue icon
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SortItPrimary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isFileOrContent -> AsyncImage(
                        model = ImageRequest.Builder(context).data(imageUri).crossfade(true).build(),
                        contentDescription = "Complaint photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    base64Bitmap != null -> Image(
                        bitmap = base64Bitmap!!.asImageBitmap(),
                        contentDescription = "Complaint photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    else -> Icon(
                        Icons.Default.ReportProblem,
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        tint = SortItPrimary
                    )
                }
            }

            // Text Info (Flexible, non-overflowing)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = complaint.issueType.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )

                    Surface(
                        color = statusColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = complaint.status.name.replace("_", " "),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = complaint.description.ifEmpty { "Civic bin issue reported on campus" },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Icon(
                            Icons.Default.Place,
                            contentDescription = null,
                            tint = SortItPrimary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = complaint.location.ifBlank { "Lovely Professional University" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Surface(
                        color = if (complaint.assignedTo.isNullOrBlank()) Color(0xFFF59E0B).copy(alpha = 0.12f) else Color(0xFF10B981).copy(alpha = 0.12f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = if (complaint.assignedTo.isNullOrBlank()) "⏳ Reviewing" else "👷 Assigned",
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (complaint.assignedTo.isNullOrBlank()) Color(0xFFB45309) else Color(0xFF047857),
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }

                // Live Work Progress & State (Visible to Admin, Student & Worker)
                if (complaint.status != Status.RESOLVED && (complaint.workProgress > 0 || complaint.workState.isNotBlank())) {
                    Spacer(Modifier.height(4.dp))
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Work Progress: ${complaint.workProgress}%",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (complaint.workProgress >= 100) Color(0xFF059669) else Color(0xFF0284C7)
                            )
                            if (complaint.workState.isNotBlank()) {
                                Surface(
                                    color = if (complaint.workProgress >= 100) Color(0xFFECFDF5) else Color(0xFFE0F2FE),
                                    shape = RoundedCornerShape(3.dp)
                                ) {
                                    Text(
                                        text = complaint.workState,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (complaint.workProgress >= 100) Color(0xFF065F46) else Color(0xFF0369A1),
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        LinearProgressIndicator(
                            progress = { complaint.workProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            color = if (complaint.workProgress >= 100) Color(0xFF10B981) else Color(0xFF0284C7),
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }

                if (complaint.status == Status.RESOLVED && complaint.rating > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        repeat(5) { index ->
                            Icon(
                                imageVector = if (index < complaint.rating) Icons.Filled.Star else Icons.Outlined.Star,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Strict worker assignment matching: ensures only tickets assigned to this worker account appear in My Tickets.
 */
private fun isAssignedToThisWorker(complaint: Complaint, currentSession: com.sortit.app.model.UserSession): Boolean {
    val assigned = complaint.assignedTo ?: return false
    if (assigned.isBlank()) return false
    val uid = currentSession.userId.trim()
    val name = currentSession.name.trim()
    val campusId = currentSession.campusId.trim()
    return (uid.isNotEmpty() && assigned.equals(uid, ignoreCase = true)) ||
           (name.isNotEmpty() && assigned.equals(name, ignoreCase = true)) ||
           (campusId.isNotEmpty() && assigned.equals(campusId, ignoreCase = true)) ||
           (uid.isNotEmpty() && uid.length >= 4 && assigned.contains(uid, ignoreCase = true))
}