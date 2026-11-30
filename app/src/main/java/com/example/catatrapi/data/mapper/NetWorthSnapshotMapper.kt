package com.example.catatrapi.data.mapper

import com.example.catatrapi.data.local.entity.NetWorthSnapshotEntity
import com.example.catatrapi.domain.model.NetWorthSnapshot

fun NetWorthSnapshotEntity.toDomain(): NetWorthSnapshot = NetWorthSnapshot(
    dateEpochDay = date,
    cash = cash,
    investment = investment,
    netWorth = netWorth,
)

fun NetWorthSnapshot.toEntity(): NetWorthSnapshotEntity = NetWorthSnapshotEntity(
    date = dateEpochDay,
    cash = cash,
    investment = investment,
    netWorth = netWorth,
)
