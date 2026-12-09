package com.example.herramientasm2.finance

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.math.BigDecimal
import java.time.LocalDate

interface FinancialAccountRepository : JpaRepository<FinancialAccount, Long> {
    fun findAllByOwnerEmailIgnoreCaseOrderById(email: String): List<FinancialAccount>
    fun findByIdAndOwnerEmailIgnoreCase(id: Long, email: String): FinancialAccount?
}

interface FinancialTransactionRepository :
    JpaRepository<FinancialTransaction, Long>,
    JpaSpecificationExecutor<FinancialTransaction> {

    @Query(
        """
        select t.account.id as accountId,
               sum(case when t.type = :income then t.amount else 0 end) as incomeTotal,
               sum(case when t.type = :expense then t.amount else 0 end) as expenseTotal
        from FinancialTransaction t
        where t.account.id in :accountIds
        group by t.account.id
        """
    )
    fun summarizeBalanceChangesByAccount(
        @Param("accountIds") accountIds: Collection<Long>,
        @Param("income") income: TransactionType = TransactionType.INCOME,
        @Param("expense") expense: TransactionType = TransactionType.EXPENSE
    ): List<AccountTransactionTotalsProjection>

    @EntityGraph(attributePaths = ["account"])
    fun findAllByAccount_Owner_EmailIgnoreCaseAndDateBetweenOrderByDateDescIdDesc(
        email: String,
        from: LocalDate,
        to: LocalDate
    ): List<FinancialTransaction>

    fun findTop20ByAccount_Owner_EmailIgnoreCaseAndDescriptionContainingIgnoreCaseOrderByDateDescIdDesc(
        email: String,
        description: String
    ): List<FinancialTransaction>

    @Query(
        """
        select t.category as category,
               t.type as type,
               sum(t.amount) as totalAmount,
               count(t.id) as transactionCount
        from FinancialTransaction t
        where lower(t.account.owner.email) = lower(:email)
          and t.date between :from and :to
        group by t.category, t.type
        order by t.category, t.type
        """
    )
    fun summarizeByCategoryAndType(
        @Param("email") email: String,
        @Param("from") from: LocalDate,
        @Param("to") to: LocalDate
    ): List<TransactionSummaryProjection>

    @Query(
        value = """
            select t.category as "category",
                   sum(t.amount) as "totalAmount",
                   count(t.id) as "transactionCount"
            from financial_transactions t
            join financial_accounts a on a.id = t.account_id
            join users u on u.id = a.owner_id
            where u.email ilike :email
              and t.transaction_date between :from and :to
              and t.transaction_type = 'EXPENSE'
            group by t.category
            order by sum(t.amount) desc, t.category
        """,
        nativeQuery = true
    )
    fun findExpenseTotalsByCategoryNative(
        @Param("email") email: String,
        @Param("from") from: LocalDate,
        @Param("to") to: LocalDate
    ): List<CategorySpendingProjection>
}

interface ScheduledPaymentRepository : JpaRepository<ScheduledPayment, Long> {
    @EntityGraph(attributePaths = ["account"])
    fun findAllByAccountOwnerEmailIgnoreCaseAndDueDateBetweenOrderByDueDateAsc(
        email: String,
        from: LocalDate,
        to: LocalDate
    ): List<ScheduledPayment>

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query(
        """
        select p from ScheduledPayment p
        where p.id = :id and lower(p.account.owner.email) = lower(:email)
        """
    )
    fun findOwnedPaymentForUpdate(@Param("id") id: Long, @Param("email") email: String): ScheduledPayment?
}
