package com.sortit.app.data.repository

import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.sortit.app.data.local.dao.CampusWorkerDao
import com.sortit.app.data.local.entity.CampusWorkerEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

interface CampusWorkerRepository {
    val allWorkersFlow: Flow<List<CampusWorkerEntity>>
    suspend fun initializeSeedData()
    suspend fun addWorker(worker: CampusWorkerEntity): Long
    suspend fun deleteWorker(workerId: String): Boolean
    suspend fun updateWorker(worker: CampusWorkerEntity): Int
}

class CampusWorkerRepositoryImpl(
    private val dao: CampusWorkerDao
) : CampusWorkerRepository {

    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val workersCollection by lazy { firestore.collection("campus_workers") }
    private val scope = CoroutineScope(Dispatchers.IO)
    private val TAG = "CampusWorkerRepo"

    init {
        // Purge any legacy static dummy workers or New Member from Room and Firebase
        scope.launch {
            runCatching { dao.purgeInvalidWorkers() }
            listOf("w1", "w2", "w3", "w4", "guest_student").forEach { id ->
                dao.deleteById(id)
                runCatching { workersCollection.document(id).delete().await() }
            }
            runCatching {
                workersCollection.whereEqualTo("name", "New Member").get().await().documents.forEach {
                    it.reference.delete().await()
                }
                firestore.collection("users").whereEqualTo("name", "New Member").get().await().documents.forEach {
                    it.reference.delete().await()
                }
                firestore.collection("users").document("guest_student").delete().await()
            }
        }

        // Register Real-Time Firebase Listener for Staff Roster (Admin added workers)
        try {
            workersCollection.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Real-time worker sync listener failed: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot != null && !snapshot.isEmpty) {
                    scope.launch {
                        val remoteWorkers = snapshot.documents
                            .filterNot { 
                                val n = it.getString("name") ?: ""
                                it.id in listOf("w1", "w2", "w3", "w4", "guest_student") || 
                                it.id.startsWith("guest_") ||
                                n.isBlank() || 
                                n.equals("New Member", ignoreCase = true)
                            }
                            .mapNotNull { it.toCampusWorkerEntity() }
                        if (remoteWorkers.isNotEmpty()) {
                            dao.insertAll(remoteWorkers)
                            Log.d(TAG, "Real-time sync: updated ${remoteWorkers.size} workers from campus_workers")
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error attaching worker listener", e)
        }

        // Also Register Real-Time Listener for Registered Worker Accounts from 'users' collection
        try {
            firestore.collection("users")
                .whereEqualTo("role", "worker")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Real-time users worker listener failed: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null && !snapshot.isEmpty) {
                        scope.launch {
                            val registeredWorkers = snapshot.documents
                                .filterNot { 
                                    val n = it.getString("name") ?: ""
                                    it.id in listOf("w1", "w2", "w3", "w4", "guest_student") ||
                                    it.id.startsWith("guest_") ||
                                    n.isBlank() ||
                                    n.equals("New Member", ignoreCase = true)
                                }
                                .mapNotNull { doc ->
                                    val uid = doc.getString("uid") ?: doc.id
                                    val name = doc.getString("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                                    if (name.equals("New Member", ignoreCase = true) || uid.startsWith("guest_")) return@mapNotNull null
                                    val staffId = doc.getString("campusId") ?: "LPU-STAFF-${uid.takeLast(4).uppercase()}"
                                    val assignedZone = doc.getString("department") ?: "Campus Facilities"
                                    val phone = doc.getString("phone") ?: ""
                                    val isOnDuty = doc.getBoolean("isOnDuty") ?: true
                                    val binsCleared = (doc.getLong("binsClearedCount") ?: 0L).toInt()
                                    CampusWorkerEntity(
                                        id = uid,
                                        name = name,
                                        staffId = staffId,
                                        assignedZone = assignedZone,
                                        phone = phone,
                                        isOnDuty = isOnDuty,
                                        binsEmptiedToday = binsCleared,
                                        lastUpdated = System.currentTimeMillis()
                                    )
                                }
                            if (registeredWorkers.isNotEmpty()) {
                                dao.insertAll(registeredWorkers)
                                Log.d(TAG, "Real-time sync: updated ${registeredWorkers.size} registered workers from users collection")
                            }
                        }
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "Error attaching users worker listener", e)
        }
    }

    override val allWorkersFlow: Flow<List<CampusWorkerEntity>> = dao.getAllWorkersFlow()

    override suspend fun initializeSeedData() {
        // Purge dummy seed workers
        listOf("w1", "w2", "w3", "w4").forEach { dao.deleteById(it) }
        scope.launch {
            listOf("w1", "w2", "w3", "w4").forEach { id ->
                runCatching { workersCollection.document(id).delete().await() }
            }
        }
    }

    override suspend fun addWorker(worker: CampusWorkerEntity): Long {
        val rowId = dao.insertWorker(worker)
        // Store in Real-Time in Firebase
        scope.launch {
            runCatching {
                workersCollection.document(worker.id).set(worker.toMap()).await()
                Log.d(TAG, "Worker stored in real-time in Firebase: ${worker.name}")
            }.onFailure {
                Log.w(TAG, "Firebase push deferred/offline for worker ${worker.name}: ${it.message}")
            }
        }
        return rowId
    }

    override suspend fun deleteWorker(workerId: String): Boolean {
        val deleted = dao.deleteById(workerId) > 0
        // Delete in Real-Time in Firebase
        scope.launch {
            runCatching {
                workersCollection.document(workerId).delete().await()
                Log.d(TAG, "Worker deleted in real-time from Firebase: $workerId")
            }.onFailure {
                Log.w(TAG, "Firebase delete deferred/offline for worker $workerId: ${it.message}")
            }
        }
        return deleted
    }

    override suspend fun updateWorker(worker: CampusWorkerEntity): Int {
        val count = dao.updateWorker(worker)
        scope.launch {
            runCatching {
                workersCollection.document(worker.id).set(worker.toMap()).await()
            }
        }
        return count
    }

    private fun CampusWorkerEntity.toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "name" to name,
        "staffId" to staffId,
        "assignedZone" to assignedZone,
        "phone" to phone,
        "isOnDuty" to isOnDuty,
        "binsEmptiedToday" to binsEmptiedToday,
        "lastUpdated" to lastUpdated
    )

    private fun DocumentSnapshot.toCampusWorkerEntity(): CampusWorkerEntity? {
        return try {
            val id = getString("id") ?: id
            if (id in listOf("w1", "w2", "w3", "w4")) return null
            val name = getString("name") ?: return null
            val staffId = getString("staffId") ?: "LPU-STAFF"
            val assignedZone = getString("assignedZone") ?: "Campus Zone"
            val phone = getString("phone") ?: ""
            val isOnDuty = getBoolean("isOnDuty") ?: true
            val binsEmptiedToday = (getLong("binsEmptiedToday") ?: 0L).toInt()
            val lastUpdated = getLong("lastUpdated") ?: System.currentTimeMillis()
            CampusWorkerEntity(
                id = id,
                name = name,
                staffId = staffId,
                assignedZone = assignedZone,
                phone = phone,
                isOnDuty = isOnDuty,
                binsEmptiedToday = binsEmptiedToday,
                lastUpdated = lastUpdated
            )
        } catch (e: Exception) {
            null
        }
    }

    companion object {
        val defaultWorkers = emptyList<CampusWorkerEntity>()
    }
}
