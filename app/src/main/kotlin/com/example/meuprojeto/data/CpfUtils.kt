package com.example.meuprojeto.data

/**
 * Formatação e validação de CPF brasileiro (com verificação dos dígitos verificadores).
 */
object CpfUtils {
    fun digitsOnly(input: String): String = input.filter { it.isDigit() }.take(11)

    fun format(input: String): String {
        val d = digitsOnly(input)
        return buildString {
            for (i in d.indices) {
                if (i == 3 || i == 6) append('.')
                if (i == 9) append('-')
                append(d[i])
            }
        }
    }

    fun isValid(input: String): Boolean {
        val digits = digitsOnly(input)
        if (digits.length != 11) return false
        if (digits.all { it == digits[0] }) return false

        val nums = digits.map { it - '0' }
        val firstSum = (0..8).sumOf { nums[it] * (10 - it) }
        val firstDigit = ((firstSum * 10) % 11).let { if (it == 10) 0 else it }
        if (nums[9] != firstDigit) return false

        val secondSum = (0..9).sumOf { nums[it] * (11 - it) }
        val secondDigit = ((secondSum * 10) % 11).let { if (it == 10) 0 else it }
        return nums[10] == secondDigit
    }
}
