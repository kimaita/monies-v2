package com.kimaita.monies.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransferLineTest {

    /** Each side is named by its direction and signed as its effect on the balance; nothing moved gives no line. */
    @Test
    fun namesEachSide() {
        assertEquals("From M-Shwari +1,000 · to Fuliza −329.27", transferLine(1000.0, -329.27))
        assertEquals("To M-Shwari −2,000", transferLine(-2000.0, 0.0))
        assertEquals("From M-Shwari +0.20 · from Fuliza +125.45", transferLine(0.2, 125.45))
        assertNull(transferLine(0.0, 0.004))
    }
}
