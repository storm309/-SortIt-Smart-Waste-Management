package com.sortit.app.data.repository

import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.sortit.app.data.local.dao.CampusBinDao
import com.sortit.app.data.local.entity.CampusBinEntity
import com.sortit.app.model.BinStatus
import com.sortit.app.model.CampusBin
import com.sortit.app.model.WasteCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

interface CampusBinRepository {
    val allBinsFlow: Flow<List<CampusBin>>
    suspend fun initializeSeedData()
    suspend fun getBinById(id: String): CampusBin?
    suspend fun updateBinStatus(id: String, status: BinStatus)
    suspend fun addBin(bin: CampusBin)
}

class CampusBinRepositoryImpl(
    private val dao: CampusBinDao
) : CampusBinRepository {

    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val binsCollection by lazy { firestore.collection("campus_bins") }
    private val scope = CoroutineScope(Dispatchers.IO)
    private val TAG = "CampusBinRepoSync"

    init {
        // Real-Time Firebase Snapshot Listener
        // Automatically syncs campus bin updates (e.g. worker emptied a bin, or new station added) to Room DB
        try {
            binsCollection.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Real-time bin sync error: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot != null && !snapshot.isEmpty) {
                    // Critical Guard 1: Do not overwrite local state if this snapshot has local pending writes
                    if (snapshot.metadata.hasPendingWrites()) {
                        return@addSnapshotListener
                    }
                    scope.launch {
                        for (doc in snapshot.documents) {
                            val remoteEntity = doc.toCampusBinEntity() ?: continue
                            val localEntity = dao.getBinById(remoteEntity.id)
                            val remoteLastUpdated = doc.getLong("lastUpdated") ?: 0L

                            // Critical Guard 2: Never allow an untimestamped/default remote doc to revert active local status
                            if (localEntity != null) {
                                if (localEntity.status != remoteEntity.status && remoteLastUpdated == 0L) {
                                    continue
                                }
                            }
                            dao.insertBin(remoteEntity)
                        }
                        Log.d(TAG, "Real-time sync: updated campus bins from Firebase")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error attaching real-time bin listener", e)
        }
    }

    override val allBinsFlow: Flow<List<CampusBin>> = dao.getAllBinsFlow().map { entities ->
        if (entities.isEmpty()) {
            defaultCampusBins
        } else {
            entities.map { it.toCampusBin() }
        }
    }

    override suspend fun initializeSeedData() {
        if (dao.getBinCount() == 0) {
            val entities = defaultCampusBins.map { it.toEntity() }
            dao.insertAll(entities)
        }
        // Only seed to Firestore if document does not already exist — never overwrite live status
        scope.launch {
            defaultCampusBins.map { it.toEntity() }.forEach { entity ->
                runCatching {
                    val doc = binsCollection.document(entity.id).get().await()
                    if (!doc.exists()) {
                        binsCollection.document(entity.id).set(entity.toMap()).await()
                        Log.d(TAG, "Seeded initial bin to Firebase: ${entity.name}")
                    }
                }
            }
        }
    }

    override suspend fun getBinById(id: String): CampusBin? {
        val entity = dao.getBinById(id)
        return entity?.toCampusBin() ?: defaultCampusBins.find { it.id == id }
    }

    override suspend fun updateBinStatus(id: String, status: BinStatus) {
        val bin = getBinById(id)
        val now = System.currentTimeMillis()
        if (bin != null) {
            // Guard: When a dustbin is marked with a FAULT / MAINTENANCE,
            // it cannot be marked filled or modified until the fault is resolved to OPERATIONAL
            if (bin.status == BinStatus.MAINTENANCE && status == BinStatus.NEAR_FULL) {
                Log.w(TAG, "Cannot mark bin $id as filled while it has an active fault.")
                return
            }

            val updated = bin.copy(status = status)
            val entity = updated.toEntity()
            dao.insertBin(entity)

            // Direct real-time Firebase sync
            runCatching {
                binsCollection.document(id).set(
                    mapOf(
                        "id" to id,
                        "name" to updated.name,
                        "locationDescription" to updated.locationDescription,
                        "latitude" to updated.latitude,
                        "longitude" to updated.longitude,
                        "acceptedCategoriesCsv" to updated.acceptedCategories.joinToString(",") { it.name },
                        "status" to status.name,
                        "buildingCode" to updated.buildingCode,
                        "lastUpdated" to now
                    ),
                    SetOptions.merge()
                ).await()
                Log.d(TAG, "Bin status updated in real-time in Firebase: $id -> ${status.name}")
            }.onFailure {
                Log.w(TAG, "Firebase bin status update deferred/offline: ${it.message}")
            }
        } else {
            dao.updateBinStatus(id, status)
            runCatching {
                binsCollection.document(id).set(
                    mapOf(
                        "id" to id,
                        "status" to status.name,
                        "lastUpdated" to now
                    ),
                    SetOptions.merge()
                ).await()
                Log.d(TAG, "Bin status updated in real-time in Firebase: $id -> ${status.name}")
            }.onFailure {
                Log.w(TAG, "Firebase bin status update deferred/offline: ${it.message}")
            }
        }
    }

    override suspend fun addBin(bin: CampusBin) {
        initializeSeedData()
        val entity = bin.toEntity()
        // 1. Insert in local Room DB
        dao.insertBin(entity)

        // 2. Store in real time in Firebase
        scope.launch {
            runCatching {
                binsCollection.document(entity.id).set(entity.toMap()).await()
                Log.d(TAG, "New bin stored in real-time in Firebase: ${bin.name}")
            }.onFailure {
                Log.w(TAG, "Firebase push deferred/offline for bin ${bin.name}: ${it.message}")
            }
        }
    }

    private fun CampusBinEntity.toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "name" to name,
        "locationDescription" to locationDescription,
        "latitude" to latitude,
        "longitude" to longitude,
        "acceptedCategoriesCsv" to acceptedCategoriesCsv,
        "status" to status.name,
        "buildingCode" to buildingCode,
        "lastUpdated" to System.currentTimeMillis()
    )

    private fun DocumentSnapshot.toCampusBinEntity(): CampusBinEntity? {
        return try {
            val docId = id
            val id = getString("id") ?: docId
            val fallback = defaultCampusBins.find { it.id == id }
            val name = getString("name") ?: fallback?.name ?: return null
            val locationDesc = getString("locationDescription") ?: fallback?.locationDescription ?: ""
            val lat = getDouble("latitude") ?: fallback?.latitude ?: 31.2536
            val lng = getDouble("longitude") ?: fallback?.longitude ?: 75.7037
            val categories = getString("acceptedCategoriesCsv") ?: fallback?.acceptedCategories?.joinToString(",") { it.name } ?: "RECYCLABLE_DRY"
            val statusStr = getString("status") ?: fallback?.status?.name ?: "OPERATIONAL"
            val status = runCatching { BinStatus.valueOf(statusStr) }.getOrDefault(BinStatus.OPERATIONAL)
            val building = getString("buildingCode") ?: fallback?.buildingCode ?: "LPU Campus"
            CampusBinEntity(
                id = id,
                name = name,
                locationDescription = locationDesc,
                latitude = lat,
                longitude = lng,
                acceptedCategoriesCsv = categories,
                status = status,
                buildingCode = building
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun CampusBinEntity.toCampusBin(): CampusBin {
        val categories = acceptedCategoriesCsv.split(",")
            .mapNotNull { name ->
                runCatching { WasteCategory.valueOf(name.trim()) }.getOrNull()
            }
        return CampusBin(
            id = id,
            name = name,
            locationDescription = locationDescription,
            latitude = latitude,
            longitude = longitude,
            acceptedCategories = if (categories.isEmpty()) listOf(WasteCategory.RECYCLABLE_DRY) else categories,
            status = status,
            buildingCode = buildingCode
        )
    }

    private fun CampusBin.toEntity(): CampusBinEntity {
        return CampusBinEntity(
            id = id,
            name = name,
            locationDescription = locationDescription,
            latitude = latitude,
            longitude = longitude,
            acceptedCategoriesCsv = acceptedCategories.joinToString(",") { it.name },
            status = status,
            buildingCode = buildingCode
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: CampusBinRepositoryImpl? = null

        fun getInstance(dao: CampusBinDao): CampusBinRepositoryImpl {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: CampusBinRepositoryImpl(dao).also { INSTANCE = it }
            }
        }

        // Realistically modeled Lovely Professional University (LPU, Phagwara, Punjab) campus waste stations
        val defaultCampusBins = listOf(
            CampusBin(
                id = "bin_lpu_block34",
                name = "Block 34 CSE & Tech Hub EcoStation",
                locationDescription = "Ground Floor Central Atrium, near Coding Labs & Lift Lobby",
                latitude = 31.2536,
                longitude = 75.7037,
                acceptedCategories = listOf(
                    WasteCategory.PAPER_CARDBOARD,
                    WasteCategory.PLASTIC_METAL,
                    WasteCategory.E_WASTE,
                    WasteCategory.RECYCLABLE_DRY
                ),
                status = BinStatus.OPERATIONAL,
                buildingCode = "Block 34 (CSE)"
            ),
            CampusBin(
                id = "bin_lpu_unimall",
                name = "Central Library & Uni-Mall Station",
                locationDescription = "Level 1 Main Walkway, opposite Food Court entrance",
                latitude = 31.2548,
                longitude = 75.7025,
                acceptedCategories = listOf(
                    WasteCategory.PAPER_CARDBOARD,
                    WasteCategory.PLASTIC_METAL,
                    WasteCategory.ORGANIC_WET,
                    WasteCategory.RECYCLABLE_DRY
                ),
                status = BinStatus.OPERATIONAL,
                buildingCode = "Uni-Mall / Library"
            ),
            CampusBin(
                id = "bin_lpu_unistreet",
                name = "Uni-Street Food Kiosks & Tuck Shops",
                locationDescription = "Pedestrian walkway beside Nescafe & Juice Counters",
                latitude = 31.2550,
                longitude = 75.7045,
                acceptedCategories = listOf(
                    WasteCategory.ORGANIC_WET,
                    WasteCategory.PLASTIC_METAL,
                    WasteCategory.RECYCLABLE_DRY
                ),
                status = BinStatus.NEAR_FULL,
                buildingCode = "Uni-Street"
            ),
            CampusBin(
                id = "bin_lpu_block38",
                name = "Block 38 Robotics & E-Waste Drop-off",
                locationDescription = "2nd Floor Hardware Innovation Lab corridor",
                latitude = 31.2529,
                longitude = 75.7052,
                acceptedCategories = listOf(
                    WasteCategory.E_WASTE,
                    WasteCategory.PLASTIC_METAL
                ),
                status = BinStatus.OPERATIONAL,
                buildingCode = "Block 38 (ECE)"
            ),
            CampusBin(
                id = "bin_lpu_unipolis",
                name = "Baldev Raj Mittal Unipolis Amphitheatre",
                locationDescription = "Open-Air Stage South Perimeter, beside Seating Steps",
                latitude = 31.2540,
                longitude = 75.7058,
                acceptedCategories = listOf(
                    WasteCategory.PLASTIC_METAL,
                    WasteCategory.RECYCLABLE_DRY,
                    WasteCategory.PAPER_CARDBOARD
                ),
                status = BinStatus.OPERATIONAL,
                buildingCode = "Unipolis"
            ),
            CampusBin(
                id = "bin_lpu_sdm",
                name = "Shanti Devi Mittal Auditorium (SDM)",
                locationDescription = "Auditorium Main Reception & Exhibition Hallway",
                latitude = 31.2515,
                longitude = 75.7042,
                acceptedCategories = listOf(
                    WasteCategory.PAPER_CARDBOARD,
                    WasteCategory.PLASTIC_METAL,
                    WasteCategory.RECYCLABLE_DRY
                ),
                status = BinStatus.OPERATIONAL,
                buildingCode = "SDM Auditorium"
            ),
            CampusBin(
                id = "bin_lpu_hostel_bh",
                name = "Hostel Quad (BH-1 & BH-4)",
                locationDescription = "Mess Dining Entrance & Courtyard Recreation Area",
                latitude = 31.2562,
                longitude = 75.7065,
                acceptedCategories = listOf(
                    WasteCategory.ORGANIC_WET,
                    WasteCategory.PLASTIC_METAL,
                    WasteCategory.PAPER_CARDBOARD,
                    WasteCategory.RECYCLABLE_DRY
                ),
                status = BinStatus.OPERATIONAL,
                buildingCode = "Hostel BH-4"
            ),
            CampusBin(
                id = "bin_lpu_hospital",
                name = "LPU Uni-Hospital & Healthcare Clinic",
                locationDescription = "Emergency & Pharmacy Outer Wing, Sanitized Disposal Zone",
                latitude = 31.2508,
                longitude = 75.7018,
                acceptedCategories = listOf(
                    WasteCategory.HAZARDOUS_SANITARY,
                    WasteCategory.GLASS
                ),
                status = BinStatus.OPERATIONAL,
                buildingCode = "Uni-Hospital"
            )
        )
    }
}
