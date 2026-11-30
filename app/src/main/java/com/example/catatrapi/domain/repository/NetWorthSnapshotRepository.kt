package com.example.catatrapi.domain.repository

import com.example.catatrapi.domain.model.NetWorthSnapshot
import kotlinx.coroutines.flow.Flow

interface NetWorthSnapshotRepository {
    fun observeAllSnapshots(): Flow<List<NetWorthSnapshot>>
    fun observeSnapshotsFrom(fromEpochDay: Long): Flow<List<NetWorthSnapshot>>
    fun observeLatestSnapshotOnOrBefore(targetEpochDay: Long): Flow<NetWorthSnapshot?>
    suspend fun getAllSnapshots(): List<NetWorthSnapshot>
    suspend fun getLatestSnapshotOnOrBefore(targetEpochDay: Long): NetWorthSnapshot?
    suspend fun upsertSnapshot(snapshot: NetWorthSnapshot)
}
