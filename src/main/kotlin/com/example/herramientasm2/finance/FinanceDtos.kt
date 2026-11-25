package com.example.herramientasm2.finance

import jakarta.validation.constraints.DecimalMin
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate

data class CreateAccountRequest(
    @field:NotBlank
    @field:Size(max = 100)
    val name: String,
    val type: AccountType,
    @field:Pattern(regexp = "^[A-Z]{3}$")
    val currency: String = "USD",
    @field:DecimalMin("0.00")
    @field:Digits(integer = 17, fraction = 2)
    val initialBalance: BigDecimal = BigDecimal.ZERO
)

data class CreateTransactionRequest(
    val accountId: Long,
    val type: TransactionType,
    @field:DecimalMin(value = "0.01")
    @field:Digits(integer = 17, fraction = 2)
    val amount: BigDecimal,
    @field:NotBlank
    @field:Size(max = 60)
    val category: String,
    @field:NotBlank
    @field:Size(max = 255)
    val description: String,
    val date: LocalDate
)

data class CreateScheduledPaymentRequest(
    val accountId: Long,
    @field:NotBlank
    @field:Size(max = 120)
    val name: String,
    @field:DecimalMin(value = "0.01")
    @field:Digits(integer = 17, fraction = 2)
    val amount: BigDecimal,
    val dueDate: LocalDate
)

data class AccountResponse(
    val id: Long,
    val name: String,
    val type: AccountType,
    val currency: String,
    val balance: BigDecimal
)

data class TransactionResponse(
    val id: Long,
    val accountId: Long,
    val type: TransactionType,
    val amount: BigDecimal,
    val category: String,
    val description: String,
    val date: LocalDate
)

data class ScheduledPaymentResponse(
    val id: Long,
    val accountId: Long,
    val accountName: String,
    val currency: String,
    val name: String,
    val amount: BigDecimal,
    val dueDate: LocalDate,
    val status: PaymentStatus
)

data class DashboardResponse(
    val accounts: List<AccountResponse>,
    val transactions: List<TransactionResponse>,
    val scheduledPayments: List<ScheduledPaymentResponse>
)
