package com.sortit.app.ui.screens

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sortit.app.data.RealTimeSyncBadge
import com.sortit.app.data.local.SortItDatabase
import com.sortit.app.data.local.entity.WasteRecordEntity
import com.sortit.app.data.repository.CampusBinRepositoryImpl
import com.sortit.app.data.repository.WasteRepository
import com.sortit.app.data.repository.WasteRepositoryImpl
import com.sortit.app.model.WasteCategory
import com.sortit.app.ui.components.CampusStatCard
import com.sortit.app.ui.components.CategoryBadge
import com.sortit.app.data.local.SessionManager
import com.sortit.app.model.UserRole
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItPrimaryLight
import com.sortit.app.ui.theme.SortItSecondary

/**
 * SortIt Home Dashboard Screen
 * Main landing dashboard showing personalized eco metrics, quick actions, and recent activity.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onNavigateToScan: () -> Unit,
    onNavigateToGuide: (WasteCategory?) -> Unit,
    onNavigateToLocator: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToLeaderboard: () -> Unit = {},
    onNavigateToQuiz: () -> Unit = {},
    onNavigateToReport: () -> Unit = {},
    onNavigateToTrack: () -> Unit = {},
    onNavigateToCalculator: () -> Unit = {},
    onNavigateToDrives: () -> Unit = {}
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()
    val repository: WasteRepository = remember {
        WasteRepositoryImpl(SortItDatabase.getDatabase(context).wasteRecordDao())
    }
    val binRepository = remember {
        CampusBinRepositoryImpl.getInstance(SortItDatabase.getDatabase(context).campusBinDao())
    }
    val liveBins by binRepository.allBinsFlow.collectAsState(initial = emptyList())

    val allRecords by repository.allRecordsFlow.collectAsState(initial = emptyList())

    val userRecords = remember(allRecords, currentSession.userId, currentSession.email) {
        val uid = currentSession.userId.trim()
        val email = currentSession.email.trim()
        allRecords.filter { r ->
            (uid.isNotBlank() && r.userId == uid) ||
            (email.isNotBlank() && r.userEmail.equals(email, ignoreCase = true))
        }
    }
    val userRecordCount = userRecords.size
    val userRecentRecords = remember(userRecords) {
        userRecords.take(5)
    }
    val todayTip = remember { repository.getTodayTip() }

    val animatedCount by animateIntAsState(
        targetValue = userRecordCount,
        animationSpec = spring(dampingRatio = 0.7f),
        label = "countAnim"
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero Sustainability Banner & AI Scan CTA
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth(),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(SortItPrimaryLight, SortItPrimary, SortItSecondary)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color.White.copy(alpha = 0.2f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Eco,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "SortIt • LPU Campus",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            RealTimeSyncBadge()
                        }

                        Text(
                            text = "Sort Smarter, Waste Less.",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            fontSize = 22.sp,
                            lineHeight = 28.sp
                        )

                        Text(
                            text = "AI waste segregation & locator for LPU campus quads, Uni-Mall & hostels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFE8F5E9)
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        Button(
                            onClick = onNavigateToScan,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = SortItPrimary
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 3.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Identify Waste (AI Camera)",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Live Campus Sustainability Impact Stats
        item {
            Text(
                text = "Your Segregation Impact",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CampusStatCard(
                    title = "Items Sorted",
                    value = animatedCount,
                    subtitle = "diverted from landfill",
                    color = SortItPrimary,
                    icon = Icons.Outlined.Eco,
                    modifier = Modifier.weight(1f)
                )
                CampusStatCard(
                    title = "Campus Bins",
                    value = liveBins.size,
                    subtitle = "monitored stations",
                    color = SortItSecondary,
                    icon = Icons.Default.Place,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Campus Green Hub Quick Actions (Champions, Eco Quiz, Calculator, Clean Drives, Report Bin, Track Tickets)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Campus Green Hub",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                // Row 1: Champions, Eco Quiz, Calculator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeQuickActionCard(
                        title = "Champions",
                        subtitle = "Leaderboard",
                        icon = Icons.Default.EmojiEvents,
                        color = Color(0xFFEAB308),
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToLeaderboard
                    )
                    HomeQuickActionCard(
                        title = "Eco Quiz",
                        subtitle = "+50 Points",
                        icon = Icons.Default.Quiz,
                        color = Color(0xFF0284C7),
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToQuiz
                    )
                    HomeQuickActionCard(
                        title = "Calculator",
                        subtitle = "Carbon Impact",
                        icon = Icons.Default.Calculate,
                        color = Color(0xFF16A34A),
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToCalculator
                    )
                }

                // Row 2: Clean Drives, Report Bin, Track Tickets
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeQuickActionCard(
                        title = "Clean Drives",
                        subtitle = "Volunteer",
                        icon = Icons.Default.VolunteerActivism,
                        color = SortItPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToDrives
                    )
                    HomeQuickActionCard(
                        title = if (currentSession.role == UserRole.STUDENT) "Report Bin" else "Incident Desk",
                        subtitle = if (currentSession.role == UserRole.STUDENT) "Overflow / Fix" else "Live Tickets",
                        icon = if (currentSession.role == UserRole.STUDENT) Icons.Default.ReportProblem else Icons.AutoMirrored.Filled.ListAlt,
                        color = Color(0xFFEA580C),
                        modifier = Modifier.weight(1f),
                        onClick = if (currentSession.role == UserRole.STUDENT) onNavigateToReport else onNavigateToTrack
                    )
                    HomeQuickActionCard(
                        title = "My Tickets",
                        subtitle = "Live Tracking",
                        icon = Icons.AutoMirrored.Filled.ListAlt,
                        color = Color(0xFF7C3AED),
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToTrack
                    )
                }
            }
        }

        // Responsive Waste Categories Grid (Wrapped with FlowRow to eliminate truncation)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Waste Categories",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                TextButton(
                    onClick = { onNavigateToGuide(null) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("View Guide", color = SortItPrimary, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(16.dp))
                }
            }
        }
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                WasteCategory.entries.forEach { category ->
                    val color = Color(category.hexColor)
                    Surface(
                        modifier = Modifier.clickable { onNavigateToGuide(category) },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.25f)),
                        shadowElevation = 1.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(modifier = Modifier.size(8.dp).background(color, CircleShape))
                            Text(
                                text = category.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Daily Campus Eco Tip & Student Challenge
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, SortItPrimary.copy(alpha = 0.15f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(SortItPrimary.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                tint = SortItPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "Daily Eco Tip & Student Challenge",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = SortItPrimary
                        )
                    }

                    Text(
                        text = todayTip.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = todayTip.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFFB74D).copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFF57C00), modifier = Modifier.size(16.dp))
                            Text(
                                text = "Challenge: ${todayTip.challenge}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Quick Navigation Shortcuts (Bins & History)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedCard(
                    onClick = onNavigateToLocator,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SortItSecondary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Map, contentDescription = null, tint = SortItSecondary, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Campus Bins",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                "Find nearest",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                OutlinedCard(
                    onClick = onNavigateToHistory,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SortItPrimary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.History, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "History",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                "Review items",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Recent Scans for Current Logged-in User
        if (userRecentRecords.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent Classifications",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onNavigateToHistory) {
                        Text("See All", color = SortItPrimary)
                    }
                }
            }
            items(userRecentRecords, key = { it.id }) { record ->
                RecentScanCard(record = record)
            }
        }
    }
}

@Composable
fun RecentScanCard(record: WasteRecordEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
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
                    .size(48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(record.confirmedCategory.hexColor).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                if (record.imageUri.isNotEmpty()) {
                    AsyncImage(
                        model = record.imageUri,
                        contentDescription = "Waste photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        Icons.Default.Recycling,
                        contentDescription = null,
                        tint = Color(record.confirmedCategory.hexColor)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.detectedLabel.ifBlank { record.confirmedCategory.displayName },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${record.confirmedCategory.binColorName} • ${(record.confidence * 100).toInt()}% match",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CategoryBadge(category = record.confirmedCategory)
        }
    }
}

@Composable
fun HomeQuickActionCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.Gray,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
    }
}