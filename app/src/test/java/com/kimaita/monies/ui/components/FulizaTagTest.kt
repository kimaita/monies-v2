package com.kimaita.monies.ui.components

import com.kimaita.monies.models.Fuliza
import com.kimaita.monies.models.Transaction
import com.kimaita.monies.models.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FulizaTagTest {

    private fun payment(amount: Double, fuliza: Fuliza?) = Transaction(
        id = 1, message = "", amount = amount, cost = 0.0, code = "NT275FCR4S", transactionTime = null,
        subject = null, type = TransactionType(id = 1, name = "send_money", isInc = false, displayName = "Send Money"),
        category = null, isInc = false, fuliza = fuliza,
    )

    /** A loan for the whole payment says only "Fuliza"; one for part of it gives the amount lent. */
    @Test
    fun wholeOrPart() {
        assertEquals("Fuliza", fulizaTag(payment(60.0, Fuliza(60.0, 0.6, ""))))
        assertEquals("Fuliza 400", fulizaTag(payment(1250.0, Fuliza(400.0, 4.0, ""))))
        assertNull(fulizaTag(payment(60.0, null)))
    }
}
