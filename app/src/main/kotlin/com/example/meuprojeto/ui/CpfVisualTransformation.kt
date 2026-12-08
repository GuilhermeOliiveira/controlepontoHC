package com.example.meuprojeto.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.meuprojeto.data.CpfUtils

/**
 * Aplica a máscara visual de CPF (`000.000.000-00`) sobre os dígitos puros,
 * preservando o mapeamento exato de cursor para digitação, backspace e colagem sem saltos.
 */
class CpfVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = CpfUtils.digitsOnly(text.text)
        val formatted = CpfUtils.format(digits)
        return TransformedText(
            text = AnnotatedString(formatted),
            offsetMapping = CpfOffsetMapping(
                originalLength = digits.length,
                transformedLength = formatted.length
            )
        )
    }
}

internal class CpfOffsetMapping(
    private val originalLength: Int,
    private val transformedLength: Int
) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int {
        val clamped = offset.coerceIn(0, originalLength)
        val transformed = when {
            clamped <= 3 -> clamped
            clamped <= 6 -> clamped + 1
            clamped <= 9 -> clamped + 2
            else -> clamped + 3
        }
        return transformed.coerceIn(0, transformedLength)
    }

    override fun transformedToOriginal(offset: Int): Int {
        val clamped = offset.coerceIn(0, transformedLength)
        val original = when {
            clamped <= 3 -> clamped
            clamped <= 7 -> clamped - 1
            clamped <= 11 -> clamped - 2
            else -> clamped - 3
        }
        return original.coerceIn(0, originalLength)
    }
}
