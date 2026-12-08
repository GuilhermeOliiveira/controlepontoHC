export function digitsOnlyCpf(input: string): string {
  return input.replace(/\D/g, '').slice(0, 11)
}

export function formatCpf(input: string): string {
  const d = digitsOnlyCpf(input)
  let out = ''
  for (let i = 0; i < d.length; i++) {
    if (i === 3 || i === 6) out += '.'
    if (i === 9) out += '-'
    out += d[i]
  }
  return out
}

export function isValidCpf(input: string): boolean {
  const digits = digitsOnlyCpf(input)
  if (digits.length !== 11) return false
  if (/^(\d)\1{10}$/.test(digits)) return false

  const nums = digits.split('').map(Number)
  let firstSum = 0
  for (let i = 0; i < 9; i++) firstSum += nums[i] * (10 - i)
  const firstMod = (firstSum * 10) % 11
  const firstDigit = firstMod === 10 ? 0 : firstMod
  if (nums[9] !== firstDigit) return false

  let secondSum = 0
  for (let i = 0; i < 10; i++) secondSum += nums[i] * (11 - i)
  const secondMod = (secondSum * 10) % 11
  const secondDigit = secondMod === 10 ? 0 : secondMod
  return nums[10] === secondDigit
}

/**
 * Calcula a nova posição do cursor após aplicar máscara de CPF com base em quantos
 * dígitos existiam antes do cursor anterior.
 */
export function maskedCpfCursorOffset(rawValue: string, selectionStart: number): number {
  const digitsBeforeCursor = digitsOnlyCpf(rawValue.slice(0, selectionStart)).length
  const formatted = formatCpf(rawValue)
  if (digitsBeforeCursor === 0) return 0
  let seen = 0
  for (let i = 0; i < formatted.length; i++) {
    if (/\d/.test(formatted[i])) {
      seen++
      if (seen === digitsBeforeCursor) {
        return i + 1
      }
    }
  }
  return formatted.length
}
