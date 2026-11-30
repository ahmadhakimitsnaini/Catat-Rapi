package com.example.catatrapi.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.catatrapi.data.local.entity.NetWorthSnapshotEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NetWorthSnapshotDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(snapshot: NetWorthSnapshotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(snapshots: List<NetWorthSnapshotEntity>)

    @Query("SELECT * FROM net_worth_snapshots ORDER BY date ASC")
    fun observeAll(): Flow<List<NetWorthSnapshotEntity>>

    @Query("SELECT * FROM net_worth_snapshots ORDER BY date ASC")
    suspend fun getAll(): List<NetWorthSnapshotEntity>

    @Query("SELECT * FROM net_worth_snapshots WHERE date >= :fromEpochDay ORDER BY date ASC")
    fun observeFrom(fromEpochDay: Long): Flow<List<NetWorthSnapshotEntity>>

    @Query("SELECT * FROM net_worth_snapshots WHERE date <= :targetEpochDay ORDER BY date DESC LIMIT 1")
    fun observeLatestOnOrBefore(targetEpochDay: Long): Flow<NetWorthSnapshotEntity?>

    @Query("SELECT * FROM net_worth_snapshots WHERE date <= :targetEpochDay ORDER BY date DESC LIMIT 1")
    suspend fun getLatestOnOrBefore(targetEpochDay: Long): NetWorthSnapshotEntity?
}
