package com.example.catatrapi.data.repository

import com.example.catatrapi.data.local.dao.NetWorthSnapshotDao
import com.example.catatrapi.data.mapper.toDomain
import com.example.catatrapi.data.mapper.toEntity
import com.example.catatrapi.domain.model.NetWorthSnapshot
import com.example.catatrapi.domain.repository.NetWorthSnapshotRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class NetWorthSnapshotRepositoryImpl @Inject constructor(
    private val netWorthSnapshotDao: NetWorthSnapshotDao,
) : NetWorthSnapshotRepository {

    override fun observeAllSnapshots(): Flow<List<NetWorthSnapshot>> =
        netWorthSnapshotDao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeSnapshotsFrom(fromEpochDay: Long): Flow<List<NetWorthSnapshot>> =
        netWorthSnapshotDao.observeFrom(fromEpochDay).map { list -> list.map { it.toDomain() } }

    override fun observeLatestSnapshotOnOrBefore(targetEpochDay: Long): Flow<NetWorthSnapshot?> =
        netWorthSnapshotDao.observeLatestOnOrBefore(targetEpochDay).map { it?.toDomain() }

    override suspend fun getAllSnapshots(): List<NetWorthSnapshot> =
        netWorthSnapshotDao.getAll().map { it.toDomain() }

    override suspend fun getLatestSnapshotOnOrBefore(targetEpochDay: Long): NetWorthSnapshot? =
        netWorthSnapshotDao.getLatestOnOrBefore(targetEpochDay)?.toDomain()

    override suspend fun upsertSnapshot(snapshot: NetWorthSnapshot) {
        netWorthSnapshotDao.upsert(snapshot.toEntity())
    }
}
