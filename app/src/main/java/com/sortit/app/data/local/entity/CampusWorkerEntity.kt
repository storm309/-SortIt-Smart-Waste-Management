package com.sortit.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Room Database Entity for Campus Facility Staff & Workers
 * Stored locally in SQLite Room DB and synced real-time with Firebase Firestore
 */
@Entity(tableName = "campus_workers")
data class CampusWorkerEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val staffId: String,
    val assignedZone: String,
    val phone: String,
    val isOnDuty: Boolean = true,
    val binsEmptiedToday: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis()
)
