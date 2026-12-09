package com.example.herramientasm2.finance

import com.example.herramientasm2.user.UserEntity
import org.springframework.data.jpa.domain.Specification
import java.math.BigDecimal
import java.time.LocalDate

object TransactionSpecifications {
    fun search(
        email: String,
        type: TransactionType?,
        category: String?,
        from: LocalDate?,
        to: LocalDate?,
        minAmount: BigDecimal?,
        maxAmount: BigDecimal?,
        accountId: Long?
    ): Specification<FinancialTransaction> =
        Specification { root, _, criteriaBuilder ->
            val predicates = mutableListOf(
                criteriaBuilder.equal(
                    criteriaBuilder.lower(
                        root.get<FinancialAccount>("account")
                            .get<UserEntity>("owner")
                            .get("email")
                    ),
                    email.lowercase()
                )
            )
            type?.let {
                predicates.add(criteriaBuilder.equal(root.get<TransactionType>("type"), it))
            }
            category?.trim()?.takeIf(String::isNotEmpty)?.let {
                predicates.add(
                    criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("category")),
                        "%${it.lowercase()}%"
                    )
                )
            }
            from?.let { predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("date"), it)) }
            to?.let { predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("date"), it)) }
            minAmount?.let { predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("amount"), it)) }
            maxAmount?.let { predicates.add(criteriaBuilder.lessThanOrEqualTo(root.get("amount"), it)) }
            accountId?.let {
                predicates.add(
                    criteriaBuilder.equal(
                        root.get<FinancialAccount>("account").get<Long>("id"),
                        it
                    )
                )
            }
            criteriaBuilder.and(*predicates.toTypedArray())
        }
}
