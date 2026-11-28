@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class
)
package com.sortit.app.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.sortit.app.data.ComplaintRepository
import com.sortit.app.data.local.SessionManager
import com.sortit.app.data.local.SortItDatabase
import com.sortit.app.data.local.entity.CampusWorkerEntity
import com.sortit.app.data.models.Status
import com.sortit.app.data.models.TicketMessage
import com.sortit.app.data.repository.CampusWorkerRepositoryImpl
import com.sortit.app.model.UserRole
import com.sortit.app.ui.components.CustomRatingBar
import com.sortit.app.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import java.util.regex.Pattern

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComplaintDetailScreen(
    complaintId: String,
    navController: androidx.navigation.NavHostController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ComplaintRepository() }
    val sessionManager = remember { SessionManager.getInstance(context) }
    val currentSession by sessionManager.currentSession.collectAsState()
    val firestore = remember { com.google.firebase.firestore.FirebaseFirestore.getInstance() }

    val allComplaints by repo.getAllComplaints().collectAsState(initial = emptyList())
    val complaint = allComplaints.find { it.id == complaintId }
    val ticketMessages by repo.getTicketMessages(complaintId).collectAsState(initial = emptyList())

    val workerRepo = remember {
        CampusWorkerRepositoryImpl(SortItDatabase.getDatabase(context).campusWorkerDao())
    }
    val campusWorkers: List<CampusWorkerEntity> by workerRepo.allWorkersFlow.collectAsState(initial = emptyList())

    var rating by remember { mutableIntStateOf(0) }
    var assignedEmployeeName by remember { mutableStateOf("") }
    var studentName by remember { mutableStateOf("") }
    var isLoadingEmployee by remember { mutableStateOf(false) }

    // Student input state
    var studentMessageText by remember { mutableStateOf("") }
    var isStudentQuestion by remember { mutableStateOf(true) }

    // Worker input state
    var workerUpdateText by remember { mutableStateOf("") }
    var workerDirectMessageText by remember { mutableStateOf("") }
    var selectedWorkerQuickAction by remember { mutableStateOf("") }
    var workerProgressPercent by remember { mutableStateOf(complaint?.workProgress?.takeIf { it > 0 } ?: 25) }
    var workerStateSelected by remember { mutableStateOf(complaint?.workState?.ifBlank { "Site Inspected" } ?: "Site Inspected") }

    // Admin input state (Default to student so queries stay strictly between Student & Admin)
    var adminMessageText by remember { mutableStateOf("") }
    var adminRecipientRole by remember { mutableStateOf("student") } // "student", "worker"
    var adminChatTab by remember { mutableIntStateOf(0) } // 0: All, 1: Student Chat, 2: Worker Chat
    var showCloseDialog by remember { mutableStateOf(false) }
    var closeResolutionNote by remember { mutableStateOf("") }
    var showAssignWorkerDialog by remember { mutableStateOf(false) }

    var isSubmitting by remember { mutableStateOf(false) }

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()) }

    // Image loading
    val imageUri = complaint?.imageUri ?: ""
    val properUri = remember(imageUri) {
        when {
            imageUri.startsWith("content://") || imageUri.startsWith("file://") -> imageUri
            imageUri.isNotEmpty() && File(imageUri).exists() -> "file://$imageUri"
            else -> imageUri
        }
    }
    val isFileOrContent = properUri.startsWith("content://") || properUri.startsWith("file://")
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

    LaunchedEffect(complaint?.assignedTo) {
        if (complaint?.assignedTo != null) {
            isLoadingEmployee = true
            try {
                val worker = campusWorkers.find { it.id == complaint.assignedTo }
                if (worker != null) {
                    assignedEmployeeName = worker.name
                } else {
                    val doc = firestore.collection("users").document(complaint.assignedTo!!).get().await()
                    assignedEmployeeName = doc.getString("name") ?: "Campus Staff"
                }
            } catch (_: Exception) {
                assignedEmployeeName = "Assigned Worker"
            }
            isLoadingEmployee = false
        }
    }

    LaunchedEffect(complaint?.reportedBy) {
        val uid = complaint?.reportedBy ?: ""
        if (uid.isNotBlank()) {
            try {
                val doc = firestore.collection("users").document(uid).get().await()
                studentName = doc.getString("name") ?: "Student"
            } catch (_: Exception) {
                studentName = "Student"
            }
        }
    }

    LaunchedEffect(complaint?.rating) {
        if (complaint != null) {
            rating = complaint.rating
        }
    }

    if (complaint == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = SortItPrimary)
        }
        return
    }

    val isStudentOwner = complaint.reportedBy == currentSession.userId ||
            (complaint.userEmail.isNotBlank() && complaint.userEmail.equals(currentSession.email, ignoreCase = true)) ||
            (com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.let {
                (it.email?.trim()?.equals(complaint.userEmail.trim(), ignoreCase = true) == true) ||
                (it.email?.trim()?.equals(currentSession.email.trim(), ignoreCase = true) == true && it.uid == complaint.reportedBy)
            } == true)

    if (currentSession.role == UserRole.STUDENT && !isStudentOwner) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Private Incident Ticket", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { navController.popBackStack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(64.dp),
                        tint = MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = "Access Restricted",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "This incident ticket was submitted by another member of campus. To maintain privacy and confidentiality, only the reporter and assigned staff can view this ticket.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    Button(
                        onClick = { navController.popBackStack() },
                        colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary)
                    ) {
                        Text("Return to My Submissions")
                    }
                }
            }
        }
        return
    }

    fun openMap(locationString: String) {
        if (locationString.isBlank()) return
        val numbers = Pattern.compile("[-+]?\\d*\\.?\\d+").toRegex().findAll(locationString).toList()
        if (numbers.size < 2) {
            Toast.makeText(context, "Location coordinates: $locationString", Toast.LENGTH_SHORT).show()
            return
        }
        val lat = numbers[0].value
        val lng = numbers[1].value
        try {
            val geoUri = Uri.parse("geo:$lat,$lng?q=$lat,$lng")
            val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).setPackage("com.google.android.apps.maps")
            if (mapsIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapsIntent)
                return
            }
        } catch (_: Exception) {}
        try {
            val webUri = Uri.parse("https://www.google.com/maps?q=$lat,$lng")
            val webIntent = Intent(Intent.ACTION_VIEW, webUri)
            context.startActivity(Intent.createChooser(webIntent, "Open map"))
        } catch (_: Exception) {}
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Ticket #${complaint.id.take(8)}",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = when (complaint.status) {
                            Status.SUBMITTED -> Color(0xFFEFF6FF)
                            Status.IN_PROGRESS -> Color(0xFFFFFBEB)
                            Status.RESOLVED -> Color(0xFFECFDF5)
                        },
                        modifier = Modifier.padding(end = 12.dp)
                    ) {
                        Text(
                            text = complaint.status.name.replace("_", " "),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = when (complaint.status) {
                                Status.SUBMITTED -> Color(0xFF2563EB)
                                Status.IN_PROGRESS -> Color(0xFFD97706)
                                Status.RESOLVED -> Color(0xFF059669)
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Photo header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isFileOrContent -> {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(properUri).crossfade(true).build(),
                            contentDescription = "Incident photo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    base64Bitmap != null -> {
                        Image(
                            bitmap = base64Bitmap!!.asImageBitmap(),
                            contentDescription = "Incident photo",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("No Photo Provided", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                }
            }

            // Ticket Overview Card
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
                        Text(
                            text = complaint.issueType.name.replace("_", " "),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = SortItPrimary
                        )
                        Text(
                            text = dateFormat.format(Date(complaint.dateTime)),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray
                        )
                    }

                    Text(
                        text = complaint.description.ifBlank { "No description provided." },
                        style = MaterialTheme.typography.bodyMedium
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(18.dp))
                            Text(
                                text = complaint.location.ifBlank { "LPU Campus Zone" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (complaint.location.contains("Lat:")) {
                            TextButton(
                                onClick = { openMap(complaint.location) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Map", fontSize = 12.sp, color = SortItPrimary)
                            }
                        }
                    }

                    // Assigned Worker Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Engineering, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                            Text(
                                text = if (complaint.assignedTo.isNullOrBlank()) "Unassigned" else "Worker: $assignedEmployeeName",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (currentSession.role == UserRole.ADMIN) {
                            TextButton(
                                onClick = { showAssignWorkerDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(if (complaint.assignedTo.isNullOrBlank()) "Assign Worker" else "Reassign", fontSize = 12.sp, color = SortItPrimary)
                            }
                        }
                    }

                    if (!complaint.resolutionNote.isNullOrBlank()) {
                        Surface(
                            color = Color(0xFFECFDF5),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                                Column {
                                    Text("Resolution Note:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(0xFF047857))
                                    Text(complaint.resolutionNote!!, style = MaterialTheme.typography.bodySmall, color = Color(0xFF065F46))
                                }
                            }
                        }
                    }
                }
            }

            // ==========================================
            // Live Work State & Progress Indicator Card
            // ==========================================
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Engineering, contentDescription = null, tint = SortItPrimary)
                            Text(
                                text = "Field Work State & Completion",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            color = when {
                                complaint.status == Status.RESOLVED -> Color(0xFF16A34A).copy(alpha = 0.12f)
                                complaint.workProgress >= 100 -> Color(0xFF0284C7).copy(alpha = 0.12f)
                                complaint.workProgress > 0 -> Color(0xFFD97706).copy(alpha = 0.12f)
                                else -> Color.Gray.copy(alpha = 0.12f)
                            },
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = when {
                                    complaint.status == Status.RESOLVED -> "RESOLVED & CLOSED"
                                    complaint.workProgress >= 100 -> "WORK DONE (100%)"
                                    complaint.workProgress > 0 -> "${complaint.workProgress}% IN PROGRESS"
                                    else -> "PENDING INSPECTION"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    complaint.status == Status.RESOLVED -> Color(0xFF16A34A)
                                    complaint.workProgress >= 100 -> Color(0xFF0284C7)
                                    complaint.workProgress > 0 -> Color(0xFFD97706)
                                    else -> Color.Gray
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { complaint.workProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = when {
                            complaint.status == Status.RESOLVED -> Color(0xFF16A34A)
                            complaint.workProgress >= 100 -> Color(0xFF0284C7)
                            else -> Color(0xFFD97706)
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (complaint.workState.isNotBlank()) "State: ${complaint.workState}" else "Status: Waiting for field worker inspection",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${complaint.workProgress}% Done",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (complaint.workProgress >= 100 && complaint.status != Status.RESOLVED) {
                        Surface(
                            color = Color(0xFFEFF6FF),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.PendingActions, contentDescription = null, tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Worker completed on-site tasks (100%). Awaiting Sustainability Administrator final verification and ticket closure.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF1E40AF),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // ==========================================
            // Role-Private Communication & Live Updates Thread
            // Enforces: No one sees chats of the other two roles
            // ==========================================
            val visibleMessages = remember(ticketMessages, currentSession.role, currentSession.userId, adminChatTab) {
                ticketMessages.filter { msg ->
                    val myRole = currentSession.role
                    val senderRoleLower = msg.senderRole.lowercase().trim()
                    val recipientRoleLower = msg.recipientRole.lowercase().trim()

                    // Strict channel classification:
                    // 1) Student Channel: message from student, OR admin directed to student
                    val isStudentChannel = senderRoleLower == "student" || recipientRoleLower == "student"
                    // 2) Worker Channel: message from worker, OR admin directed to worker
                    val isWorkerChannel = senderRoleLower == "worker" || recipientRoleLower == "worker"

                    when (myRole) {
                        UserRole.ADMIN -> {
                            when (adminChatTab) {
                                1 -> isStudentChannel
                                2 -> isWorkerChannel
                                else -> true
                            }
                        }
                        UserRole.STUDENT -> {
                            // STUDENT MUST NEVER SEE ANY WORKER MESSAGES OR NOTES
                            if (isWorkerChannel) {
                                false
                            } else {
                                isStudentChannel || (senderRoleLower == "admin" && recipientRoleLower != "worker")
                            }
                        }
                        UserRole.WORKER -> {
                            // WORKER MUST NEVER SEE ANY STUDENT MESSAGES OR INQUIRIES
                            if (isStudentChannel) {
                                false
                            } else {
                                isWorkerChannel || (senderRoleLower == "admin" && recipientRoleLower == "worker")
                            }
                        }
                    }
                }
            }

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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Forum, contentDescription = null, tint = SortItPrimary)
                            Text(
                                text = when (currentSession.role) {
                                    UserRole.STUDENT -> "Direct Chat with Admin"
                                    UserRole.WORKER -> "Staff Direct Chat with Admin"
                                    UserRole.ADMIN -> "Incident Inquiries & Direct Chats"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            color = SortItPrimary.copy(alpha = 0.12f),
                            shape = CircleShape
                        ) {
                            Text(
                                text = "${visibleMessages.size}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = SortItPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }

                    // Role-specific privacy notices and Admin channel switcher
                    if (currentSession.role == UserRole.ADMIN) {
                        val studentMsgCount = ticketMessages.count { it.senderRole.equals("student", true) || it.recipientRole.equals("student", true) }
                        val workerMsgCount = ticketMessages.count { it.senderRole.equals("worker", true) || it.recipientRole.equals("worker", true) }
                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = adminChatTab == 0,
                                onClick = { adminChatTab = 0 },
                                label = { Text("All (${ticketMessages.size})", fontSize = 11.sp, fontWeight = if (adminChatTab == 0) FontWeight.Bold else FontWeight.Normal) }
                            )
                            FilterChip(
                                selected = adminChatTab == 1,
                                onClick = { adminChatTab = 1 },
                                label = { Text("🎓 Student Chat ($studentMsgCount)", fontSize = 11.sp, fontWeight = if (adminChatTab == 1) FontWeight.Bold else FontWeight.Normal) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SortItPrimary.copy(alpha = 0.15f))
                            )
                            FilterChip(
                                selected = adminChatTab == 2,
                                onClick = { adminChatTab = 2 },
                                label = { Text("👷 Worker Chat ($workerMsgCount)", fontSize = 11.sp, fontWeight = if (adminChatTab == 2) FontWeight.Bold else FontWeight.Normal) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFD97706).copy(alpha = 0.15f))
                            )
                        }
                    } else if (currentSession.role == UserRole.STUDENT) {
                        Surface(
                            color = SortItPrimary.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Confidential Channel: Only you and Sustainability Administrators can view this chat. Field workers cannot access it.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SortItPrimary
                                )
                            }
                        }
                    } else if (currentSession.role == UserRole.WORKER) {
                        Surface(
                            color = Color(0xFFD97706).copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Staff Channel: Only Green Field Staff and Campus Admins can view this chat. Students cannot access it.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }
                    }

                    if (visibleMessages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No inquiries or updates logged yet. Ask questions or post updates below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.Gray,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            visibleMessages.forEach { msg ->
                                val roleColor = when (msg.senderRole.lowercase()) {
                                    "admin" -> Color(0xFF7C3AED)
                                    "worker" -> Color(0xFFD97706)
                                    else -> SortItPrimary
                                }
                                val roleBadge = when (msg.senderRole.lowercase()) {
                                    "admin" -> "🛡️ Admin"
                                    "worker" -> "👷 Green Staff"
                                    else -> "🎓 Student"
                                }

                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = roleColor.copy(alpha = 0.08f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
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
                                                modifier = Modifier.weight(1f, fill = false)
                                            ) {
                                                Surface(
                                                    color = roleColor,
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = roleBadge,
                                                        color = Color.White,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                Text(
                                                    text = msg.senderName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                                )
                                                val targetDisplayName = if (msg.recipientName.isNotBlank()) msg.recipientName else when (msg.recipientRole.lowercase()) {
                                                    "student" -> if (studentName.isNotBlank()) studentName else "Student"
                                                    "worker" -> if (assignedEmployeeName.isNotBlank()) assignedEmployeeName else "Worker"
                                                    "admin" -> "Admin"
                                                    else -> "All"
                                                }
                                                Surface(
                                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "➔ To: $targetDisplayName",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        fontSize = 10.sp,
                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }

                                            if (msg.isQuestion) {
                                                Surface(
                                                    color = Color(0xFFFEF3C7),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = "❓ Question",
                                                        color = Color(0xFFB45309),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }

                                        Text(
                                            text = msg.message,
                                            style = MaterialTheme.typography.bodyMedium
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (msg.statusUpdate != null) {
                                                val isResolved = complaint.status == Status.RESOLVED
                                                val displayStatus = if (isResolved) "RESOLVED" else msg.statusUpdate.replace("_", " ")
                                                val statusDisplayColor = if (isResolved) Color(0xFF059669) else roleColor
                                                Surface(
                                                    color = statusDisplayColor.copy(alpha = 0.12f),
                                                    shape = RoundedCornerShape(4.dp)
                                                ) {
                                                    Text(
                                                        text = "Status: $displayStatus",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = statusDisplayColor,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            } else {
                                                Spacer(Modifier.width(1.dp))
                                            }
                                            Text(
                                                text = dateFormat.format(Date(msg.timestamp)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.Gray,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ==========================================
            // Role-Specific Action Panels
            // ==========================================

            // 1. STUDENT ACTION PANEL (Ask Question / Send Message)
            if (currentSession.role == UserRole.STUDENT) {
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
                        Text(
                            text = "Ask Question or Message Sustainability Admin",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            color = SortItPrimary.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = SortItPrimary, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Confidential: Messages sent here are strictly visible to Sustainability Administrators only. Field workers cannot view this chat.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SortItPrimary
                                )
                            }
                        }
                        OutlinedTextField(
                            value = studentMessageText,
                            onValueChange = { studentMessageText = it },
                            placeholder = { Text("Ask Admin a question or provide incident details...") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            minLines = 2
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = isStudentQuestion,
                                onCheckedChange = { isStudentQuestion = it }
                            )
                            Text(
                                text = "Flag as inquiry/question for Admin notification",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Button(
                            onClick = {
                                if (studentMessageText.isNotBlank()) {
                                    isSubmitting = true
                                    scope.launch {
                                        val newMsg = TicketMessage(
                                            complaintId = complaint.id,
                                            senderId = currentSession.userId,
                                            senderName = currentSession.name,
                                            senderRole = "student",
                                            recipientRole = "admin", // Directed to Admin so worker cannot see student's private chat
                                            recipientName = "Admin",
                                            message = studentMessageText.trim(),
                                            isQuestion = isStudentQuestion,
                                            timestamp = System.currentTimeMillis()
                                        )
                                        repo.sendTicketMessage(
                                            message = newMsg,
                                            reportedByUserId = complaint.reportedBy,
                                            assignedWorkerId = complaint.assignedTo
                                        )
                                        studentMessageText = ""
                                        isSubmitting = false
                                        Toast.makeText(context, "Question sent to Sustainability Administrator!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = studentMessageText.isNotBlank() && !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Send Message to Admin", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2. WORKER ACTION PANEL (Log Work & Update Admin/Student)
            if (currentSession.role == UserRole.WORKER) {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Engineering, contentDescription = null, tint = Color(0xFFD97706))
                            Text(
                                text = "Facility Worker Progress Panel",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "Select Work Progress State:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // 4 Work Progress Stages
                        val progressOptions = listOf(
                            Pair(25, "Site Inspected"),
                            Pair(50, "Cleaning In Progress"),
                            Pair(75, "Waste Diverted"),
                            Pair(100, "Cleaned & Sanitized")
                        )

                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            progressOptions.forEach { (pct, stateName) ->
                                val isSelected = workerProgressPercent == pct
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        workerProgressPercent = pct
                                        workerStateSelected = stateName
                                        workerUpdateText = stateName
                                    },
                                    label = { Text("$pct% $stateName", fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFFD97706).copy(alpha = 0.2f),
                                        selectedLabelColor = Color(0xFFB45309)
                                    )
                                )
                            }
                        }

                        OutlinedTextField(
                            value = workerUpdateText,
                            onValueChange = { workerUpdateText = it },
                            placeholder = { Text("Log on-site details (e.g. sorted 10kg plastic, replaced blue liner)...") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            minLines = 2
                        )

                        Button(
                            onClick = {
                                if (workerUpdateText.isNotBlank() || workerStateSelected.isNotBlank()) {
                                    isSubmitting = true
                                    scope.launch {
                                        repo.updateWorkProgress(
                                            complaintId = complaint.id,
                                            progress = workerProgressPercent,
                                            workState = workerStateSelected,
                                            workerNote = workerUpdateText.trim(),
                                            workerId = currentSession.userId,
                                            workerName = currentSession.name,
                                            reportedByUserId = complaint.reportedBy
                                        )
                                        workerUpdateText = ""
                                        isSubmitting = false
                                        Toast.makeText(context, "Work progress ($workerProgressPercent% - $workerStateSelected) updated!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                        ) {
                            Icon(Icons.Default.Engineering, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Update Work State ($workerProgressPercent% Done)", fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // Dedicated Worker to Admin direct message
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Forum, contentDescription = null, tint = Color(0xFFD97706))
                            Text(
                                text = "Message Administrator Directly",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Surface(
                            color = Color(0xFFD97706).copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Staff Channel: Messages sent here are visible strictly to Sustainability Administrators only. Students cannot view your messages.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB45309)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = workerDirectMessageText,
                            onValueChange = { workerDirectMessageText = it },
                            placeholder = { Text("Ask Admin for site instructions, equipment, or clearance...") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            minLines = 2
                        )

                        Button(
                            onClick = {
                                if (workerDirectMessageText.isNotBlank()) {
                                    isSubmitting = true
                                    scope.launch {
                                        val newMsg = TicketMessage(
                                            complaintId = complaint.id,
                                            senderId = currentSession.userId,
                                            senderName = currentSession.name,
                                            senderRole = "worker",
                                            recipientRole = "admin",
                                            recipientName = "Admin",
                                            message = workerDirectMessageText.trim(),
                                            timestamp = System.currentTimeMillis()
                                        )
                                        repo.sendTicketMessage(
                                            message = newMsg,
                                            reportedByUserId = complaint.reportedBy,
                                            assignedWorkerId = complaint.assignedTo
                                        )
                                        workerDirectMessageText = ""
                                        isSubmitting = false
                                        Toast.makeText(context, "Direct message sent to Administrator!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = workerDirectMessageText.isNotBlank() && !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Send Message to Admin", fontWeight = FontWeight.Bold)
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "🛡️ Authority Rule: Workers update work progress (0% - 100%). Only Sustainability Administrators have the official power to verify on-site completion and close tickets.",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Gray,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }

            // 3. ADMIN ACTION PANEL (Reply, Worker Assignment & Exclusive Close Power)
            if (currentSession.role == UserRole.ADMIN) {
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
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = SortItPrimary)
                            Text(
                                text = "Administrator Command Center",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "Send Message Directly To:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // Recipient options mentioning names explicitly (Student or Worker only)
                        val studentLabel = if (studentName.isNotBlank()) "🎓 Student ($studentName)" else "🎓 Student"
                        val workerLabel = if (assignedEmployeeName.isNotBlank()) "👷 Worker ($assignedEmployeeName)" else "👷 Assigned Staff"
                        val recipientOptions = listOf(
                            "student" to studentLabel,
                            "worker" to workerLabel
                        )

                        androidx.compose.foundation.layout.FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            recipientOptions.forEach { (role, label) ->
                                FilterChip(
                                    selected = adminRecipientRole == role,
                                    onClick = { adminRecipientRole = role },
                                    label = { Text(label, fontSize = 11.sp, fontWeight = if (adminRecipientRole == role) FontWeight.Bold else FontWeight.Normal) }
                                )
                            }
                        }

                        // Privacy notice explaining visibility
                        Surface(
                            color = if (adminRecipientRole == "student") Color(0xFF2563EB).copy(alpha = 0.08f)
                                    else Color(0xFFD97706).copy(alpha = 0.08f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (adminRecipientRole == "student") Color(0xFF2563EB) else Color(0xFFD97706),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (adminRecipientRole == "student") {
                                        val nameStr = if (studentName.isNotBlank()) studentName else "Student"
                                        "🔒 Private Query: Message sent to $nameStr ONLY (Worker cannot see this)"
                                    } else {
                                        val workerStr = if (assignedEmployeeName.isNotBlank()) assignedEmployeeName else "Worker"
                                        "🔒 Private Staff Task: Message sent to $workerStr ONLY (Student cannot see this)"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (adminRecipientRole == "student") Color(0xFF1D4ED8) else Color(0xFFB45309),
                                    fontSize = 11.sp
                                )
                            }
                        }

                        OutlinedTextField(
                            value = adminMessageText,
                            onValueChange = { adminMessageText = it },
                            placeholder = {
                                Text(
                                    if (adminRecipientRole == "student") {
                                        "Reply directly to ${if (studentName.isNotBlank()) studentName else "student"}..."
                                    } else {
                                        "Dispatch task instructions to ${if (assignedEmployeeName.isNotBlank()) assignedEmployeeName else "worker"}..."
                                    }
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            minLines = 2
                        )

                        Button(
                            onClick = {
                                if (adminMessageText.isNotBlank()) {
                                    isSubmitting = true
                                    val targetRecipientName = if (adminRecipientRole == "student") {
                                        studentName.ifBlank { "Student" }
                                    } else {
                                        assignedEmployeeName.ifBlank { "Worker" }
                                    }
                                    scope.launch {
                                        val newMsg = TicketMessage(
                                            complaintId = complaint.id,
                                            senderId = currentSession.userId,
                                            senderName = currentSession.name,
                                            senderRole = "admin",
                                            recipientRole = adminRecipientRole,
                                            recipientName = targetRecipientName,
                                            message = adminMessageText.trim(),
                                            timestamp = System.currentTimeMillis()
                                        )
                                        repo.sendTicketMessage(
                                            message = newMsg,
                                            reportedByUserId = complaint.reportedBy,
                                            assignedWorkerId = complaint.assignedTo
                                        )
                                        adminMessageText = ""
                                        isSubmitting = false
                                        Toast.makeText(context, "Private message sent to $targetRecipientName!", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = adminMessageText.isNotBlank() && !isSubmitting,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SortItPrimary)
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Send Message", fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // Exclusive Admin Close Authority Button
                        if (complaint.status != Status.RESOLVED) {
                            Button(
                                onClick = { showCloseDialog = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF059669),
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Close Ticket & Mark Resolved", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            Surface(
                                color = Color(0xFFECFDF5),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, tint = Color(0xFF059669))
                                    Text(
                                        text = "Ticket successfully resolved and closed by Admin.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF065F46),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Ratings section for resolved complaints
            if (complaint.status == Status.RESOLVED && complaint.rating == 0 && currentSession.role == UserRole.STUDENT) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Rate the resolution", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        CustomRatingBar(
                            rating = rating,
                            onRatingChange = { newRating ->
                                rating = newRating
                                scope.launch {
                                    repo.updateRating(complaint.id, newRating)
                                    Toast.makeText(context, "Thank you for your rating!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            } else if (complaint.rating > 0) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Citizen Rating", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        CustomRatingBar(
                            rating = complaint.rating,
                            onRatingChange = {}
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    // Admin Close Confirmation Dialog
    if (showCloseDialog) {
        AlertDialog(
            onDismissRequest = { showCloseDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF059669))
                    Text("Close Incident Ticket", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "As Administrator, you are officially closing Ticket #${complaint.id.take(8)}. Both the student and assigned worker will receive an instant resolution notification.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = closeResolutionNote,
                        onValueChange = { closeResolutionNote = it },
                        label = { Text("Resolution Summary / Actions Taken") },
                        placeholder = { Text("e.g. Waste collected, bin sanitized and operational.") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        minLines = 2
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val note = closeResolutionNote.ifBlank { "Issue verified and resolved by campus sustainability administration." }
                        scope.launch {
                            repo.closeComplaintByAdmin(
                                complaintId = complaint.id,
                                resolutionNote = note,
                                adminName = currentSession.name,
                                reportedByUserId = complaint.reportedBy,
                                assignedWorkerId = complaint.assignedTo
                            )
                            showCloseDialog = false
                            closeResolutionNote = ""
                            Toast.makeText(context, "Ticket closed & marked resolved!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669))
                ) {
                    Text("Confirm Closure", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCloseDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Admin Worker Assignment Dialog
    if (showAssignWorkerDialog) {
        AlertDialog(
            onDismissRequest = { showAssignWorkerDialog = false },
            title = { Text("Assign Campus Green Staff", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (campusWorkers.isEmpty()) {
                        Text("No campus workers registered yet.", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    } else {
                        campusWorkers.forEach { worker ->
                            Card(
                                onClick = {
                                    scope.launch {
                                        repo.assignEmployee(complaint.id, worker.id)
                                        assignedEmployeeName = worker.name
                                        showAssignWorkerDialog = false
                                        Toast.makeText(context, "Assigned ${worker.name}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (complaint.assignedTo == worker.id) SortItPrimary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(worker.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                        Text("${worker.staffId} • ${worker.assignedZone}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                    }
                                    if (complaint.assignedTo == worker.id) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = SortItPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAssignWorkerDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}