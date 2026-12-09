package com.example.herramientasm2.finance

import com.example.herramientasm2.user.UserRepository
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import java.time.LocalDate
import java.math.BigDecimal

@Service
class FinanceService(
    private val users: UserRepository,
    private val accounts: FinancialAccountRepository,
    private val transactions: FinancialTransactionRepository,
    private val payments: ScheduledPaymentRepository
) {
    @Transactional(readOnly = true)
    fun listAccounts(email: String): List<AccountResponse> {
        val ownedAccounts = accounts.findAllByOwnerEmailIgnoreCaseOrderById(email)
        if (ownedAccounts.isEmpty()) return emptyList()

        val totalsByAccount = transactions.summarizeBalanceChangesByAccount(
            ownedAccounts.mapNotNull(FinancialAccount::id)
        ).associateBy(AccountTransactionTotalsProjection::accountId)

        return ownedAccounts.map { account ->
            accountResponse(account, totalsByAccount[requireNotNull(account.id)])
        }
    }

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
        return accountResponse(account, null)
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
            .findAllByAccount_Owner_EmailIgnoreCaseAndDateBetweenOrderByDateDescIdDesc(email, from, to)
            .map(::transactionResponse)
    }

    @Transactional(readOnly = true)
    fun searchTransactions(
        email: String,
        type: TransactionType?,
        category: String?,
        from: LocalDate?,
        to: LocalDate?,
        minAmount: BigDecimal?,
        maxAmount: BigDecimal?,
        accountId: Long?,
        page: Int,
        size: Int
    ): TransactionSearchResponse {
        if (from != null && to != null) validateDateRange(from, to)
        if (minAmount != null && minAmount < BigDecimal.ZERO) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "El importe mínimo no puede ser negativo")
        }
        if (maxAmount != null && maxAmount < BigDecimal.ZERO) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "El importe máximo no puede ser negativo")
        }
        if (minAmount != null && maxAmount != null && minAmount > maxAmount) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "El importe mínimo supera al máximo")
        }
        if (page < 0 || size !in 1..100) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "La página debe ser >= 0 y el tamaño estar entre 1 y 100")
        }
        val pageable = PageRequest.of(
            page,
            size,
            Sort.by(Sort.Order.desc("date"), Sort.Order.desc("id"))
        )
        val result = transactions.findAll(
            TransactionSpecifications.search(email, type, category, from, to, minAmount, maxAmount, accountId),
            pageable
        )
        return TransactionSearchResponse(
            content = result.content.map(::transactionResponse),
            page = result.number,
            size = result.size,
            totalElements = result.totalElements,
            totalPages = result.totalPages
        )
    }

    @Transactional(readOnly = true)
    fun searchTransactionsByDescription(email: String, description: String): List<TransactionResponse> {
        if (description.isBlank()) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "El texto de búsqueda no puede estar vacío")
        }
        return transactions
            .findTop20ByAccount_Owner_EmailIgnoreCaseAndDescriptionContainingIgnoreCaseOrderByDateDescIdDesc(
                email,
                description.trim()
            )
            .map(::transactionResponse)
    }

    @Transactional(readOnly = true)
    fun summarizeTransactionsByCategoryAndType(
        email: String,
        from: LocalDate,
        to: LocalDate
    ): List<TransactionSummaryProjection> {
        validateDateRange(from, to)
        return transactions.summarizeByCategoryAndType(email, from, to)
    }

    @Transactional(readOnly = true)
    fun expenseTotalsByCategory(
        email: String,
        from: LocalDate,
        to: LocalDate
    ): List<CategorySpendingProjection> {
        validateDateRange(from, to)
        return transactions.findExpenseTotalsByCategoryNative(email, from, to)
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

    private fun accountResponse(
        account: FinancialAccount,
        totals: AccountTransactionTotalsProjection?
    ): AccountResponse {
        val id = requireNotNull(account.id)
        val isLiability = account.type == AccountType.CREDIT_CARD || account.type == AccountType.LOAN
        val income = totals?.incomeTotal ?: BigDecimal.ZERO
        val expenses = totals?.expenseTotal ?: BigDecimal.ZERO
        val balanceChanges = if (isLiability) expenses - income else income - expenses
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
