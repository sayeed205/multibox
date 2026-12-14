package com.hitarashi.multibox.shared.ui.util

import kotlin.test.Test
import kotlin.test.assertEquals

class MultiboxFormattersTest {

    @Test
    fun formatFixedDecimal_handlesZeroOneAndTwoDecimalsAndSigns() {
        assertEquals("16", formatFixedDecimal(16.2f, decimals = 0))
        assertEquals("16", formatFixedDecimal(15.6f, decimals = 0))
        assertEquals("1.0", formatFixedDecimal(1.0f, decimals = 1))
        assertEquals("+0.5", formatFixedDecimal(0.5f, decimals = 1, signed = true))
        assertEquals("-1.2", formatFixedDecimal(-1.2f, decimals = 1, signed = true))
        assertEquals("0.0", formatFixedDecimal(0.0f, decimals = 1, signed = true))
        assertEquals("1.25", formatFixedDecimal(1.25f, decimals = 2))
        assertEquals("0.75", formatFixedDecimal(0.75f, decimals = 2))
    }
}
