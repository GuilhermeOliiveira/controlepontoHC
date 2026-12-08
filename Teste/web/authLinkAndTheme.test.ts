import { describe, expect, it } from 'vitest'
import { friendlyEmailLinkError, parseAuthEmailLink } from '../../web/src/lib/authLink'
import { getInitialTheme } from '../../web/src/lib/theme'

describe('parseAuthEmailLink', () => {
  it('detects signup email confirmation via hash access_token', () => {
    const parsed = parseAuthEmailLink('', '#access_token=abc123&type=signup')
    expect(parsed.actionKind).toBe('CONFIRM_EMAIL')
    expect(parsed.type).toBe('signup')
    expect(parsed.accessToken).toBe('abc123')
  })

  it('detects email confirmation via query token_hash', () => {
    const parsed = parseAuthEmailLink('?token_hash=tok_999&type=email', '')
    expect(parsed.actionKind).toBe('CONFIRM_EMAIL')
    expect(parsed.tokenHash).toBe('tok_999')
    expect(parsed.type).toBe('email')
  })

  it('detects password recovery via hash or query', () => {
    const parsed = parseAuthEmailLink('', '#access_token=xyz&type=recovery')
    expect(parsed.actionKind).toBe('RESET_PASSWORD')
    expect(parsed.type).toBe('recovery')
    expect(parsed.accessToken).toBe('xyz')
  })

  it('detects expired link errors and maps to recovery when pending recovery exists', () => {
    const parsedConfirm = parseAuthEmailLink('', '#error=access_denied&error_code=otp_expired')
    expect(parsedConfirm.actionKind).toBe('CONFIRM_EMAIL')
    expect(parsedConfirm.errorCode).toBe('otp_expired')

    const parsedRecovery = parseAuthEmailLink('', '#error=access_denied&error_code=otp_expired', true)
    expect(parsedRecovery.actionKind).toBe('RESET_PASSWORD')
    expect(friendlyEmailLinkError(parsedRecovery.errorCode, null)).toContain('expir')
  })

  it('returns NONE for regular app URL', () => {
    const parsed = parseAuthEmailLink('', '')
    expect(parsed.actionKind).toBe('NONE')
    expect(parsed.hasAuthParams).toBe(false)
  })
})

describe('theme default', () => {
  it('defaults to dark theme when no preference is stored', () => {
    expect(getInitialTheme()).toBe('dark')
  })
})
