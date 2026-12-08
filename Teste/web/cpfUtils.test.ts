import { describe, expect, it } from 'vitest'
import { formatCpf, isValidCpf, maskedCpfCursorOffset } from '../../web/src/lib/cpfUtils'

describe('cpfUtils', () => {
  it('formats CPF progressively with dots and hyphen', () => {
    expect(formatCpf('12345678909')).toBe('123.456.789-09')
    expect(formatCpf('123456')).toBe('123.456')
    expect(formatCpf('123.456.789-0999')).toBe('123.456.789-09')
  })

  it('validates real check digits and rejects repeated digits', () => {
    expect(isValidCpf('52998224725')).toBe(true)
    expect(isValidCpf('529.982.247-25')).toBe(true)
    expect(isValidCpf('52998224720')).toBe(false)
    expect(isValidCpf('11111111111')).toBe(false)
    expect(isValidCpf('12345')).toBe(false)
  })

  it('computes cursor offset cleanly after masking', () => {
    expect(maskedCpfCursorOffset('1234', 4)).toBe(5) // 123.4|
    expect(maskedCpfCursorOffset('123.4567', 8)).toBe(9) // 123.456.7|
  })
})
