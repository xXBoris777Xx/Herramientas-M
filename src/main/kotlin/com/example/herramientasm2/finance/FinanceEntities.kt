package com.example.herramientasm2.finance

import com.example.herramientasm2.user.UserEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

enum class AccountType {
    CASH, BANK, SAVINGS, CREDIT_CARD, LOAN
}

enum class TransactionType {
    INCOME, EXPENSE
}

enum class PaymentStatus {
    PENDING, PAID, CANCELLED
}

@Entity
@Table(name = "financial_accounts")
class FinancialAccount(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    var owner: UserEntity? = null,

    @Column(nullable = false, length = 100)
    var name: String = "",

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false, length = 30)
    var type: AccountType = AccountType.BANK,

    @Column(nullable = false, length = 3)
    var currency: String = "USD",

    @Column(name = "initial_balance", nullable = false, precision = 19, scale = 2)
    var initialBalance: BigDecimal = BigDecimal.ZERO,

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    var createdAt: Instant? = null
)

@Entity
@Table(name = "financial_transactions")
class FinancialTransaction(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    var account: FinancialAccount? = null,

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 20)
    var type: TransactionType = TransactionType.EXPENSE,

    @Column(nullable = false, precision = 19, scale = 2)
    var amount: BigDecimal = BigDecimal.ZERO,

    @Column(nullable = false, length = 60)
    var category: String = "",

    @Column(nullable = false, length = 255)
    var description: String = "",

    @Column(name = "transaction_date", nullable = false)
    var date: LocalDate = LocalDate.now(),

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    var createdAt: Instant? = null
)

@Entity
@Table(name = "scheduled_payments")
class ScheduledPayment(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null,

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    var account: FinancialAccount? = null,

    @Column(nullable = false, length = 120)
    var name: String = "",

    @Column(nullable = false, precision = 19, scale = 2)
    var amount: BigDecimal = BigDecimal.ZERO,

    @Column(name = "due_date", nullable = false)
    var dueDate: LocalDate = LocalDate.now(),

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: PaymentStatus = PaymentStatus.PENDING,

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    var createdAt: Instant? = null
)
