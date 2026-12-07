package com.example.meuprojeto

import com.example.meuprojeto.data.CpfUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CpfUtilsTest {
    @Test
    fun formatsCpfWithMask() {
        assertEquals("123.456.789-09", CpfUtils.format("12345678909"))
        assertEquals("123.456", CpfUtils.format("123456"))
    }

    @Test
    fun validatesCheckDigitsAndRejectsRepeatedDigits() {
        assertTrue(CpfUtils.isValid("52998224725"))
        assertTrue(CpfUtils.isValid("529.982.247-25"))
        assertFalse(CpfUtils.isValid("52998224720"))
        assertFalse(CpfUtils.isValid("11111111111"))
        assertFalse(CpfUtils.isValid("12345"))
    }
}
