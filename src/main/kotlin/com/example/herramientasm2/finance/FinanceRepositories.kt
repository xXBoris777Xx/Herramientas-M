package com.example.herramientasm2.finance

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.math.BigDecimal
import java.time.LocalDate

interface FinancialAccountRepository : JpaRepository<FinancialAccount, Long> {
    fun findAllByOwnerEmailIgnoreCaseOrderById(email: String): List<FinancialAccount>
    fun findByIdAndOwnerEmailIgnoreCase(id: Long, email: String): FinancialAccount?
}

interface FinancialTransactionRepository : JpaRepository<FinancialTransaction, Long> {
    @Query(
        """
        select coalesce(sum(case
            when :liability = true and t.type = :income then -t.amount
            when :liability = true then t.amount
            when t.type = :income then t.amount
            else -t.amount
        end), 0)
        from FinancialTransaction t
        where t.account.id = :accountId
        """
    )
    fun sumBalanceChanges(
        @Param("accountId") accountId: Long,
        @Param("income") income: TransactionType = TransactionType.INCOME,
        @Param("liability") liability: Boolean
    ): BigDecimal

    fun findAllByAccountOwnerEmailIgnoreCaseAndDateBetweenOrderByDateDesc(
        email: String,
        from: LocalDate,
        to: LocalDate
    ): List<FinancialTransaction>
}

interface ScheduledPaymentRepository : JpaRepository<ScheduledPayment, Long> {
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
