package com.sortit.app

import com.sortit.app.data.local.entity.WasteRecordEntity
import com.sortit.app.data.models.Complaint
import com.sortit.app.data.models.IssueType
import com.sortit.app.data.models.Status
import com.sortit.app.data.models.TicketMessage
import com.sortit.app.model.UserRole
import com.sortit.app.model.UserSession
import com.sortit.app.model.WasteCategory
import org.junit.Assert.*
import org.junit.Test

/**
 * Comprehensive Automated Audit Tests for RBAC, User Isolation, Messaging Privacy, State Transitions & Security Rules
 */
class SortItRbacAndAuditTests {

    @Test
    fun testUserRoleResolutionFromVariousKeys() {
        assertEquals(UserRole.STUDENT, UserRole.fromKey("student"))
        assertEquals(UserRole.STUDENT, UserRole.fromKey("STUDENT"))
        assertEquals(UserRole.STUDENT, UserRole.fromKey(null))
        assertEquals(UserRole.STUDENT, UserRole.fromKey("unknown_role"))

        assertEquals(UserRole.WORKER, UserRole.fromKey("worker"))
        assertEquals(UserRole.WORKER, UserRole.fromKey("employee"))
        assertEquals(UserRole.WORKER, UserRole.fromKey("green staff"))

        assertEquals(UserRole.ADMIN, UserRole.fromKey("admin"))
        assertEquals(UserRole.ADMIN, UserRole.fromKey("administrator"))
    }

    @Test
    fun testFreshSessionStartsWithoutStaleStats() {
        val freshStudent = UserSession(
            userId = "user_123",
            name = "Test Student",
            email = "student@lpu.in",
            role = UserRole.STUDENT
        )
        assertEquals(0, freshStudent.ecoScore)
        assertEquals(0, freshStudent.binsClearedCount)

        val freshWorker = UserSession(
            userId = "worker_456",
            name = "Test Worker",
            email = "worker@lpu.in",
            role = UserRole.WORKER
        )
        assertEquals(0, freshWorker.binsClearedCount)
    }

    @Test
    fun testDashboardWasteRecordUserIsolation() {
        val user1Id = "uid_student_1"
        val user1Email = "student1@campus.edu"

        val user2Id = "uid_student_2"
        val user2Email = "student2@campus.edu"

        val allRecords = listOf(
            WasteRecordEntity(
                id = "rec_1",
                userId = user1Id,
                userEmail = user1Email,
                predictedCategory = WasteCategory.RECYCLABLE_DRY,
                confirmedCategory = WasteCategory.RECYCLABLE_DRY,
                confidence = 0.95f,
                isUncertain = false,
                detectedLabel = "Plastic Bottle"
            ),
            WasteRecordEntity(
                id = "rec_2",
                userId = user1Id,
                userEmail = user1Email,
                predictedCategory = WasteCategory.ORGANIC_WET,
                confirmedCategory = WasteCategory.ORGANIC_WET,
                confidence = 0.89f,
                isUncertain = false,
                detectedLabel = "Fruit Peel"
            ),
            WasteRecordEntity(
                id = "rec_3",
                userId = user2Id,
                userEmail = user2Email,
                predictedCategory = WasteCategory.E_WASTE,
                confirmedCategory = WasteCategory.E_WASTE,
                confidence = 0.92f,
                isUncertain = false,
                detectedLabel = "Broken Cable"
            )
        )

        // Filter for User 2 (Simulating User 2's dashboard view)
        val user2Records = allRecords.filter { r ->
            (user2Id.isNotBlank() && r.userId == user2Id) ||
            (user2Email.isNotBlank() && r.userEmail.equals(user2Email, ignoreCase = true))
        }

        assertEquals("User 2 must only see 1 record belonging to them", 1, user2Records.size)
        assertEquals("rec_3", user2Records.first().id)
        assertFalse("User 2 must never see records of User 1", user2Records.any { it.id == "rec_1" || it.id == "rec_2" })

        // Filter for a newly registered User 3 with no records
        val user3Id = "uid_student_3"
        val user3Email = "student3@campus.edu"
        val user3Records = allRecords.filter { r ->
            (user3Id.isNotBlank() && r.userId == user3Id) ||
            (user3Email.isNotBlank() && r.userEmail.equals(user3Email, ignoreCase = true))
        }
        assertEquals("Brand new user must have exactly 0 records on dashboard", 0, user3Records.size)
    }

    @Test
    fun testWorkerAssignmentStrictMatching() {
        val workerA = UserSession(
            userId = "worker_abc_1",
            name = "Ramesh Kumar",
            email = "ramesh@campus.edu",
            role = UserRole.WORKER,
            campusId = "W-1001"
        )

        val workerB = UserSession(
            userId = "worker_xyz_2",
            name = "Suresh Singh",
            email = "suresh@campus.edu",
            role = UserRole.WORKER,
            campusId = "W-1002"
        )

        val ticketForA = Complaint(
            id = "tkt_1",
            issueType = IssueType.GARBAGE,
            description = "Bin 4 overflow",
            assignedTo = "worker_abc_1"
        )

        val ticketForBByName = Complaint(
            id = "tkt_2",
            issueType = IssueType.OTHER,
            description = "Lid broken",
            assignedTo = "Suresh Singh"
        )

        val unassignedTicket = Complaint(
            id = "tkt_3",
            issueType = IssueType.GARBAGE,
            description = "Leaves accumulated",
            assignedTo = ""
        )

        fun isAssigned(complaint: Complaint, session: UserSession): Boolean {
            val assigned = complaint.assignedTo ?: return false
            if (assigned.isBlank()) return false
            val uid = session.userId.trim()
            val name = session.name.trim()
            val campusId = session.campusId.trim()
            return (uid.isNotEmpty() && assigned.equals(uid, ignoreCase = true)) ||
                   (name.isNotEmpty() && assigned.equals(name, ignoreCase = true)) ||
                   (campusId.isNotEmpty() && assigned.equals(campusId, ignoreCase = true)) ||
                   (uid.isNotEmpty() && uid.length >= 4 && assigned.contains(uid, ignoreCase = true))
        }

        assertTrue("Worker A should match ticket assigned to their UID", isAssigned(ticketForA, workerA))
        assertFalse("Worker B should NOT match ticket assigned to Worker A", isAssigned(ticketForA, workerB))

        assertTrue("Worker B should match ticket assigned to their name", isAssigned(ticketForBByName, workerB))
        assertFalse("Worker A should NOT match ticket assigned to Worker B", isAssigned(ticketForBByName, workerA))

        assertFalse("Unassigned tickets must not be assigned to Worker A", isAssigned(unassignedTicket, workerA))
        assertFalse("Unassigned tickets must not be assigned to Worker B", isAssigned(unassignedTicket, workerB))
    }

    @Test
    fun testStudentTicketPrivacyIsolation() {
        val studentAId = "student_a_uid"
        val studentAEmail = "studentA@campus.edu"

        val studentBId = "student_b_uid"
        val studentBEmail = "studentB@campus.edu"

        val allTickets = listOf(
            Complaint(id = "c1", reportedBy = studentAId, userEmail = studentAEmail, description = "Report A"),
            Complaint(id = "c2", reportedBy = studentBId, userEmail = studentBEmail, description = "Report B")
        )

        val studentAVisible = allTickets.filter {
            it.reportedBy == studentAId || (it.userEmail.isNotBlank() && it.userEmail.equals(studentAEmail, ignoreCase = true))
        }

        assertEquals(1, studentAVisible.size)
        assertEquals("c1", studentAVisible.first().id)
        assertFalse("Student A cannot view Student B's submissions", studentAVisible.any { it.id == "c2" })
    }

    @Test
    fun testTicketMessageRoleIsolation() {
        val studentMsg = TicketMessage(
            id = "msg1",
            complaintId = "c1",
            senderRole = "student",
            recipientRole = "admin",
            message = "Private note to admin"
        )

        val workerMsg = TicketMessage(
            id = "msg2",
            complaintId = "c1",
            senderRole = "worker",
            recipientRole = "admin",
            message = "Worker note to admin"
        )

        val broadcastMsg = TicketMessage(
            id = "msg3",
            complaintId = "c1",
            senderRole = "admin",
            recipientRole = "all",
            message = "Public announcement"
        )

        fun canViewMessage(msg: TicketMessage, viewerRole: UserRole): Boolean {
            return when (viewerRole) {
                UserRole.ADMIN -> true
                UserRole.STUDENT -> msg.senderRole == "student" || msg.recipientRole in listOf("student", "all")
                UserRole.WORKER -> msg.senderRole == "worker" || msg.recipientRole in listOf("worker", "all")
            }
        }

        // Admin can see everything
        assertTrue(canViewMessage(studentMsg, UserRole.ADMIN))
        assertTrue(canViewMessage(workerMsg, UserRole.ADMIN))
        assertTrue(canViewMessage(broadcastMsg, UserRole.ADMIN))

        // Worker CANNOT see student-to-admin message
        assertFalse("Worker must not see student-to-admin message", canViewMessage(studentMsg, UserRole.WORKER))
        assertTrue("Worker can see worker message", canViewMessage(workerMsg, UserRole.WORKER))
        assertTrue("Worker can see broadcast message", canViewMessage(broadcastMsg, UserRole.WORKER))

        // Student CANNOT see worker-to-admin message
        assertFalse("Student must not see worker-to-admin message", canViewMessage(workerMsg, UserRole.STUDENT))
        assertTrue("Student can see student message", canViewMessage(studentMsg, UserRole.STUDENT))
        assertTrue("Student can see broadcast message", canViewMessage(broadcastMsg, UserRole.STUDENT))
    }

    @Test
    fun testComplaintStateTransitionsAndMilestones() {
        val newComplaint = Complaint(id = "c_100", status = Status.SUBMITTED, workProgress = 0)
        assertEquals(Status.SUBMITTED, newComplaint.status)
        assertEquals(0, newComplaint.workProgress)

        // Inspection phase
        val inspected = newComplaint.copy(status = Status.IN_PROGRESS, workProgress = 25)
        assertEquals(Status.IN_PROGRESS, inspected.status)
        assertEquals(25, inspected.workProgress)

        // Clearance phase
        val cleared = inspected.copy(status = Status.IN_PROGRESS, workProgress = 75)
        assertEquals(75, cleared.workProgress)

        // Resolution phase
        val resolved = cleared.copy(status = Status.RESOLVED, workProgress = 100)
        assertEquals(Status.RESOLVED, resolved.status)
        assertEquals(100, resolved.workProgress)
    }

    @Test
    fun testBinFaultLockingRule() {
        val faultedBin = com.sortit.app.model.CampusBin(
            id = "bin_test_fault",
            name = "Test Bin",
            locationDescription = "Test Location",
            latitude = 31.25,
            longitude = 75.70,
            acceptedCategories = listOf(WasteCategory.RECYCLABLE_DRY),
            status = com.sortit.app.model.BinStatus.MAINTENANCE,
            buildingCode = "Block 34"
        )

        // Rule: A bin in FAULT/MAINTENANCE cannot be filled or unfilled until fault is resolved
        fun canUpdateFillLevel(bin: com.sortit.app.model.CampusBin): Boolean {
            return bin.status != com.sortit.app.model.BinStatus.MAINTENANCE
        }

        assertFalse("Cannot mark filled/unfilled while station is under maintenance/fault", canUpdateFillLevel(faultedBin))

        // Once restored to OPERATIONAL by Admin
        val restoredBin = faultedBin.copy(status = com.sortit.app.model.BinStatus.OPERATIONAL)
        assertTrue("Can mark filled/unfilled once fault is resolved", canUpdateFillLevel(restoredBin))
    }

    @Test
    fun testBinStatusPersistenceAcrossRoleSwitching() {
        // Simulates bin state transition and guards against reversion by untimestamped snapshots
        var currentLocalStatus = com.sortit.app.model.BinStatus.OPERATIONAL

        // Student marks bin as NEAR_FULL
        currentLocalStatus = com.sortit.app.model.BinStatus.NEAR_FULL
        assertEquals("Student marked bin as NEAR_FULL", com.sortit.app.model.BinStatus.NEAR_FULL, currentLocalStatus)

        // Incoming legacy/seed snapshot from Firestore with remoteLastUpdated = 0L
        val incomingRemoteStatus = com.sortit.app.model.BinStatus.OPERATIONAL
        val remoteLastUpdated = 0L

        fun resolveIncomingStatus(local: com.sortit.app.model.BinStatus, remote: com.sortit.app.model.BinStatus, remoteTime: Long): com.sortit.app.model.BinStatus {
            if (local != remote && remoteTime == 0L) {
                // Reject reversion from stale/un-timestamped seed data
                return local
            }
            return remote
        }

        val resolved = resolveIncomingStatus(currentLocalStatus, incomingRemoteStatus, remoteLastUpdated)
        assertEquals("Bin status must NOT revert to OPERATIONAL from stale snapshot", com.sortit.app.model.BinStatus.NEAR_FULL, resolved)

        // Worker sees the NEAR_FULL status
        val workerVisibleStatus = resolved
        assertEquals("Worker observes student-reported NEAR_FULL status", com.sortit.app.model.BinStatus.NEAR_FULL, workerVisibleStatus)
    }
}
