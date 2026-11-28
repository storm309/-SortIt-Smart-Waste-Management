package com.sortit.app.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Recycling
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.sortit.app.data.local.SessionManager
import com.sortit.app.data.local.SortItDatabase
import com.sortit.app.data.local.entity.WasteRecordEntity
import com.sortit.app.data.repository.WasteRepositoryImpl
import com.sortit.app.model.UserRole
import com.sortit.app.model.WasteCategory
import com.sortit.app.ui.components.CategoryBadge
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItSecondary
import com.sortit.app.ui.viewmodel.HistoryUiState
import com.sortit.app.ui.viewmodel.HistoryViewModel
import com.google.firebase.auth.FirebaseAuth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Waste Sorting History & Personal Sustainability Analytics
 * Displays personal or campus-wide waste sorting history based on user role.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    customViewModel: HistoryViewModel? = null
) {
    val context = LocalContext.current.applicationContext as android.app.Application
    val viewModel: HistoryViewModel = customViewModel ?: viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                val db = SortItDatabase.getDatabase(context)
                val repo = WasteRepositoryImpl(db.wasteRecordDao())
                return HistoryViewModel(context, repo) as T
            }
        }
    )
    val uiState by viewModel.uiState.collectAsState()
    var recordToDelete by remember { mutableStateOf<WasteRecordEntity?>(null) }
    val dateFormatter = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()
    val authUser = FirebaseAuth.getInstance().currentUser
    val currentUserId = remember(currentSession.userId, currentSession.email) {
        if (authUser != null && authUser.email?.trim().equals(currentSession.email.trim(), ignoreCase = true)) {
            authUser.uid
        } else {
            currentSession.userId
        }
    }

    LaunchedEffect(currentSession.role, currentUserId, currentSession.email) {
        viewModel.setUserContext(currentSession.role, currentUserId, currentSession.email)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Sorting History",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                val subtitleText = when (uiState.userRole) {
                    UserRole.STUDENT -> "${uiState.totalCount} items sorted by you"
                    UserRole.WORKER -> "${uiState.totalCount} campus sorting records (Read-only)"
                    UserRole.ADMIN -> "${uiState.totalCount} campus sorting records (Admin Control)"
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    color = SortItPrimary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "${uiState.diversionRatePercent}% Diversion",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = SortItPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                IconButton(
                    onClick = { exportAuditReport(context, uiState) },
                    colors = IconButtonDefaults.iconButtonColors(containerColor = SortItPrimary.copy(alpha = 0.1f))
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Export Audit Report",
                        tint = SortItPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Category Filter Chips
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                FilterChip(
                    selected = uiState.selectedFilterCategory == null,
                    onClick = { viewModel.setFilterCategory(null) },
                    label = { Text("All (${uiState.totalCount})") }
                )
            }
            items(WasteCategory.entries) { cat ->
                val count = uiState.categoryCounts[cat] ?: 0
                FilterChip(
                    selected = uiState.selectedFilterCategory == cat,
                    onClick = {
                        viewModel.setFilterCategory(
                            if (uiState.selectedFilterCategory == cat) null else cat
                        )
                    },
                    label = { Text("${cat.displayName} ($count)") }
                )
            }
        }

        // History Records List
        if (uiState.records.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Outlined.History,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = Color.Gray
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "No sorting records yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Items identified using the AI Camera will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(uiState.records, key = { it.id }) { record ->
                    HistoryItemCard(
                        record = record,
                        dateText = dateFormatter.format(Date(record.timestamp)),
                        canDelete = uiState.canDelete,
                        showLoggerInfo = (uiState.userRole != UserRole.STUDENT),
                        onDeleteClick = { recordToDelete = record }
                    )
                }
            }
        }
    }

    // Delete confirmation dialog (Admin only)
    if (uiState.canDelete && recordToDelete != null) {
        val record = recordToDelete!!
        AlertDialog(
            onDismissRequest = { recordToDelete = null },
            title = { Text("Delete Log Entry?") },
            text = {
                Text("Remove '${record.detectedLabel.ifBlank { record.confirmedCategory.displayName }}' from database audit logs?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteRecord(record)
                        recordToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { recordToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun HistoryItemCard(
    record: WasteRecordEntity,
    dateText: String,
    canDelete: Boolean = false,
    showLoggerInfo: Boolean = false,
    onDeleteClick: () -> Unit = {}
) {
    val categoryColor = Color(record.confirmedCategory.hexColor)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(categoryColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (record.imageUri.isNotEmpty()) {
                    AsyncImage(
                        model = record.imageUri,
                        contentDescription = "Logged item",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        Icons.Outlined.Recycling,
                        contentDescription = null,
                        tint = categoryColor,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = record.detectedLabel.ifBlank { record.confirmedCategory.displayName },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(6.dp))
                    CategoryBadge(category = record.confirmedCategory)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${record.confirmedCategory.binColorName} • ${(record.confidence * 100).toInt()}% match",
                    style = MaterialTheme.typography.bodySmall,
                    color = categoryColor,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
                if (record.notes.isNotEmpty()) {
                    Text(
                        text = record.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (showLoggerInfo && (record.userName.isNotBlank() || record.userEmail.isNotBlank())) {
                    Text(
                        text = "Sorted by: ${record.userName.ifBlank { record.userEmail }}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SortItPrimary
                    )
                }
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray
                )
            }

            if (canDelete) {
                IconButton(onClick = onDeleteClick) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

fun exportAuditReport(context: Context, uiState: HistoryUiState) {
    val report = buildString {
        appendLine("=========================================")
        appendLine("      SORTIT • CAMPUS WASTE AUDIT REPORT ")
        appendLine("      Lovely Professional University (LPU)")
        appendLine("=========================================")
        appendLine("Generated: ${SimpleDateFormat("dd MMMM yyyy, hh:mm a", Locale.getDefault()).format(Date())}")
        appendLine("Total Items Categorized: ${uiState.totalCount}")
        appendLine("Campus Diversion Rate: ${uiState.diversionRatePercent}%\n")
        appendLine("--- WASTE STREAM BREAKDOWN ---")
        uiState.categoryCounts.forEach { (cat, count) ->
            val pct = if (uiState.totalCount > 0) ((count.toFloat() / uiState.totalCount) * 100).toInt() else 0
            appendLine("• ${cat.displayName}: $count items ($pct%)")
        }
        appendLine("\n--- RECENT WASTE LOGS (${uiState.records.size}) ---")
        val sdf = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        uiState.records.forEachIndexed { i, r ->
            appendLine("${i + 1}. [${sdf.format(Date(r.timestamp))}] ${r.confirmedCategory.displayName} - ${r.detectedLabel} (${(r.confidence * 100).toInt()}% conf)${if (r.notes.isNotBlank()) " | Note: ${r.notes}" else ""}")
        }
        appendLine("\n=========================================")
        appendLine("SortIt: Smart Campus Sustainability")
        appendLine("=========================================")
    }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "SortIt Campus Waste Audit Report")
        putExtra(Intent.EXTRA_TEXT, report)
    }
    val shareIntent = Intent.createChooser(sendIntent, "Export Waste Audit Report")
    shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(shareIntent)
}
