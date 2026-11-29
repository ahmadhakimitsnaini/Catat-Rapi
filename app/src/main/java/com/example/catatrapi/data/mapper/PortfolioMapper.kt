package com.example.catatrapi.data.mapper

import com.example.catatrapi.data.local.entity.InvestmentLogEntity
import com.example.catatrapi.data.local.entity.PortfolioEntity
import com.example.catatrapi.domain.model.InvestmentLog
import com.example.catatrapi.domain.model.Portfolio

fun PortfolioEntity.toDomain(): Portfolio = Portfolio(
    id = id,
    assetType = assetType,
    symbol = symbol,
    name = name,
    unit = unit,
    quantity = quantity,
    avgBuyPrice = avgBuyPrice,
    lastPrice = lastPrice,
    lastPriceAt = lastPriceAt,
    priceSource = priceSource,
)

fun Portfolio.toEntity(): PortfolioEntity = PortfolioEntity(
    id = id,
    assetType = assetType,
    symbol = symbol,
    name = name,
    unit = unit,
    quantity = quantity,
    avgBuyPrice = avgBuyPrice,
    lastPrice = lastPrice,
    lastPriceAt = lastPriceAt,
    priceSource = priceSource,
)

fun InvestmentLogEntity.toDomain(): InvestmentLog = InvestmentLog(
    id = id,
    portfolioId = portfolioId,
    walletId = walletId,
    transactionId = transactionId,
    type = type,
    quantity = quantity,
    price = price,
    fee = fee,
    realizedPl = realizedPl,
    createdAt = createdAt,
)

fun InvestmentLog.toEntity(): InvestmentLogEntity = InvestmentLogEntity(
    id = id,
    portfolioId = portfolioId,
    walletId = walletId,
    transactionId = transactionId,
    type = type,
    quantity = quantity,
    price = price,
    fee = fee,
    realizedPl = realizedPl,
    createdAt = createdAt,
)
