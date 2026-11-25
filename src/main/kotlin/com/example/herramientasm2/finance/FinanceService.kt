package com.example.herramientasm2.finance

import com.example.herramientasm2.user.UserRepository
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDate

@Service
class FinanceService(
    private val users: UserRepository,
    private val accounts: FinancialAccountRepository,
    private val transactions: FinancialTransactionRepository,
    private val payments: ScheduledPaymentRepository
) {
    @Transactional(readOnly = true)
    fun listAccounts(email: String): List<AccountResponse> =
        accounts.findAllByOwnerEmailIgnoreCaseOrderById(email).map(::accountResponse)

    @Transactional
    fun createAccount(email: String, request: CreateAccountRequest): AccountResponse {
        val owner = users.findByEmailIgnoreCase(email)
            .orElseThrow { ResponseStatusException(HttpStatus.UNAUTHORIZED) }
        val account = accounts.save(
            FinancialAccount(
                owner = owner,
                name = request.name.trim(),
                type = request.type,
                currency = request.currency,
                initialBalance = request.initialBalance
            )
        )
        return accountResponse(account)
    }

    @Transactional
    fun createTransaction(email: String, request: CreateTransactionRequest): TransactionResponse {
        val account = ownedAccount(request.accountId, email)
        return transactionResponse(
            transactions.save(
                FinancialTransaction(
                    account = account,
                    type = request.type,
                    amount = request.amount,
                    category = request.category.trim(),
                    description = request.description.trim(),
                    date = request.date
                )
            )
        )
    }

    @Transactional(readOnly = true)
    fun listTransactions(email: String, from: LocalDate, to: LocalDate): List<TransactionResponse> {
        validateDateRange(from, to)
        return transactions
            .findAllByAccountOwnerEmailIgnoreCaseAndDateBetweenOrderByDateDesc(email, from, to)
            .map(::transactionResponse)
    }

    @Transactional
    fun createPayment(email: String, request: CreateScheduledPaymentRequest): ScheduledPaymentResponse {
        val account = ownedAccount(request.accountId, email)
        return paymentResponse(
            payments.save(
                ScheduledPayment(
                    account = account,
                    name = request.name.trim(),
                    amount = request.amount,
                    dueDate = request.dueDate
                )
            )
        )
    }

    @Transactional(readOnly = true)
    fun listPayments(email: String, from: LocalDate, to: LocalDate): List<ScheduledPaymentResponse> {
        validateDateRange(from, to)
        return payments
            .findAllByAccountOwnerEmailIgnoreCaseAndDueDateBetweenOrderByDueDateAsc(email, from, to)
            .map(::paymentResponse)
    }

    @Transactional
    fun markPaymentPaid(email: String, paymentId: Long): ScheduledPaymentResponse {
        val payment = payments.findOwnedPaymentForUpdate(paymentId, email)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró el pago programado")
        if (payment.status != PaymentStatus.PENDING) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "El pago ya fue procesado")
        }

        val account = requireNotNull(payment.account)
        transactions.save(
            FinancialTransaction(
                account = account,
                type = TransactionType.EXPENSE,
                amount = payment.amount,
                category = "Pago programado",
                description = payment.name,
                date = payment.dueDate
            )
        )
        payment.status = PaymentStatus.PAID
        return paymentResponse(payment)
    }

    @Transactional(readOnly = true)
    fun dashboard(email: String, from: LocalDate, to: LocalDate): DashboardResponse {
        validateDateRange(from, to)
        return DashboardResponse(
            accounts = listAccounts(email),
            transactions = listTransactions(email, from, to),
            scheduledPayments = listPayments(email, from, to)
        )
    }

    private fun ownedAccount(accountId: Long, email: String): FinancialAccount =
        accounts.findByIdAndOwnerEmailIgnoreCase(accountId, email)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "No se encontró la cuenta")

    private fun accountResponse(account: FinancialAccount): AccountResponse {
        val id = requireNotNull(account.id)
        val isLiability = account.type == AccountType.CREDIT_CARD || account.type == AccountType.LOAN
        val balanceChanges = transactions.sumBalanceChanges(id, liability = isLiability)
        return AccountResponse(
            id = id,
            name = account.name,
            type = account.type,
            currency = account.currency,
            balance = account.initialBalance + balanceChanges
        )
    }

    private fun transactionResponse(transaction: FinancialTransaction) = TransactionResponse(
        id = requireNotNull(transaction.id),
        accountId = requireNotNull(transaction.account?.id),
        type = transaction.type,
        amount = transaction.amount,
        category = transaction.category,
        description = transaction.description,
        date = transaction.date
    )

    private fun paymentResponse(payment: ScheduledPayment): ScheduledPaymentResponse {
        val account = requireNotNull(payment.account)
        return ScheduledPaymentResponse(
            id = requireNotNull(payment.id),
            accountId = requireNotNull(account.id),
            accountName = account.name,
            currency = account.currency,
            name = payment.name,
            amount = payment.amount,
            dueDate = payment.dueDate,
            status = payment.status
        )
    }

    private fun validateDateRange(from: LocalDate, to: LocalDate) {
        if (to.isBefore(from)) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha final debe ser posterior a la inicial")
        }
    }
}
