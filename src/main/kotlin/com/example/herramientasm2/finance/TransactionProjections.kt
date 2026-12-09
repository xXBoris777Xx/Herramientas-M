package com.example.herramientasm2.finance

import java.math.BigDecimal

interface TransactionSummaryProjection {
    val category: String
    val type: TransactionType
    val totalAmount: BigDecimal
    val transactionCount: Long
}

interface CategorySpendingProjection {
    val category: String
    val totalAmount: BigDecimal
    val transactionCount: Long
}

interface AccountTransactionTotalsProjection {
    val accountId: Long
    val incomeTotal: BigDecimal
    val expenseTotal: BigDecimal
}

data class TransactionSearchResponse(
    val content: List<TransactionResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int
)
