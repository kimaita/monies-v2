package com.kimaita.monies.data.database.models 

import androidx.room.Embedded
import androidx.room.Relation

/**
 * A data class to hold a Transaction and its related information.
 * This is used to efficiently load and display comprehensive transaction
 * details in the UI from a single database query.
 */
data class TransactionWithDetails(

    @Embedded val transaction: Transaction,

    @Relation(
        parentColumn = "subject", entityColumn = "id"
    ) val subject: Subject?,

    @Relation(
        parentColumn = "transactionType", entityColumn = "id"
    ) val type: TransactionType,

    @Relation(
        parentColumn = "transactionCategory", entityColumn = "id"
    ) val category: Category?,

    /** Every row with this row's code, itself included: a Fuliza loan shares the code of the payment it funded. */
    @Relation(
        parentColumn = "transactionCode", entityColumn = "transactionCode", entity = Transaction::class
    ) val sameCode: List<TransactionWithType> = emptyList(),
) {
    /** The Fuliza loan that funded this payment, if one did. */
    val fulizaLoan: Transaction?
        get() = if (type.name == FULIZA_LOAN) null
        else sameCode.firstOrNull { it.type.name == FULIZA_LOAN && it.transaction.id != transaction.id }?.transaction
}

/** A row and its type, for [TransactionWithDetails.sameCode]. */
data class TransactionWithType(
    @Embedded val transaction: Transaction,
    @Relation(parentColumn = "transactionType", entityColumn = "id") val type: TransactionType,
)