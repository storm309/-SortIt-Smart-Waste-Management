package com.sortit.app.data

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.sortit.app.data.models.Complaint
import com.sortit.app.data.models.IssueType
import com.sortit.app.data.models.Status
import com.sortit.app.data.models.TicketMessage
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await

class ComplaintRepository {
    private val firestore = FirebaseFirestore.getInstance()
    private val complaintsCollection = firestore.collection("complaints")
    private val TAG = "ComplaintRepository"

    // For all users/admin – shows ALL complaints ordered by dateTime
    fun getAllComplaints(): Flow<List<Complaint>> = callbackFlow {
        val listener = complaintsCollection
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error fetching complaints", error)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.filterNot { it.id in listOf("ticket_101", "ticket_102", "ticket_103") }
                    ?.mapNotNull { it.toComplaint() }
                    ?.sortedByDescending { it.dateTime } ?: emptyList()
                trySend(list)
            }
        awaitClose { listener.remove() }
    }.distinctUntilChanged()

    // For employee – shows complaints assigned to them
    fun getComplaintsForEmployee(employeeId: String): Flow<List<Complaint>> = callbackFlow {
        val listener = complaintsCollection
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error fetching employee complaints", error)
                    return@addSnapshotListener
                }
                val all = snapshot?.documents
                    ?.filterNot { it.id in listOf("ticket_101", "ticket_102", "ticket_103") }
                    ?.mapNotNull { it.toComplaint() } ?: emptyList()
                val list = if (employeeId.isNotBlank()) {
                    all.filter {
                        it.assignedTo == employeeId ||
                        (it.assignedTo != null && it.assignedTo.contains(employeeId, ignoreCase = true))
                    }
                } else {
                    emptyList()
                }.sortedByDescending { it.dateTime }
                trySend(list)
            }
        awaitClose { listener.remove() }
    }.distinctUntilChanged()

    // For citizen – shows only real complaints reported by user
    fun getComplaintsForUser(userId: String): Flow<List<Complaint>> = callbackFlow {
        val listener = complaintsCollection
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error fetching user complaints", error)
                    return@addSnapshotListener
                }
                val all = snapshot?.documents
                    ?.filterNot { it.id in listOf("ticket_101", "ticket_102", "ticket_103") }
                    ?.mapNotNull { it.toComplaint() } ?: emptyList()
                val list = if (userId.isNotBlank()) {
                    all.filter { it.reportedBy == userId }
                } else {
                    emptyList()
                }.sortedByDescending { it.dateTime }
                trySend(list)
            }
        awaitClose { listener.remove() }
    }.distinctUntilChanged()

    suspend fun purgeSampleSeedComplaints() {
        try {
            listOf("ticket_101", "ticket_102", "ticket_103").forEach { id ->
                complaintsCollection.document(id).delete().await()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error purging sample complaints: ${e.message}")
        }
    }

    // Get a single complaint by its ID
    suspend fun getComplaintById(complaintId: String): Complaint? {
        return try {
            val doc = complaintsCollection.document(complaintId).get().await()
            doc.toComplaint()
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching complaint by ID: $complaintId", e)
            null
        }
    }

    suspend fun addComplaint(complaint: Complaint): Boolean {
        return try {
            var complaintToSave = complaint
            if (complaint.id.isEmpty()) {
                val newId = complaintsCollection.document().id
                complaintToSave = complaint.copy(id = newId)
            }
            complaintsCollection.document(complaintToSave.id)
                .set(complaintToSave.toMap())
                .await()
            Log.d(TAG, "Complaint added: ${complaintToSave.id}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error adding complaint", e)
            false
        }
    }

    suspend fun updateStatus(complaintId: String, newStatus: Status): Boolean {
        return try {
            // Guard: Do not allow accidental downgrade of a RESOLVED ticket back to IN_PROGRESS
            if (newStatus == Status.IN_PROGRESS) {
                val currentDoc = runCatching { complaintsCollection.document(complaintId).get().await() }.getOrNull()
                val currentStatus = currentDoc?.getString("status") ?: ""
                if (currentStatus.equals(Status.RESOLVED.name, ignoreCase = true)) {
                    Log.d(TAG, "Ticket $complaintId is already RESOLVED. Ignoring downgrade to IN_PROGRESS.")
                    return true
                }
            }

            val updates = hashMapOf<String, Any>(
                "status" to newStatus.name,
                "lastUpdated" to System.currentTimeMillis()
            )
            complaintsCollection.document(complaintId)
                .set(updates, com.google.firebase.firestore.SetOptions.merge())
                .await()

            val sysMsg = TicketMessage(
                id = java.util.UUID.randomUUID().toString(),
                complaintId = complaintId,
                senderId = "system_status",
                senderName = "System",
                senderRole = "ADMIN",
                recipientRole = "ALL",
                message = "Status updated to ${newStatus.name.replace("_", " ")}",
                statusUpdate = newStatus.name,
                timestamp = System.currentTimeMillis()
            )
            runCatching { sendTicketMessage(sysMsg, "", "") }
            Log.d(TAG, "Complaint $complaintId successfully set to ${newStatus.name}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error updating status", e)
            false
        }
    }

    suspend fun updateRating(complaintId: String, rating: Int): Boolean {
        return try {
            complaintsCollection.document(complaintId)
                .update("rating", rating)
                .await()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error updating rating", e)
            false
        }
    }

    suspend fun updateWorkProgress(
        complaintId: String,
        progress: Int,
        workState: String,
        workerNote: String = "",
        workerId: String,
        workerName: String,
        reportedByUserId: String
    ): Boolean {
        return try {
            val currentDoc = complaintsCollection.document(complaintId).get().await()
            val currentStatus = currentDoc.getString("status") ?: ""
            val newStatus = if (currentStatus.equals(Status.RESOLVED.name, ignoreCase = true)) {
                Status.RESOLVED
            } else {
                Status.IN_PROGRESS
            }

            val validProgress = progress.coerceIn(0, 100)
            complaintsCollection.document(complaintId).update(
                mapOf(
                    "workProgress" to validProgress,
                    "workState" to workState,
                    "status" to newStatus.name,
                    "lastUpdated" to System.currentTimeMillis()
                )
            ).await()

            val updateMsg = TicketMessage(
                id = java.util.UUID.randomUUID().toString(),
                complaintId = complaintId,
                senderId = workerId,
                senderName = workerName,
                senderRole = "worker",
                recipientRole = "admin", // Worker to Admin ONLY
                recipientName = "Admin",
                message = if (workerNote.isNotBlank()) "🔧 Work Progress Update [$validProgress% - $workState]: $workerNote" else "🔧 Work Progress Update: $workState ($validProgress% completed)",
                statusUpdate = "PROGRESS_${validProgress}%",
                timestamp = System.currentTimeMillis()
            )
            sendTicketMessage(updateMsg, reportedByUserId, workerId)

            pushNotification(
                "admin",
                "Staff Progress: $validProgress% on #${complaintId.take(8)}",
                "$workerName updated work state to '$workState' ($validProgress%).",
                complaintId
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error updating work progress", e)
            false
        }
    }

    suspend fun assignEmployee(
        complaintId: String,
        employeeUid: String,
        employeeName: String = "",
        adminName: String = "Campus Admin"
    ): Boolean {
        return try {
            val updates = hashMapOf<String, Any>(
                "assignedTo" to employeeUid,
                "status" to Status.IN_PROGRESS.name
            )
            complaintsCollection.document(complaintId)
                .update(updates)
                .await()

            // Post system message into ticket messages thread
            val workerDisplay = if (employeeName.isNotBlank()) employeeName else "Field Green Staff"
            val sysMsg = TicketMessage(
                id = java.util.UUID.randomUUID().toString(),
                complaintId = complaintId,
                senderId = "admin_assignment",
                senderName = adminName,
                senderRole = "ADMIN",
                recipientRole = "ALL",
                message = "🛡️ Admin ($adminName) assigned $workerDisplay to this incident ticket.",
                isQuestion = false,
                statusUpdate = "IN_PROGRESS",
                timestamp = System.currentTimeMillis()
            )
            sendTicketMessage(sysMsg, "", employeeUid)

            // Push notification to worker
            pushNotification(
                userId = employeeUid,
                title = "New Task Assigned by Admin",
                body = "Admin assigned you to an active incident ticket. Please inspect on site.",
                complaintId = complaintId
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error assigning employee", e)
            false
        }
    }

    suspend fun addResolutionNote(complaintId: String, note: String): Boolean {
        return try {
            complaintsCollection.document(complaintId)
                .update("resolutionNote", note)
                .await()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error adding resolution note", e)
            false
        }
    }

    suspend fun deleteComplaint(complaintId: String): Boolean {
        return try {
            complaintsCollection.document(complaintId).delete().await()
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error deleting complaint", e)
            false
        }
    }
    suspend fun deleteEmployee(employeeId: String): Boolean {
        return try {
            firestore.collection("users").document(employeeId).delete().await()
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun pushNotification(
        userId: String,
        title: String,
        body: String,
        complaintId: String
    ) {
        val notif = hashMapOf(
            "userId" to userId,
            "title" to title,
            "body" to body,
            "complaintId" to complaintId,
            "read" to false,
            "timestamp" to System.currentTimeMillis()
        )
        firestore.collection("notifications").add(notif)
    }

    // Stream live messages for a ticket
    fun getTicketMessages(complaintId: String): Flow<List<TicketMessage>> = callbackFlow {
        val listener = complaintsCollection.document(complaintId)
            .collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e(TAG, "Error fetching ticket messages", error)
                    return@addSnapshotListener
                }
                val messages = snapshot?.documents?.mapNotNull { doc ->
                    try {
                        TicketMessage(
                            id = doc.id,
                            complaintId = complaintId,
                            senderId = doc.getString("senderId") ?: "",
                            senderName = doc.getString("senderName") ?: "",
                            senderRole = doc.getString("senderRole") ?: "student",
                            recipientRole = doc.getString("recipientRole") ?: "all",
                            recipientName = doc.getString("recipientName") ?: "",
                            message = doc.getString("message") ?: "",
                            isQuestion = doc.getBoolean("isQuestion") ?: false,
                            statusUpdate = doc.getString("statusUpdate"),
                            timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
                        )
                    } catch (e: Exception) {
                        null
                    }
                } ?: emptyList()
                trySend(messages)
            }
        awaitClose { listener.remove() }
    }.distinctUntilChanged()

    suspend fun sendTicketMessage(
        message: TicketMessage,
        reportedByUserId: String,
        assignedWorkerId: String?
    ): Boolean {
        return try {
            val docRef = complaintsCollection.document(message.complaintId)
                .collection("messages")
                .document(message.id)
            val msgMap = mapOf(
                "id" to message.id,
                "complaintId" to message.complaintId,
                "senderId" to message.senderId,
                "senderName" to message.senderName,
                "senderRole" to message.senderRole,
                "recipientRole" to message.recipientRole,
                "recipientName" to message.recipientName,
                "message" to message.message,
                "isQuestion" to message.isQuestion,
                "statusUpdate" to message.statusUpdate,
                "timestamp" to message.timestamp
            )
            docRef.set(msgMap).await()

            // If message carries a status update from worker (e.g. IN_PROGRESS)
            if (message.statusUpdate != null && message.senderRole == "worker") {
                val currentDoc = runCatching { complaintsCollection.document(message.complaintId).get().await() }.getOrNull()
                val currentStatus = currentDoc?.getString("status") ?: ""
                if (!currentStatus.equals(Status.RESOLVED.name, ignoreCase = true)) {
                    complaintsCollection.document(message.complaintId)
                        .set(
                            mapOf(
                                "status" to Status.IN_PROGRESS.name,
                                "resolutionNote" to message.message,
                                "lastUpdated" to System.currentTimeMillis()
                            ),
                            com.google.firebase.firestore.SetOptions.merge()
                        ).await()
                }
            }

            // Distribute notifications based on sender role and recipient
            when (message.senderRole.lowercase()) {
                "student" -> {
                    val title = if (message.isQuestion) "❓ Student Question on #${message.complaintId.take(8)}" else "💬 Student Message on #${message.complaintId.take(8)}"
                    // Notify admins ONLY - workers never receive student inquiries
                    pushNotification("admin", title, "${message.senderName}: ${message.message}", message.complaintId)
                }
                "worker" -> {
                    val title = "👷 Worker Message on #${message.complaintId.take(8)}"
                    // Notify admins ONLY - students never receive worker queries or notes
                    pushNotification("admin", title, "${message.senderName}: ${message.message}", message.complaintId)
                }
                "admin" -> {
                    val title = "🛡️ Admin Reply on #${message.complaintId.take(8)}"
                    if (message.recipientRole.equals("student", ignoreCase = true)) {
                        // Strictly notify student ONLY
                        if (reportedByUserId.isNotBlank()) {
                            pushNotification(reportedByUserId, title, "${message.senderName}: ${message.message}", message.complaintId)
                        }
                    } else if (message.recipientRole.equals("worker", ignoreCase = true)) {
                        // Strictly notify worker ONLY
                        if (!assignedWorkerId.isNullOrBlank()) {
                            pushNotification(assignedWorkerId, title, "${message.senderName}: ${message.message}", message.complaintId)
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error sending ticket message", e)
            false
        }
    }

    suspend fun closeComplaintByAdmin(
        complaintId: String,
        resolutionNote: String,
        adminName: String,
        reportedByUserId: String,
        assignedWorkerId: String?
    ): Boolean {
        return try {
            complaintsCollection.document(complaintId)
                .set(
                    mapOf(
                        "status" to Status.RESOLVED.name,
                        "resolutionNote" to resolutionNote,
                        "lastUpdated" to System.currentTimeMillis()
                    ),
                    com.google.firebase.firestore.SetOptions.merge()
                ).await()

            // Record closing message in thread
            val closeMsg = TicketMessage(
                complaintId = complaintId,
                senderId = "admin",
                senderName = adminName,
                senderRole = "admin",
                recipientRole = "all",
                message = "Issue verified and closed: $resolutionNote",
                statusUpdate = "RESOLVED",
                timestamp = System.currentTimeMillis()
            )
            complaintsCollection.document(complaintId)
                .collection("messages")
                .document(closeMsg.id)
                .set(mapOf(
                    "id" to closeMsg.id,
                    "complaintId" to closeMsg.complaintId,
                    "senderId" to closeMsg.senderId,
                    "senderName" to closeMsg.senderName,
                    "senderRole" to closeMsg.senderRole,
                    "recipientRole" to closeMsg.recipientRole,
                    "message" to closeMsg.message,
                    "isQuestion" to false,
                    "statusUpdate" to closeMsg.statusUpdate,
                    "timestamp" to closeMsg.timestamp
                )).await()

            // Notify reporting student that issue is resolved
            if (reportedByUserId.isNotBlank()) {
                pushNotification(
                    reportedByUserId,
                    "✅ Issue Resolved (#${complaintId.take(8)})",
                    "Admin $adminName has resolved and closed your ticket: $resolutionNote",
                    complaintId
                )
            }
            // Notify worker that issue is completed
            if (!assignedWorkerId.isNullOrBlank()) {
                pushNotification(
                    assignedWorkerId,
                    "✅ Ticket #${complaintId.take(8)} Closed",
                    "Admin $adminName closed the ticket: $resolutionNote",
                    complaintId
                )
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error closing complaint by admin", e)
            false
        }
    }

    // ---------- Helper Extensions ----------

    private fun com.google.firebase.firestore.DocumentSnapshot.toComplaint(): Complaint? {
        return try {
            val id = this.id
            val imageUri = getString("imageUri") ?: ""
            val issueTypeName = getString("issueType") ?: ""
            val issueType = try {
                IssueType.valueOf(issueTypeName)
            } catch (e: Exception) {
                IssueType.OTHER
            }
            val description = getString("description") ?: ""
            val location = getString("location") ?: ""
            val dateTime = getLong("dateTime") ?: System.currentTimeMillis()
            val statusName = getString("status") ?: ""
            val status = try {
                Status.valueOf(statusName.uppercase().trim().replace(" ", "_"))
            } catch (e: Exception) {
                if (statusName.contains("RESOLV", ignoreCase = true)) Status.RESOLVED
                else if (statusName.contains("PROGRESS", ignoreCase = true)) Status.IN_PROGRESS
                else Status.SUBMITTED
            }
            val assignedTo = getString("assignedTo")
            val resolutionNote = getString("resolutionNote")
            val reportedBy = getString("reportedBy") ?: ""

            // Firestore returns Double; convert to Int
            val estimatedCost = when (val cost = getDouble("estimatedCost")) {
                null -> 0
                else -> cost.toInt()
            }

            val rating = when (val r = getLong("rating")) {
                null -> 0
                else -> r.toInt()
            }

            val workProgress = when (val wp = getLong("workProgress")) {
                null -> 0
                else -> wp.toInt().coerceIn(0, 100)
            }
            val workState = getString("workState") ?: ""
            val userEmail = getString("userEmail") ?: ""
            val reporterName = getString("reporterName") ?: ""

            Complaint(
                id = id,
                imageUri = imageUri,
                issueType = issueType,
                description = description,
                location = location,
                dateTime = dateTime,
                status = status,
                assignedTo = assignedTo,
                resolutionNote = resolutionNote,
                reportedBy = reportedBy,
                estimatedCost = estimatedCost,
                rating = rating,
                workProgress = workProgress,
                workState = workState,
                userEmail = userEmail,
                reporterName = reporterName
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error converting document to Complaint", e)
            null
        }
    }

    private fun Complaint.toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "imageUri" to imageUri,
        "issueType" to issueType.name,
        "description" to description,
        "location" to location,
        "dateTime" to dateTime,
        "status" to status.name,
        "assignedTo" to assignedTo,
        "resolutionNote" to resolutionNote,
        "reportedBy" to reportedBy,
        "estimatedCost" to estimatedCost.toDouble(),
        "rating" to rating,
        "workProgress" to workProgress,
        "workState" to workState,
        "userEmail" to userEmail,
        "reporterName" to reporterName
    )
}