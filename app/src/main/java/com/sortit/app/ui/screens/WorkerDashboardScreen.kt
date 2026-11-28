@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sortit.app.data.RealTimeSyncBadge
import com.sortit.app.data.local.SessionManager
import com.sortit.app.data.local.SortItDatabase
import com.sortit.app.data.repository.CampusBinRepositoryImpl
import com.sortit.app.model.BinStatus
import com.sortit.app.model.CampusBin
import com.sortit.app.ui.components.CategoryBadge
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItPrimaryLight
import com.sortit.app.ui.theme.SortItSecondary
import com.sortit.app.data.models.Complaint
import com.sortit.app.data.models.Status
import com.sortit.app.data.models.TicketMessage
import com.sortit.app.data.ComplaintRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Campus Waste Facility Worker Dashboard
 * Shift dashboard for facility workers to inspect routes, clear bins, and manage tasks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkerDashboardScreen(
    onNavigateToBins: () -> Unit,
    onNavigateToGuide: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToTrack: () -> Unit = {},
    onNavigateToDrives: () -> Unit = {},
    onNavigateToCalculator: () -> Unit = {},
    onNavigateToComplaintDetail: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()

    val database = remember { SortItDatabase.getDatabase(context) }
    val binRepository = remember { CampusBinRepositoryImpl.getInstance(database.campusBinDao()) }
    val complaintRepository = remember { ComplaintRepository() }

    val bins by binRepository.allBinsFlow.collectAsState(initial = emptyList())
    val complaints by complaintRepository.getAllComplaints().collectAsState(initial = emptyList())

    val assignedTasks = remember(complaints, currentSession) {
        complaints.filter { complaint ->
            complaint.status != Status.RESOLVED &&
            isAssignedToThisWorker(complaint, currentSession)
        }
    }

    var selectedBinFilter by remember { mutableStateOf("ALL") }

    val nearFullCount = bins.count { it.status == BinStatus.NEAR_FULL }
    val operationalCount = bins.count { it.status == BinStatus.OPERATIONAL }
    val maintenanceCount = bins.count { it.status == BinStatus.MAINTENANCE }

    val filteredBins = remember(bins, selectedBinFilter) {
        when (selectedBinFilter) {
            "NEAR_FULL" -> bins.filter { it.status == BinStatus.NEAR_FULL }
            "MAINTENANCE" -> bins.filter { it.status == BinStatus.MAINTENANCE }
            "OPERATIONAL" -> bins.filter { it.status == BinStatus.OPERATIONAL }
            else -> bins
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Worker Shift Hero Banner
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
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "👷 GREEN OPERATIONS SHIFT",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            RealTimeSyncBadge()
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Hello, ${currentSession.name.substringBefore(" ")}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Active Campus Route: ${currentSession.department.ifBlank { "Academic & Science Quad" }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f)
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = onNavigateToBins,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = SortItPrimary
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Inspect Bin Map", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = onNavigateToProfile,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("My Profile", fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        // Shift Live Stats Cards
        item {
            Text(
                text = "Collection Live Status",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                WorkerStatCard(
                    title = "Attention",
                    count = nearFullCount.toString(),
                    subtitle = "Near Full",
                    color = Color(0xFFF59E0B),
                    modifier = Modifier.weight(1f)
                )
                WorkerStatCard(
                    title = "Operational",
                    count = operationalCount.toString(),
                    subtitle = "Emptied & Clear",
                    color = Color(0xFF10B981),
                    modifier = Modifier.weight(1f)
                )
                WorkerStatCard(
                    title = "Fault / Fix",
                    count = maintenanceCount.toString(),
                    subtitle = "Maintenance",
                    color = Color(0xFFEF4444),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Shift Quick Actions (Incident Tickets, Clean-Up Drives, Carbon Calculator)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Field Operations Shortcuts",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .height(100.dp)
                            .clickable { onNavigateToTrack() },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFEA580C).copy(alpha = 0.15f),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.ConfirmationNumber, contentDescription = null, tint = Color(0xFFEA580C), modifier = Modifier.size(18.dp))
                                }
                            }
                            Column {
                                Text("Campus Tickets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("Resolve Reports", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .height(100.dp)
                            .clickable { onNavigateToDrives() },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = SortItPrimary.copy(alpha = 0.15f),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.VolunteerActivism, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                            Column {
                                Text("Clean Drives", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("LPU Campaigns", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }

                    Card(
                        modifier = Modifier
                            .weight(1f)
                            .height(100.dp)
                            .clickable { onNavigateToCalculator() },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF0284C7).copy(alpha = 0.15f),
                                modifier = Modifier.size(32.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Calculate, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(18.dp))
                                }
                            }
                            Column {
                                Text("Calculator", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("CO₂ Impact", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // Tasks Assigned by Administrator (Admin -> Worker Task Queue)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Assignment, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(20.dp))
                        Text(
                            text = "Admin Assigned Incident Tasks (${assignedTasks.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (assignedTasks.isNotEmpty()) {
                        Surface(
                            color = Color(0xFFEA580C).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "ACTION REQUIRED",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFEA580C),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "Report progress updates to Admin. Admin officially verifies and marks resolved.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (assignedTasks.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.CheckCircleOutline, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(24.dp))
                        Column {
                            Text("No Pending Admin Assigned Tasks", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            Text("All assigned incident tickets are clear. Keep campus bins operational below.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else {
            items(assignedTasks, key = { it.id }) { task ->
                WorkerAssignedTaskCard(
                    task = task,
                    onOpenTask = { onNavigateToComplaintDetail(task.id) },
                    onUpdateWorkState = { progress, state, note ->
                        scope.launch {
                            complaintRepository.updateWorkProgress(
                                complaintId = task.id,
                                progress = progress,
                                workState = state,
                                workerNote = note,
                                workerId = currentSession.userId,
                                workerName = currentSession.name,
                                reportedByUserId = task.reportedBy
                            )
                            Toast.makeText(context, "Work progress ($progress% - $state) updated for Admin & Student!", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }

        // Live Campus Bins to Manage
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Campus Bins Clearance List (${filteredBins.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onNavigateToGuide) {
                        Text("Streams Guide", color = SortItPrimary)
                    }
                }

                // Filter row for bin urgency
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedBinFilter == "ALL",
                        onClick = { selectedBinFilter = "ALL" },
                        label = { Text("All (${bins.size})", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = selectedBinFilter == "NEAR_FULL",
                        onClick = { selectedBinFilter = "NEAR_FULL" },
                        label = { Text("Near Full (${nearFullCount})", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFFF59E0B).copy(alpha = 0.2f),
                            selectedLabelColor = Color(0xFFB45309)
                        )
                    )
                    FilterChip(
                        selected = selectedBinFilter == "MAINTENANCE",
                        onClick = { selectedBinFilter = "MAINTENANCE" },
                        label = { Text("Fix (${maintenanceCount})", fontSize = 11.sp) }
                    )
                }
            }
        }

        if (filteredBins.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No bins match this filter", color = MaterialTheme.colorScheme.outline)
                }
            }
        } else {
            items(filteredBins) { bin ->
                WorkerBinActionCard(
                    bin = bin,
                    onMarkEmptied = {
                        scope.launch {
                            binRepository.updateBinStatus(bin.id, BinStatus.OPERATIONAL)
                            sessionManager.addEcoPoints(25)
                            Toast.makeText(context, "✅ ${bin.name} marked Emptied & Operational! +25 Eco Points.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onFlagFault = {
                        scope.launch {
                            binRepository.updateBinStatus(bin.id, BinStatus.MAINTENANCE)
                            Toast.makeText(context, "⚠️ Fault flagged on ${bin.name}. Sent to Admin for resolution.", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun WorkerStatCard(
    title: String,
    count: String,
    subtitle: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.height(108.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = count,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = color
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun WorkerBinActionCard(
    bin: CampusBin,
    onMarkEmptied: () -> Unit,
    onFlagFault: () -> Unit
) {
    val statusColor = when (bin.status) {
        BinStatus.OPERATIONAL -> Color(0xFF10B981)
        BinStatus.NEAR_FULL -> Color(0xFFF59E0B)
        BinStatus.MAINTENANCE -> Color(0xFFEF4444)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, statusColor.copy(alpha = 0.25f))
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bin.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${bin.buildingCode} • ${bin.locationDescription}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }

                Surface(
                    color = statusColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = when (bin.status) {
                            BinStatus.OPERATIONAL -> "OPERATIONAL"
                            BinStatus.NEAR_FULL -> "FILLED / FULL"
                            BinStatus.MAINTENANCE -> "MAINTENANCE"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Accepted streams chips (FlowRow wraps safely)
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                bin.acceptedCategories.take(4).forEach { cat ->
                    CategoryBadge(category = cat)
                }
                if (bin.acceptedCategories.size > 4) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "+${bin.acceptedCategories.size - 4} more",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            // Action Section: Worker can only mark emptied or flag fault; Admin resolves maintenance
            if (bin.status == BinStatus.MAINTENANCE) {
                Surface(
                    color = Color(0xFFEF4444).copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(16.dp))
                        Text(
                            text = "Station has a FAULT — Locked until verified & resolved by Admin",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFDC2626)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onMarkEmptied,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SortItPrimaryLight,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (bin.status == BinStatus.NEAR_FULL) "Mark Emptied" else "Clear Station", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onFlagFault,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = Color(0xFFEF4444)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Flag Fault",
                            fontSize = 12.sp,
                            color = Color(0xFFEF4444)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WorkerAssignedTaskCard(
    task: Complaint,
    onOpenTask: () -> Unit,
    onUpdateWorkState: (progress: Int, state: String, note: String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFEA580C).copy(alpha = 0.25f)),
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
                Surface(
                    color = Color(0xFFEA580C).copy(alpha = 0.12f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "TASK #${task.id.take(8).uppercase()}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFEA580C),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }

                Surface(
                    color = when (task.status) {
                        Status.IN_PROGRESS -> Color(0xFF0284C7).copy(alpha = 0.12f)
                        Status.RESOLVED -> Color(0xFF16A34A).copy(alpha = 0.12f)
                        else -> Color(0xFFF59E0B).copy(alpha = 0.12f)
                    },
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = task.status.name,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = when (task.status) {
                            Status.IN_PROGRESS -> Color(0xFF0284C7)
                            Status.RESOLVED -> Color(0xFF16A34A)
                            else -> Color(0xFFD97706)
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = task.issueType.name.replace("_", " ").lowercase().replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }

            // Live Work Progress & State Indicator for Admin & Student visibility
            if (task.workProgress > 0 || task.workState.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Work Done: ${task.workProgress}%",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (task.workProgress >= 100) Color(0xFF059669) else Color(0xFF0284C7)
                        )
                        if (task.workState.isNotBlank()) {
                            Surface(
                                color = if (task.workProgress >= 100) Color(0xFFECFDF5) else Color(0xFFE0F2FE),
                                shape = RoundedCornerShape(4.dp)
                            ) {
                                Text(
                                    text = task.workState,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (task.workProgress >= 100) Color(0xFF065F46) else Color(0xFF0369A1),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { task.workProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = if (task.workProgress >= 100) Color(0xFF10B981) else Color(0xFF0284C7),
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Place, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(16.dp))
                Text(
                    text = if (task.location.isNotBlank()) task.location else "LPU Campus Grounds",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Worker Power to Update State of Issue
            Text("Update Shift State (Notifies Admin & Student):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.outline)
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SuggestionChip(
                    onClick = { onUpdateWorkState(25, "Site Inspected", "Worker inspected site. Clearance started.") },
                    label = { Text("25% Inspected", fontSize = 11.sp) }
                )
                SuggestionChip(
                    onClick = { onUpdateWorkState(50, "Cleaning In Progress", "Worker actively sorting & clearing waste.") },
                    label = { Text("50% In Progress", fontSize = 11.sp) }
                )
                SuggestionChip(
                    onClick = { onUpdateWorkState(75, "Waste Diverted", "Waste gathered and diverted to proper bin.") },
                    label = { Text("75% Diverted", fontSize = 11.sp) }
                )
                SuggestionChip(
                    onClick = { onUpdateWorkState(100, "Cleaned & Sanitized", "Area fully sanitized. Ready for Admin inspection.") },
                    label = { Text("100% Sanitized", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                )
            }

            // Primary action: Open Task & Talk to Admin
            Button(
                onClick = onOpenTask,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary)
            ) {
                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Talk to Admin & Open Workspace", fontWeight = FontWeight.Bold)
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
