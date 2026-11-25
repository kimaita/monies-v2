package com.kimaita.monies.models

import java.time.LocalDateTime

data class Transaction(
    val id: Long,
    val message: String,
    val amount: Double,
    val cost: Double?,
    val code: String,
    val transactionTime: LocalDateTime?,
    val subject: Subject?,
    val type: TransactionType,
    val category: Category?,
    val isInc: Boolean,
    /** The line's balance after this transaction, as its SMS gave it; null when it gave none. */
    val balance: Double? = null,
    /** The Fuliza loan that funded this payment, wholly or in part; null when none did. */
    val fuliza: Fuliza? = null,
) {
    val total = amount + (cost ?: 0.0)
}

/** A Fuliza loan behind a payment: what it lent, its fee, and its message. */
data class Fuliza(val amount: Double, val fee: Double, val message: String) {
    /** Whether it paid for all of [payment], fee included or not. */
    fun covers(payment: Double) = amount >= payment - 0.005
}
