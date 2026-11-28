package com.sortit.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.sortit.app.data.local.entity.CampusWorkerEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for Campus Facility Staff & Workers
 * Supports full local Room CRUD operations and real-time Flow observability
 */
@Dao
interface CampusWorkerDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorker(worker: CampusWorkerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(workers: List<CampusWorkerEntity>)

    @Update
    suspend fun updateWorker(worker: CampusWorkerEntity): Int

    @Delete
    suspend fun deleteWorker(worker: CampusWorkerEntity): Int

    @Query("DELETE FROM campus_workers WHERE id = :id")
    suspend fun deleteById(id: String): Int

    @Query("SELECT * FROM campus_workers ORDER BY name ASC")
    fun getAllWorkersFlow(): Flow<List<CampusWorkerEntity>>

    @Query("SELECT * FROM campus_workers WHERE id = :id LIMIT 1")
    suspend fun getWorkerById(id: String): CampusWorkerEntity?

    @Query("SELECT COUNT(*) FROM campus_workers")
    suspend fun getWorkerCount(): Int

    @Query("DELETE FROM campus_workers")
    suspend fun deleteAll()

    @Query("DELETE FROM campus_workers WHERE name = 'New Member' OR name = '' OR id LIKE 'guest_%' OR id IN ('w1', 'w2', 'w3', 'w4')")
    suspend fun purgeInvalidWorkers()
}
