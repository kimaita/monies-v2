package com.kimaita.monies.models

import com.kimaita.monies.services.mpesaSamples
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderTest {

    @Test
    fun balanceEnquiriesAreNotTransactions() {
        val bodies = listOf(
            "TKL1ABC2DE Confirmed. Your account balance was: M-PESA Account : Ksh1,234.56 Business Account : Ksh0.00 on 1/12/25 at 9:00 AM. Transaction cost, Ksh0.00. Amount you can transact within the day is 499,000.00.",
            "NAB1CD2EF3 Confirmed. Your M-PESA balance was Ksh1,234.56 on 3/2/19 at 7:05 PM. Transaction cost, Ksh0.00.",
            "TKL1ABC2DE\n Confirmed. Your account balance was: M-PESA Account : Ksh1,234.56 on 1/12/25 at 9:00 AM.",
            "tkl1abc2de  confirmed   YOUR ACCOUNT BALANCE WAS: M-PESA Account : Ksh1.00",
        )
        for (body in bodies) assertFalse(body, Provider.MPESA.looksLikeTransaction(body))
    }

    @Test
    fun unmatchedTransactionsStillLookLikeTransactions() {
        val bodies = listOf(
            "TKL1ABC2DE Confirmed. Ksh500.00 sent to SOMEONE NEW on 1/12/25 at 9:00 AM. New M-PESA balance is Ksh1,234.56.",
            "TKL1ABC2DE Confirmed. Ksh500.00 paid. Your M-PESA balance was Ksh1.00",
        )
        for (body in bodies) assertTrue(body, Provider.MPESA.looksLikeTransaction(body))
    }

    /**
     * The one "Dear customer" M-Shwari sample has no transaction code, so the gate never accepted it;
     * the patterns parse it before the gate is reached.
     */
    @Test
    fun everyCodedMpesaSampleLooksLikeATransaction() {
        for (sample in mpesaSamples.filterNot { it.body.startsWith("Dear customer") }) assertTrue(sample.body, Provider.MPESA.looksLikeTransaction(sample.body))
    }
}
