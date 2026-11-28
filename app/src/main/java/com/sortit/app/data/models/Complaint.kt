package com.sortit.app.data.models

import java.util.UUID

data class Complaint(
    val id: String = UUID.randomUUID().toString(),
    val imageUri: String = "",
    val issueType: IssueType = IssueType.OTHER,
    val description: String = "",
    val location: String = "",
    val dateTime: Long = System.currentTimeMillis(),
    val status: Status = Status.SUBMITTED,
    val assignedTo: String? = null,
    val resolutionNote: String? = null,
    val reportedBy: String = "",             // UID of citizen who reported
    val estimatedCost: Int = 0,         // admin sets budget
    val rating: Int = 0,                 // user rating (0-5) - 0 means not rated yet
    val workProgress: Int = 0,          // 0 to 100% completion reported by worker
    val workState: String = "",         // e.g. "Inspected", "Waste Cleared", "Work Completed"
    val userEmail: String = "",
    val reporterName: String = ""
)

enum class IssueType {
    POTHOLE, GARBAGE, STREETLIGHT, WATER_LEAKAGE, OTHER
}

enum class Status {
    SUBMITTED, IN_PROGRESS, RESOLVED
}

data class TicketMessage(
    val id: String = UUID.randomUUID().toString(),
    val complaintId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "student", // "student", "worker", "admin"
    val recipientRole: String = "all",   // "all", "worker", "student", "admin"
    val recipientName: String = "",      // Recipient's display name, e.g. "Anurag (Student)"
    val message: String = "",
    val isQuestion: Boolean = false,
    val statusUpdate: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)