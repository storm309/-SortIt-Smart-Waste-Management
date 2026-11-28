@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.google.firebase.firestore.FirebaseFirestore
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
import com.sortit.app.data.RealTimeSyncBadge
import com.sortit.app.data.local.SessionManager
import com.sortit.app.ui.theme.SortItPrimary
import com.sortit.app.ui.theme.SortItPrimaryLight
import com.sortit.app.ui.theme.SortItSecondary
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

data class LeaderboardUser(
    val rank: Int,
    val name: String,
    val department: String,
    val points: Int,
    val badgesCount: Int,
    val isCurrentUser: Boolean = false
)

data class EcoBadge(
    val id: String,
    val title: String,
    val description: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val isUnlocked: Boolean,
    val color: Color
)

/**
 * Campus Sustainability Leaderboard & Green Champions Screen
 * Real-time university rankings, department competition & achievement badges
 */
@Composable
fun LeaderboardScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()

    var selectedTab by remember { mutableStateOf(0) } // 0: Individual, 1: Departments, 2: Badges

    var liveUsers by remember { mutableStateOf<List<LeaderboardUser>>(emptyList()) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        val firestore = FirebaseFirestore.getInstance()
        runCatching {
            val dummyNames = listOf("New Member", "Priya Nair", "Rahul Verma", "Simran Kaur", "Ananya Roy", "Vikramaditya Joshi", "Tanvi Deshmukh", "Karan Singhania")
            dummyNames.forEach { dummyName ->
                val docs = firestore.collection("users").whereEqualTo("name", dummyName).get().await()
                docs.documents.forEach { doc ->
                    runCatching { doc.reference.delete().await() }
                }
            }
            runCatching { firestore.collection("users").document("guest_student").delete().await() }
        }
    }

    DisposableEffect(currentSession.userId, currentSession.ecoScore) {
        val firestore = FirebaseFirestore.getInstance()

        val listener = firestore
            .collection("users")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    // Group and deduplicate by email or normalized name
                    val deduplicatedDocs = snapshot.documents
                        .filterNot { doc ->
                            val uid = doc.getString("uid") ?: doc.id
                            val name = doc.getString("name")?.trim() ?: ""
                            val email = doc.getString("email")?.trim() ?: ""
                            name.isBlank() ||
                                name.equals("New Member", ignoreCase = true) ||
                                name.contains("Priya", ignoreCase = true) ||
                                name.contains("Rahul", ignoreCase = true) ||
                                name.contains("Simran", ignoreCase = true) ||
                                name.contains("Ananya", ignoreCase = true) ||
                                name.contains("Vikram", ignoreCase = true) ||
                                name.contains("Tanvi", ignoreCase = true) ||
                                name.contains("Karan", ignoreCase = true) ||
                                uid.startsWith("guest_") ||
                                email.isBlank()
                        }
                        .groupBy { doc ->
                            val email = doc.getString("email")?.trim()?.lowercase().orEmpty()
                            val name = doc.getString("name")?.trim()?.lowercase().orEmpty()
                            if (email.isNotBlank()) "email:$email" else "name:$name"
                        }
                        .values
                        .map { docs -> docs.maxByOrNull { it.getLong("ecoScore") ?: 0L } ?: docs.first() }

                    val list = deduplicatedDocs.mapNotNull { doc ->
                        val uid = doc.getString("uid") ?: doc.id
                        val name = doc.getString("name")?.trim() ?: ""
                        val email = doc.getString("email")?.trim() ?: ""
                        val dept = doc.getString("department")?.takeIf { it.isNotBlank() } ?: "University Campus"
                        val points = (doc.getLong("ecoScore") ?: 100L).toInt()

                        LeaderboardUser(
                            rank = 1,
                            name = name,
                            department = dept,
                            points = points,
                            badgesCount = maxOf(1, points / 150),
                            isCurrentUser = uid == currentSession.userId || (email.isNotBlank() && email.equals(currentSession.email, ignoreCase = true))
                        )
                    }.sortedByDescending { it.points }
                     .mapIndexed { index, user -> user.copy(rank = index + 1) }

                    val isRealCurrentSession = currentSession.userId.isNotBlank() && 
                        !currentSession.userId.startsWith("guest_") && 
                        !currentSession.name.equals("New Member", ignoreCase = true) &&
                        currentSession.name.isNotBlank()

                    val finalList = if (isRealCurrentSession && list.none { it.isCurrentUser }) {
                        (list + LeaderboardUser(
                            rank = list.size + 1,
                            name = currentSession.name,
                            department = currentSession.department,
                            points = currentSession.ecoScore,
                            badgesCount = maxOf(1, currentSession.ecoScore / 150),
                            isCurrentUser = true
                        )).sortedByDescending { it.points }
                          .mapIndexed { index, user -> user.copy(rank = index + 1) }
                    } else {
                        list
                    }
                    liveUsers = finalList
                }
            }
        onDispose { listener.remove() }
    }

    val isRealCurrentSession = currentSession.userId.isNotBlank() && 
        !currentSession.userId.startsWith("guest_") && 
        !currentSession.name.equals("New Member", ignoreCase = true) &&
        currentSession.name.isNotBlank()

    val users = if (liveUsers.isNotEmpty()) liveUsers else {
        if (isRealCurrentSession) {
            listOf(
                LeaderboardUser(
                    rank = 1,
                    name = currentSession.name,
                    department = currentSession.department,
                    points = currentSession.ecoScore,
                    badgesCount = maxOf(1, currentSession.ecoScore / 150),
                    isCurrentUser = true
                )
            )
        } else emptyList()
    }

    val currentUserRank = users.indexOfFirst { it.isCurrentUser }.takeIf { it >= 0 }?.let { it + 1 }
    val rankHeroText = when {
        currentUserRank != null -> "Rank #$currentUserRank on Campus"
        users.isNotEmpty() -> "Top Campus Standing"
        else -> "Ready to Rank"
    }

    val nextTierTitle = when {
        currentSession.ecoScore >= 2000 -> "Max Rank Achieved"
        currentSession.ecoScore >= 1000 -> "Eco Legend (2000 pts)"
        currentSession.ecoScore >= 500 -> "Eco Master (1000 pts)"
        currentSession.ecoScore >= 200 -> "Green Champion (500 pts)"
        else -> "Eco Warrior (200 pts)"
    }

    val departments = remember(users) {
        users.groupBy { it.department }
            .map { (dept, userGroup) ->
                Pair(dept, userGroup.sumOf { it.points })
            }
            .sortedByDescending { it.second }
    }

    val badges = listOf(
        EcoBadge("b1", "Zero-Waste Starter", "Classified and segregated your first campus waste item", Icons.Default.Eco, currentSession.ecoScore >= 50, Color(0xFF10B981)),
        EcoBadge("b2", "Plastic Crusher", "Properly diverted single-use plastic bottles & tubs", Icons.Default.WaterDrop, currentSession.ecoScore >= 150, Color(0xFF0284C7)),
        EcoBadge("b3", "Compost Champion", "Deposited wet canteen food scraps in designated green bin", Icons.Default.Yard, currentSession.ecoScore >= 300, Color(0xFF16A34A)),
        EcoBadge("b4", "Tech Recycler", "Disposed of obsolete campus e-waste at Block 38 Hub", Icons.Default.Memory, currentSession.ecoScore >= 500, Color(0xFFEA580C)),
        EcoBadge("b5", "Paper Guardian", "Recycled assignment sheets & lab manual pages clean", Icons.Default.MenuBook, currentSession.ecoScore >= 750, Color(0xFF8B5CF6)),
        EcoBadge("b6", "Campus Eco Hero", "Surpassed 1,000 university sustainability points", Icons.Default.EmojiEvents, currentSession.ecoScore >= 1000, Color(0xFFEAB308))
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Champion Leaderboard",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1
                        )
                        Text(
                            text = "Campus Standings & Eco Ranks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    RealTimeSyncBadge(compact = true, modifier = Modifier.padding(end = 12.dp))
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // User Rank Hero Banner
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
                                Brush.linearGradient(listOf(SortItPrimaryLight, SortItPrimary, SortItSecondary))
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = "🏆 CAMPUS STANDING",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = rankHeroText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(Color.White),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = currentSession.name.take(1).uppercase(),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 24.sp,
                                        color = SortItPrimary
                                    )
                                }
                                Column {
                                    Text(
                                        text = currentSession.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${currentSession.ecoScore} Sustainability Points • ${maxOf(1, currentSession.ecoScore / 150)} Badges",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                }
                            }

                            val scoreTarget = maxOf(500, ((currentSession.ecoScore / 500) + 1) * 500)
                            val targetProgress = (currentSession.ecoScore.toFloat() / scoreTarget).coerceIn(0f, 1f)

                            // Points progression to next rank
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Next Tier: $nextTierTitle", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.9f))
                                    Text("${currentSession.ecoScore} / $scoreTarget pts", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold)
                                }
                                LinearProgressIndicator(
                                    progress = { targetProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = Color.White,
                                    trackColor = Color.White.copy(alpha = 0.3f)
                                )
                            }
                        }
                    }
                }
            }

            // Segmented Tabs
            item {
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = SortItPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp))
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Students", fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal) },
                        icon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Departments", fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal) },
                        icon = { Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text("Badges", fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal) },
                        icon = { Icon(Icons.Default.MilitaryTech, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }
            }

            // Tab 0: Individual Student Leaderboard
            if (selectedTab == 0) {
                // Top 3 Podium
                item {
                    PodiumView(topThree = users.take(3))
                }

                item {
                    Text(
                        text = "Campus Standings (${users.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                itemsIndexed(users) { _, user ->
                    LeaderboardUserRow(user = user)
                }
            }

            // Tab 1: Department Rankings
            if (selectedTab == 1) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Inter-Department Waste Diversion Cup",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "School rankings based on aggregated waste segregation compliance and clean recycling volume.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            val maxPoints = departments.maxOfOrNull { it.second }?.toFloat()?.coerceAtLeast(1f) ?: 1f

                            if (departments.isEmpty()) {
                                Text(
                                    text = "No department standings yet. As registered students sort waste and take eco-quizzes, university departments will compete here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.Gray,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            } else {
                                departments.forEachIndexed { index, dept ->
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                        Text(
                                            text = "#${index + 1} ${dept.first}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (index == 0) FontWeight.ExtraBold else FontWeight.SemiBold,
                                            color = if (index == 0) SortItPrimary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp),
                                            maxLines = 1,
                                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${dept.second} pts",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { dept.second / maxPoints },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = when (index) {
                                            0 -> Color(0xFFEAB308)
                                            1 -> Color(0xFF94A3B8)
                                            2 -> Color(0xFFD97706)
                                            else -> SortItPrimary
                                        },
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tab 2: Green Badges Shelf
            if (selectedTab == 2) {
                item {
                    Text(
                        text = "Your Eco-Achievements Shelf",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                itemsIndexed(badges) { _, badge ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (badge.isUnlocked) badge.color.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (badge.isUnlocked) badge.color.copy(alpha = 0.15f) else Color.LightGray.copy(alpha = 0.3f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = badge.icon,
                                    contentDescription = null,
                                    tint = if (badge.isUnlocked) badge.color else Color.Gray,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = badge.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (badge.isUnlocked) {
                                        Surface(
                                            color = Color(0xFF10B981).copy(alpha = 0.15f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = "UNLOCKED",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF047857),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = badge.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PodiumView(topThree: List<LeaderboardUser>) {
    if (topThree.isEmpty()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        when (topThree.size) {
            1 -> {
                // Single Leader (First place in center)
                Spacer(modifier = Modifier.weight(0.5f))
                PodiumPillar(user = topThree[0], rank = 1, height = 140.dp, color = Color(0xFFEAB308), medal = "🥇", modifier = Modifier.weight(1.2f))
                Spacer(modifier = Modifier.weight(0.5f))
            }
            2 -> {
                // Silver and Gold
                PodiumPillar(user = topThree[1], rank = 2, height = 110.dp, color = Color(0xFF94A3B8), medal = "🥈", modifier = Modifier.weight(1f))
                PodiumPillar(user = topThree[0], rank = 1, height = 140.dp, color = Color(0xFFEAB308), medal = "🥇", modifier = Modifier.weight(1f))
            }
            else -> {
                // Top 3 Podium: Silver #2, Gold #1, Bronze #3
                PodiumPillar(user = topThree[1], rank = 2, height = 110.dp, color = Color(0xFF94A3B8), medal = "🥈", modifier = Modifier.weight(1f))
                PodiumPillar(user = topThree[0], rank = 1, height = 140.dp, color = Color(0xFFEAB308), medal = "🥇", modifier = Modifier.weight(1f))
                PodiumPillar(user = topThree[2], rank = 3, height = 90.dp, color = Color(0xFFD97706), medal = "🥉", modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun PodiumPillar(
    user: LeaderboardUser,
    rank: Int,
    height: androidx.compose.ui.unit.Dp,
    color: Color,
    medal: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(medal, fontSize = 22.sp)
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = user.name.take(1).uppercase(),
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
        Text(
            text = user.name.substringBefore(" "),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Text(
            text = "${user.points} pts",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(height),
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            color = color.copy(alpha = 0.15f),
            border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.4f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = color
                )
            }
        }
    }
}

@Composable
fun LeaderboardUserRow(user: LeaderboardUser) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (user.isCurrentUser) SortItPrimary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = if (user.isCurrentUser) androidx.compose.foundation.BorderStroke(1.5.dp, SortItPrimary) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "#${user.rank}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = when (user.rank) {
                    1 -> Color(0xFFEAB308)
                    2 -> Color(0xFF94A3B8)
                    3 -> Color(0xFFD97706)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.width(32.dp)
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(SortItPrimary.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = user.name.take(1).uppercase(),
                    fontWeight = FontWeight.Bold,
                    color = SortItPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = user.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (user.isCurrentUser) {
                        Surface(color = SortItPrimary, shape = RoundedCornerShape(4.dp)) {
                            Text("YOU", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                        }
                    }
                }
                Text(
                    text = user.department,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${user.points} pts",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = SortItPrimary
                )
                Text(
                    text = "${user.badgesCount} badges",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.Gray,
                    fontSize = 10.sp
                )
            }
        }
    }
}
