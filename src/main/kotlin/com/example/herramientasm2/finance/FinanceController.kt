package com.example.herramientasm2.finance

import jakarta.validation.Valid
import org.springframework.format.annotation.DateTimeFormat
import org.springframework.http.HttpStatus
import org.springframework.security.core.Authentication
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal
import java.time.LocalDate

@RestController
@RequestMapping("/api")
class FinanceController(private val finance: FinanceService) {
    @GetMapping("/accounts")
    fun accounts(authentication: Authentication): List<AccountResponse> =
        finance.listAccounts(authentication.name)

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    fun createAccount(
        authentication: Authentication,
        @Valid @RequestBody request: CreateAccountRequest
    ): AccountResponse = finance.createAccount(authentication.name, request)

    @GetMapping("/transactions")
    fun transactions(
        authentication: Authentication,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate
    ): List<TransactionResponse> = finance.listTransactions(authentication.name, from, to)

    @GetMapping("/transactions/search")
    fun searchTransactions(
        authentication: Authentication,
        @RequestParam(required = false) type: TransactionType?,
        @RequestParam(required = false) category: String?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate?,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate?,
        @RequestParam(required = false) minAmount: BigDecimal?,
        @RequestParam(required = false) maxAmount: BigDecimal?,
        @RequestParam(required = false) accountId: Long?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int
    ): TransactionSearchResponse = finance.searchTransactions(
        email = authentication.name,
        type = type,
        category = category,
        from = from,
        to = to,
        minAmount = minAmount,
        maxAmount = maxAmount,
        accountId = accountId,
        page = page,
        size = size
    )

    @GetMapping("/transactions/search-by-description")
    fun searchTransactionsByDescription(
        authentication: Authentication,
        @RequestParam text: String
    ): List<TransactionResponse> =
        finance.searchTransactionsByDescription(authentication.name, text)

    @GetMapping("/transactions/summary")
    fun transactionSummary(
        authentication: Authentication,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate
    ): List<TransactionSummaryProjection> =
        finance.summarizeTransactionsByCategoryAndType(authentication.name, from, to)

    @GetMapping("/transactions/category-spending")
    fun categorySpending(
        authentication: Authentication,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate
    ): List<CategorySpendingProjection> =
        finance.expenseTotalsByCategory(authentication.name, from, to)

    @PostMapping("/transactions")
    @ResponseStatus(HttpStatus.CREATED)
    fun createTransaction(
        authentication: Authentication,
        @Valid @RequestBody request: CreateTransactionRequest
    ): TransactionResponse = finance.createTransaction(authentication.name, request)

    @GetMapping("/payments")
    fun payments(
        authentication: Authentication,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate
    ): List<ScheduledPaymentResponse> = finance.listPayments(authentication.name, from, to)

    @PostMapping("/payments")
    @ResponseStatus(HttpStatus.CREATED)
    fun createPayment(
        authentication: Authentication,
        @Valid @RequestBody request: CreateScheduledPaymentRequest
    ): ScheduledPaymentResponse = finance.createPayment(authentication.name, request)

    @PostMapping("/payments/{id}/pay")
    fun markPaymentPaid(
        authentication: Authentication,
        @PathVariable id: Long
    ): ScheduledPaymentResponse = finance.markPaymentPaid(authentication.name, id)

    @GetMapping("/dashboard")
    fun dashboard(
        authentication: Authentication,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) from: LocalDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) to: LocalDate
    ): DashboardResponse = finance.dashboard(authentication.name, from, to)
}
