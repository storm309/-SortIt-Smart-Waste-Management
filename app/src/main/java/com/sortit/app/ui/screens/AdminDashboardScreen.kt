@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.navigation.NavHostController
import com.sortit.app.data.RealTimeSyncBadge
import com.sortit.app.data.local.SessionManager
import com.sortit.app.data.local.SortItDatabase
import com.sortit.app.data.local.entity.CampusWorkerEntity
import com.sortit.app.data.models.Complaint
import com.sortit.app.data.models.Status
import com.sortit.app.data.repository.CampusBinRepositoryImpl
import com.sortit.app.data.repository.CampusWorkerRepositoryImpl
import com.sortit.app.data.ComplaintRepository
import com.sortit.app.data.repository.WasteRepositoryImpl
import com.sortit.app.model.BinStatus
import com.sortit.app.model.CampusBin
import com.sortit.app.model.WasteCategory
import com.sortit.app.ui.components.CategoryBadge
import com.sortit.app.ui.theme.*
import kotlinx.coroutines.launch
import java.util.UUID

typealias CampusWorkerItem = CampusWorkerEntity

/**
 * Administrator dashboard providing campus sustainability metrics,
 * field staff management, analytics charts, and station supervision.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    navController: NavHostController? = null,
    onNavigateToBins: () -> Unit = { navController?.navigate("tab_bins") },
    onNavigateToGuide: () -> Unit = { navController?.navigate("tab_guide") },
    onNavigateToProfile: () -> Unit = { navController?.navigate("profile") },
    onNavigateToTrack: () -> Unit = { navController?.navigate("track") },
    onNavigateToLeaderboard: () -> Unit = { navController?.navigate("leaderboard") },
    onNavigateToDrives: () -> Unit = { navController?.navigate("drives") },
    onNavigateToCalculator: () -> Unit = { navController?.navigate("calculator") },
    onNavigateToAnalytics: () -> Unit = { navController?.navigate("admin_analytics") },
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()

    val database = remember { SortItDatabase.getDatabase(context) }
    val binRepository = remember { CampusBinRepositoryImpl.getInstance(database.campusBinDao()) }
    val wasteRepository = remember { WasteRepositoryImpl(database.wasteRecordDao()) }
    val workerRepository = remember { CampusWorkerRepositoryImpl(database.campusWorkerDao()) }
    val complaintRepository = remember { ComplaintRepository() }

    LaunchedEffect(Unit) {
        workerRepository.initializeSeedData()
    }

    val bins by binRepository.allBinsFlow.collectAsState(initial = emptyList())
    val wasteRecords by wasteRepository.allRecordsFlow.collectAsState(initial = emptyList())
    val rawStaffList by workerRepository.allWorkersFlow.collectAsState(initial = emptyList())
    val staffList = remember(rawStaffList) {
        rawStaffList.filter {
            it.name.isNotBlank() &&
            !it.name.equals("New Member", ignoreCase = true) &&
            !it.id.startsWith("guest_") &&
            it.id !in listOf("w1", "w2", "w3", "w4")
        }
    }
    val complaints by complaintRepository.getAllComplaints().collectAsState(initial = emptyList())

    val attentionBins = remember(bins) {
        bins.filter { it.status == BinStatus.NEAR_FULL || it.status == BinStatus.MAINTENANCE }
    }
    val urgentComplaints = remember(complaints) {
        complaints.filter { it.status != Status.RESOLVED }
    }
    val totalAttentionNeeded = attentionBins.size + urgentComplaints.size

    var showAttentionSheet by remember { mutableStateOf(false) }
    var showAddBinDialog by remember { mutableStateOf(false) }
    var showAddWorkerDialog by remember { mutableStateOf(false) }
    var complaintToAssign by remember { mutableStateOf<Complaint?>(null) }
    var workerToDelete by remember { mutableStateOf<CampusWorkerItem?>(null) }
    var binToDelete by remember { mutableStateOf<CampusBin?>(null) }

    val totalLogs = wasteRecords.size
    val nonHazardCount = wasteRecords.count { it.confirmedCategory != WasteCategory.HAZARDOUS_SANITARY }
    val diversionRate = if (totalLogs > 0) ((nonHazardCount.toFloat() / totalLogs) * 100).toInt() else 100

    val animatedProgress by animateFloatAsState(
        targetValue = diversionRate / 100f,
        animationSpec = tween(durationMillis = 1000),
        label = "DiversionAnimation"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Executive Header Card (Responsive, compact, elegant)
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
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "🛡️ ADMIN CONSOLE",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            RealTimeSyncBadge(compact = true)
                        }

                        Text(
                            text = currentSession.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Campus Waste Governance & Resource Planning",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { showAddWorkerDialog = true },
                                modifier = Modifier.weight(1f).height(38.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = SortItPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Worker", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }

                            Button(
                                onClick = { showAddBinDialog = true },
                                modifier = Modifier.weight(1f).height(38.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White.copy(alpha = 0.2f),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Bin", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Key Metric Cards (Row with comfortable space)
        item {
            Text(
                text = "Campus Operational Metrics",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 0.dp)
            ) {
                item {
                    AdminMetricCard(
                        title = "LPU Bins",
                        value = "${bins.size}",
                        sub = "Monitored Stations",
                        icon = Icons.Default.DeleteOutline,
                        color = SortItPrimary,
                        modifier = Modifier.width(135.dp),
                        onClick = onNavigateToBins
                    )
                }
                item {
                    AdminMetricCard(
                        title = "Field Staff",
                        value = "${staffList.size}",
                        sub = "Assigned Workers",
                        icon = Icons.Default.Badge,
                        color = Color(0xFF0284C7),
                        modifier = Modifier.width(135.dp),
                        onClick = { showAddWorkerDialog = true }
                    )
                }
                item {
                    AdminMetricCard(
                        title = "Attention Needed",
                        value = "$totalAttentionNeeded",
                        sub = if (totalAttentionNeeded > 0) "Tap to resolve" else "All Clear",
                        icon = Icons.Default.WarningAmber,
                        color = if (totalAttentionNeeded > 0) Color(0xFFF59E0B) else Color(0xFF10B981),
                        modifier = Modifier.width(145.dp),
                        onClick = { showAttentionSheet = true }
                    )
                }
            }
        }

        // Executive Command Hub
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Executive Governance Hub",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                // Row 1: Incident Desk & Workload Hub
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToTrack() },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFEA580C).copy(alpha = 0.15f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = Color(0xFFEA580C), modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text("Incident Desk", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("Review tickets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToAnalytics() },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF0284C7).copy(alpha = 0.15f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Insights, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text("Workload Hub", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("Staff stats", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }

                // Row 2: Green Drives & Carbon Math
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToDrives() },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = SortItPrimary.copy(alpha = 0.15f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.VolunteerActivism, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text("Green Drives", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("Campaigns", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigateToCalculator() },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF16A34A).copy(alpha = 0.15f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Calculate, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                                }
                            }
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text("Carbon Math", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("CO₂ offsets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Section: Active Incident Desk & Field Staff Assignment
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Engineering, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Incident Desk (${urgentComplaints.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Assign on-duty personnel to student-reported issues",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onNavigateToTrack) {
                    Text("All Tickets", color = SortItPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (urgentComplaints.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(24.dp))
                        Text("No pending tickets! All campus civic & bin issues are resolved.", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        } else {
            items(urgentComplaints.take(5), key = { it.id }) { complaint ->
                val assignedWorker = staffList.find { it.id == complaint.assignedTo || it.name.equals(complaint.assignedTo, ignoreCase = true) }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = complaint.issueType.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Surface(
                                    color = if (complaint.assignedTo.isNullOrBlank()) Color(0xFFEF4444).copy(alpha = 0.12f) else Color(0xFF10B981).copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (complaint.assignedTo.isNullOrBlank()) "UNASSIGNED" else "STAFF ASSIGNED",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (complaint.assignedTo.isNullOrBlank()) Color(0xFFDC2626) else Color(0xFF059669),
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Surface(
                                color = when (complaint.status) {
                                    Status.IN_PROGRESS -> Color(0xFF0284C7).copy(alpha = 0.12f)
                                    Status.RESOLVED -> Color(0xFF16A34A).copy(alpha = 0.12f)
                                    else -> Color(0xFFF59E0B).copy(alpha = 0.12f)
                                },
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = complaint.status.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = when (complaint.status) {
                                        Status.IN_PROGRESS -> Color(0xFF0284C7)
                                        Status.RESOLVED -> Color(0xFF16A34A)
                                        else -> Color(0xFFD97706)
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        if (complaint.description.isNotBlank()) {
                            Text(
                                text = complaint.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Place, null, tint = SortItPrimary, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (complaint.location.isNotBlank()) complaint.location else "LPU Campus Grounds",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }

                        // Current Assigned Staff Info
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Badge, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = if (assignedWorker != null) "Worker: ${assignedWorker.name} (${assignedWorker.staffId})"
                                               else if (!complaint.assignedTo.isNullOrBlank()) "Worker: ${complaint.assignedTo}"
                                               else "No staff assigned yet",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                TextButton(
                                    onClick = { complaintToAssign = complaint },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text(if (complaint.assignedTo.isNullOrBlank()) "Assign Worker" else "Reassign", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SortItPrimary)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { navController?.navigate("detail/${complaint.id}") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Forum, null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Workspace & Chat", fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    scope.launch {
                                        complaintRepository.updateStatus(complaint.id, Status.RESOLVED)
                                        Toast.makeText(context, "Ticket marked RESOLVED!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                Text("Resolve", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Waste stream distribution chart
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Waste Stream Composition Analytics",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Proportional breakdown across campus bins",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = SortItPrimary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Live Audit",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SortItPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Dynamic Waste Stream Distribution based on real logs
                    val totalWastes = wasteRecords.size
                    val organicCount = wasteRecords.count { it.confirmedCategory == WasteCategory.ORGANIC_WET }
                    val plasticCount = wasteRecords.count { it.confirmedCategory == WasteCategory.PLASTIC_METAL || it.confirmedCategory == WasteCategory.RECYCLABLE_DRY }
                    val paperCount = wasteRecords.count { it.confirmedCategory == WasteCategory.PAPER_CARDBOARD }
                    val glassCount = wasteRecords.count { it.confirmedCategory == WasteCategory.GLASS }
                    val ewasteCount = wasteRecords.count { it.confirmedCategory == WasteCategory.E_WASTE }
                    val hazardCount = wasteRecords.count { it.confirmedCategory == WasteCategory.HAZARDOUS_SANITARY }

                    val organicPct = if (totalWastes > 0) organicCount.toFloat() / totalWastes else 0.35f
                    val plasticPct = if (totalWastes > 0) plasticCount.toFloat() / totalWastes else 0.25f
                    val paperPct = if (totalWastes > 0) paperCount.toFloat() / totalWastes else 0.20f
                    val glassPct = if (totalWastes > 0) glassCount.toFloat() / totalWastes else 0.10f
                    val ewastePct = if (totalWastes > 0) ewasteCount.toFloat() / totalWastes else 0.07f
                    val hazardPct = if (totalWastes > 0) hazardCount.toFloat() / totalWastes else 0.03f

                    // Canvas Horizontal Proportional Bar Chart
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(RoundedCornerShape(13.dp))
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height

                            val organicW = w * organicPct
                            val plasticW = w * plasticPct
                            val paperW = w * paperPct
                            val glassW = w * glassPct
                            val ewasteW = w * ewastePct
                            val hazardW = w * hazardPct

                            var currentX = 0f
                            drawRect(ColorOrganic, Offset(currentX, 0f), Size(organicW, h))
                            currentX += organicW
                            drawRect(ColorPlastic, Offset(currentX, 0f), Size(plasticW, h))
                            currentX += plasticW
                            drawRect(ColorPaper, Offset(currentX, 0f), Size(paperW, h))
                            currentX += paperW
                            drawRect(ColorGlass, Offset(currentX, 0f), Size(glassW, h))
                            currentX += glassW
                            drawRect(ColorEWaste, Offset(currentX, 0f), Size(ewasteW, h))
                            currentX += ewasteW
                            drawRect(ColorHazard, Offset(currentX, 0f), Size(hazardW, h))
                        }
                    }

                    // Responsive Chart Legend Chips (FlowRow wraps automatically on any screen)
                    androidx.compose.foundation.layout.FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ChartLegendItem(color = ColorOrganic, label = "Organic", percent = "${(organicPct * 100).toInt()}%")
                        ChartLegendItem(color = ColorPlastic, label = "Plastic", percent = "${(plasticPct * 100).toInt()}%")
                        ChartLegendItem(color = ColorPaper, label = "Paper", percent = "${(paperPct * 100).toInt()}%")
                        ChartLegendItem(color = ColorGlass, label = "Glass", percent = "${(glassPct * 100).toInt()}%")
                        ChartLegendItem(color = ColorEWaste, label = "E-Waste", percent = "${(ewastePct * 100).toInt()}%")
                    }
                }
            }
        }

        // 7-day diversion trend chart
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "7-Day Diversion Rate Trend",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Weekly progression toward zero-waste goal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "$diversionRate%",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = SortItPrimary
                        )
                    }

                    // Canvas Interactive Trend Chart (Dynamically rooted in real diversion rate)
                    val curRate = diversionRate.toFloat()
                    val base = (curRate - 12f).coerceAtLeast(30f)
                    val dailyRates = listOf(base, base + 2f, base + 4f, base + 7f, base + 9f, base + 10f, curRate)
                    val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val stepX = w / (dailyRates.size - 1)

                            val path = Path()
                            val fillPath = Path()

                            fillPath.moveTo(0f, h)

                            dailyRates.forEachIndexed { i, rate ->
                                val normalizedY = h - ((rate - 60f) / 30f) * (h * 0.8f) - (h * 0.1f)
                                val x = i * stepX
                                if (i == 0) {
                                    path.moveTo(x, normalizedY)
                                    fillPath.lineTo(x, normalizedY)
                                } else {
                                    path.lineTo(x, normalizedY)
                                    fillPath.lineTo(x, normalizedY)
                                }
                                drawCircle(
                                    color = SortItPrimary,
                                    radius = 4.dp.toPx(),
                                    center = Offset(x, normalizedY)
                                )
                            }

                            fillPath.lineTo(w, h)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(SortItPrimaryLight.copy(alpha = 0.25f), Color.Transparent)
                                )
                            )

                            drawPath(
                                path = path,
                                color = SortItPrimary,
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        days.forEach { day ->
                            Text(text = day, style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                        }
                    }
                }
            }
        }

        // Field staff and worker roster management
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Campus Waste Facility Staff (${staffList.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Assign and manage collection personnel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { showAddWorkerDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Staff", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        items(staffList) { worker ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(
                                if (worker.isOnDuty) SortItPrimaryLight.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.2f)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Engineering,
                            contentDescription = null,
                            tint = if (worker.isOnDuty) SortItPrimary else Color.Gray,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = worker.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = if (worker.isOnDuty) Color(0xFFE8F5E9) else Color(0xFFF5F5F5),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = if (worker.isOnDuty) "ON DUTY" else "STANDBY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (worker.isOnDuty) Color(0xFF2E7D32) else Color.Gray,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }

                        Text(
                            text = "${worker.staffId} • ${worker.assignedZone}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Text(
                            text = "Bins serviced today: ${worker.binsEmptiedToday} • ${worker.phone}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }

                    // Delete Worker Button
                    IconButton(
                        onClick = { workerToDelete = worker }
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = "Remove Staff",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Section: Campus Waste Bins Management (Spacious Roster)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lovely Professional University Bins (${bins.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Manage collection stations on campus map",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = { showAddBinDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SortItSecondary),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Default.AddLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Bin", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        items(bins) { bin ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            Text(
                                text = bin.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${bin.buildingCode} • Lat: ${String.format("%.4f", bin.latitude)}, Lng: ${String.format("%.4f", bin.longitude)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val statusColor = when (bin.status) {
                            BinStatus.OPERATIONAL -> Color(0xFF10B981)
                            BinStatus.NEAR_FULL -> Color(0xFFF59E0B)
                            BinStatus.MAINTENANCE -> Color(0xFFEF4444)
                        }

                        Surface(
                            color = statusColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = bin.status.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = bin.locationDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        bin.acceptedCategories.forEach {
                            CategoryBadge(category = it)
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Station ID: ${bin.id}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )

                        IconButton(
                            onClick = { binToDelete = bin },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete Station", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                        }
                    }

                    // Admin Clearance & Fault Controls (Admin is the only one who can resolve maintenance faults)
                    if (bin.status == BinStatus.MAINTENANCE) {
                        Button(
                            onClick = {
                                scope.launch {
                                    binRepository.updateBinStatus(bin.id, BinStatus.OPERATIONAL)
                                    Toast.makeText(context, "✅ Fault resolved! ${bin.name} restored to Operational.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(40.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Icon(Icons.Default.BuildCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Resolve Fault & Restore Station", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (bin.status == BinStatus.NEAR_FULL) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            binRepository.updateBinStatus(bin.id, BinStatus.OPERATIONAL)
                                            Toast.makeText(context, "✅ ${bin.name} marked Emptied & Operational!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(40.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Emptied", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            binRepository.updateBinStatus(bin.id, BinStatus.NEAR_FULL)
                                            Toast.makeText(context, "⚠️ ${bin.name} marked Filled!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(40.dp),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B))
                                ) {
                                    Icon(Icons.Default.Report, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Mark Filled", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    scope.launch {
                                        binRepository.updateBinStatus(bin.id, BinStatus.MAINTENANCE)
                                        Toast.makeText(context, "🛠️ ${bin.name} flagged for maintenance!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f).height(40.dp),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444))
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Flag Fault", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog: Add Employee / Green Staff
    if (showAddWorkerDialog) {
        var workerName by remember { mutableStateOf("") }
        var staffId by remember { mutableStateOf("LPU-STAFF-405") }
        var assignedZone by remember { mutableStateOf("Block 38 & SDM Auditorium") }
        var workerPhone by remember { mutableStateOf("+91 98123-45678") }

        Dialog(
            onDismissRequest = { showAddWorkerDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Add Facility Worker",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Assign campus green operations personnel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = workerName,
                        onValueChange = { workerName = it },
                        label = { Text("Worker Full Name") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedTextField(
                        value = staffId,
                        onValueChange = { staffId = it },
                        label = { Text("Staff ID") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedTextField(
                        value = assignedZone,
                        onValueChange = { assignedZone = it },
                        label = { Text("Assigned LPU Campus Zone") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedTextField(
                        value = workerPhone,
                        onValueChange = { workerPhone = it },
                        label = { Text("Contact Phone") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showAddWorkerDialog = false }) {
                            Text("Cancel")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (workerName.isNotBlank()) {
                                    val newWorker = CampusWorkerItem(
                                        id = "w_${UUID.randomUUID().toString().take(6)}",
                                        name = workerName.trim(),
                                        staffId = staffId.trim(),
                                        assignedZone = assignedZone.trim(),
                                        phone = workerPhone.trim(),
                                        isOnDuty = true,
                                        binsEmptiedToday = 0
                                    )
                                    scope.launch {
                                        workerRepository.addWorker(newWorker)
                                        Toast.makeText(context, "Worker '${workerName}' saved in Room DB & Firebase!", Toast.LENGTH_SHORT).show()
                                        showAddWorkerDialog = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Add Worker")
                        }
                    }
                }
            }
        }
    }

    // Dialog: Delete Worker Confirmation
    if (workerToDelete != null) {
        val worker = workerToDelete!!
        AlertDialog(
            onDismissRequest = { workerToDelete = null },
            title = { Text("Remove Staff Member?") },
            text = { Text("Are you sure you want to de-assign ${worker.name} (${worker.staffId}) from campus operations?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            workerRepository.deleteWorker(worker.id)
                            Toast.makeText(context, "${worker.name} removed from Room DB & Firebase.", Toast.LENGTH_SHORT).show()
                            workerToDelete = null
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { workerToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Dialog: Add Campus Bin
    if (showAddBinDialog) {
        var binName by remember { mutableStateOf("") }
        var buildingCode by remember { mutableStateOf("Block 34 (CSE)") }
        var locationDesc by remember { mutableStateOf("Ground Floor Innovation Gallery") }

        Dialog(
            onDismissRequest = { showAddBinDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .padding(vertical = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Add LPU Campus Bin",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = binName,
                        onValueChange = { binName = it },
                        label = { Text("Station Name (e.g. Block 38 E-Waste Station)") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedTextField(
                        value = buildingCode,
                        onValueChange = { buildingCode = it },
                        label = { Text("Campus Building (e.g. Block 34, Uni-Mall)") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    OutlinedTextField(
                        value = locationDesc,
                        onValueChange = { locationDesc = it },
                        label = { Text("Location Description") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showAddBinDialog = false }) {
                            Text("Cancel")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (binName.isNotBlank()) {
                                    scope.launch {
                                        val newBin = CampusBin(
                                            id = "bin_lpu_${UUID.randomUUID().toString().take(6)}",
                                            name = binName.trim(),
                                            buildingCode = buildingCode.trim(),
                                            locationDescription = locationDesc.trim(),
                                            latitude = 31.2536 + (Math.random() - 0.5) * 0.003,
                                            longitude = 75.7037 + (Math.random() - 0.5) * 0.003,
                                            acceptedCategories = listOf(
                                                WasteCategory.ORGANIC_WET,
                                                WasteCategory.RECYCLABLE_DRY,
                                                WasteCategory.PLASTIC_METAL
                                            ),
                                            status = BinStatus.OPERATIONAL
                                        )
                                        binRepository.addBin(newBin)
                                        Toast.makeText(context, "New station '${binName}' saved to Room DB!", Toast.LENGTH_SHORT).show()
                                        showAddBinDialog = false
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Save Station")
                        }
                    }
                }
            }
        }
    }

    // Dialog: Campus Attention & Action Center
    if (showAttentionSheet) {
        Dialog(
            onDismissRequest = { showAttentionSheet = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .fillMaxHeight(0.9f)
                    .padding(vertical = 12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = if (totalAttentionNeeded > 0) Color(0xFFF59E0B) else Color(0xFF10B981)
                                )
                                Text(
                                    text = "Attention Center",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = if (totalAttentionNeeded > 0) "$totalAttentionNeeded items require immediate action" else "All campus systems operational",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { showAttentionSheet = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Section 1: Bins Needing Clearance
                        item {
                            Text(
                                text = "Campus Stations Requiring Service (${attentionBins.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (attentionBins.isEmpty()) {
                            item {
                                Surface(
                                    color = Color(0xFF10B981).copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                                        Text("All waste stations are operational & empty.", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        } else {
                            items(attentionBins, key = { it.id }) { bin ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(bin.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Surface(
                                                color = if (bin.status == BinStatus.NEAR_FULL) Color(0xFFF59E0B).copy(alpha = 0.15f) else Color(0xFFEF4444).copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = bin.status.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (bin.status == BinStatus.NEAR_FULL) Color(0xFFD97706) else Color(0xFFDC2626),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text("${bin.buildingCode} • ${bin.locationDescription}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    binRepository.updateBinStatus(bin.id, BinStatus.OPERATIONAL)
                                                    Toast.makeText(context, "${bin.name} marked Operational!", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                                        ) {
                                            Icon(
                                                imageVector = if (bin.status == BinStatus.MAINTENANCE) Icons.Default.BuildCircle else Icons.Default.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (bin.status == BinStatus.MAINTENANCE) "Resolve Fault & Restore Station" else "Mark Emptied & Operational",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Section 2: Unresolved Citizen / Campus Tickets
                        item {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Active Unresolved Tickets (${urgentComplaints.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        if (urgentComplaints.isEmpty()) {
                            item {
                                Surface(
                                    color = Color(0xFF10B981).copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                                        Text("Zero pending tickets! All incident reports resolved.", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        } else {
                            items(urgentComplaints, key = { it.id }) { complaint ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = complaint.issueType.name.replace("_", " "),
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Surface(
                                                color = Color(0xFF0284C7).copy(alpha = 0.15f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = complaint.status.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color(0xFF0284C7),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (complaint.description.isNotBlank()) {
                                            Text(
                                                text = complaint.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = if (complaint.location.isNotBlank()) complaint.location else "Campus Ground",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                        val isAssigned = !complaint.assignedTo.isNullOrBlank()
                                        if (isAssigned) {
                                            val assignedWorkerName = staffList.find { it.id == complaint.assignedTo || it.name.equals(complaint.assignedTo, ignoreCase = true) }?.name ?: complaint.assignedTo
                                            Surface(
                                                color = Color(0xFF10B981).copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF047857), modifier = Modifier.size(12.dp))
                                                    Text(
                                                        text = "Assigned: $assignedWorkerName",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color(0xFF047857),
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    complaintToAssign = complaint
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                            ) {
                                                Icon(if (isAssigned) Icons.Default.SwapHoriz else Icons.Default.Engineering, null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text(if (isAssigned) "Reassign" else "Assign", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    showAttentionSheet = false
                                                    navController?.navigate("detail/${complaint.id}")
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                            ) {
                                                Text("Workspace", fontSize = 11.sp)
                                            }
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        complaintRepository.updateStatus(complaint.id, Status.RESOLVED)
                                                        Toast.makeText(context, "Ticket marked RESOLVED!", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(8.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary),
                                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                                            ) {
                                                Text("Resolve", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { showAttentionSheet = false },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Close Attention Center")
                    }
                }
            }
        }
    }

    // Admin Worker Assignment Dialog
    complaintToAssign?.let { targetComplaint ->
        AlertDialog(
            onDismissRequest = { complaintToAssign = null },
            title = {
                Column {
                    Text("Assign Field Staff", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Ticket #${targetComplaint.id.take(8).uppercase()} • ${targetComplaint.issueType.name.replace("_", " ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (staffList.isEmpty()) {
                        Text("No campus workers registered yet. Please add a worker from the dashboard.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    } else {
                        staffList.forEach { worker ->
                            val isAssigned = targetComplaint.assignedTo == worker.id || targetComplaint.assignedTo == worker.name
                            Card(
                                onClick = {
                                    scope.launch {
                                        complaintRepository.assignEmployee(
                                            complaintId = targetComplaint.id,
                                            employeeUid = worker.id,
                                            employeeName = worker.name,
                                            adminName = currentSession.name
                                        )
                                        complaintToAssign = null
                                        Toast.makeText(context, "✅ Assigned ${worker.name} to ticket!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isAssigned) SortItPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(if (worker.isOnDuty) SortItPrimary.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.2f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Engineering, null, tint = if (worker.isOnDuty) SortItPrimary else Color.Gray, modifier = Modifier.size(18.dp))
                                        }
                                        Column {
                                            Text(worker.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Text("${worker.staffId} • ${worker.assignedZone}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                        }
                                    }
                                    if (isAssigned) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = SortItPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { complaintToAssign = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String, percent: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Column {
            Text(text = label, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = Color.Gray)
            Text(text = percent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, fontSize = 10.sp)
        }
    }
}

@Composable
fun AdminMetricCard(
    title: String,
    value: String,
    sub: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}