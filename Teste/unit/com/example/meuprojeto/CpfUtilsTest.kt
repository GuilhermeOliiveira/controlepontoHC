package com.example.meuprojeto

import com.example.meuprojeto.data.CpfUtils
import com.example.meuprojeto.ui.CpfOffsetMapping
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

    @Test
    fun cpfOffsetMappingPreservesMonotonicBidirectionalCursorPositions() {
        for (len in 0..11) {
            val digits = "12345678901".take(len)
            val formatted = CpfUtils.format(digits)
            val mapping = CpfOffsetMapping(
                originalLength = digits.length,
                transformedLength = formatted.length
            )

            var prevTransformed = -1
            for (origOffset in 0..digits.length) {
                val transformedOffset = mapping.originalToTransformed(origOffset)
                assertTrue(
                    "Offset transformado fora do intervalo para len=$len orig=$origOffset",
                    transformedOffset in 0..formatted.length
                )
                assertTrue(
                    "Mapeamento originalToTransformed não monotônico para len=$len",
                    transformedOffset >= prevTransformed
                )
                prevTransformed = transformedOffset
                assertEquals(origOffset, mapping.transformedToOriginal(transformedOffset))
            }

            var prevOriginal = -1
            for (transOffset in 0..formatted.length) {
                val origOffset = mapping.transformedToOriginal(transOffset)
                assertTrue(
                    "Offset original fora do intervalo para len=$len trans=$transOffset",
                    origOffset in 0..digits.length
                )
                assertTrue(
                    "Mapeamento transformedToOriginal não monotônico para len=$len",
                    origOffset >= prevOriginal
                )
                prevOriginal = origOffset
            }
        }
    }
}
