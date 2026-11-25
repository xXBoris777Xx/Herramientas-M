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
