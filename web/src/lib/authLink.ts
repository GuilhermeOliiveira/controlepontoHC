export type EmailAuthLinkType =
  | 'signup'
  | 'email'
  | 'email_change'
  | 'recovery'
  | 'magiclink'
  | 'invite'

export type EmailActionKind = 'CONFIRM_EMAIL' | 'RESET_PASSWORD' | 'NONE'

export interface ParsedAuthEmailLink {
  actionKind: EmailActionKind
  type: EmailAuthLinkType | null
  tokenHash: string | null
  code: string | null
  accessToken: string | null
  error: string | null
  errorCode: string | null
  errorDescription: string | null
  hasAuthParams: boolean
}

const KNOWN_TYPES = new Set<string>([
  'signup',
  'email',
  'email_change',
  'recovery',
  'magiclink',
  'invite'
])

function readCombinedParams(search: string, hash: string): URLSearchParams {
  const combined = new URLSearchParams()
  const cleanSearch = search.startsWith('?') ? search.slice(1) : search
  const cleanHash = hash.startsWith('#') ? hash.slice(1) : hash

  if (cleanSearch) {
    new URLSearchParams(cleanSearch).forEach((v, k) => {
      combined.set(k, v)
    })
  }
  if (cleanHash) {
    new URLSearchParams(cleanHash).forEach((v, k) => {
      combined.set(k, v)
    })
  }
  return combined
}

export function parseAuthEmailLink(
  search: string,
  hash: string,
  hasPendingRecovery = false
): ParsedAuthEmailLink {
  const params = readCombinedParams(search, hash)
  const rawType = params.get('type')?.trim().toLowerCase() ?? null
  const type = rawType && KNOWN_TYPES.has(rawType) ? (rawType as EmailAuthLinkType) : null

  const tokenHash = params.get('token_hash')?.trim() || null
  const code = params.get('code')?.trim() || null
  const accessToken = params.get('access_token')?.trim() || null
  const error = params.get('error')?.trim() || null
  const errorCode = params.get('error_code')?.trim() || null
  const errorDescription = params.get('error_description')?.trim() || null

  const hasAuthParams = Boolean(type || tokenHash || code || accessToken || error || errorCode)

  let actionKind: EmailActionKind = 'NONE'
  if (type === 'recovery') {
    actionKind = 'RESET_PASSWORD'
  } else if (type === 'signup' || type === 'email' || type === 'email_change') {
    actionKind = 'CONFIRM_EMAIL'
  } else if (error || errorCode) {
    actionKind = hasPendingRecovery ? 'RESET_PASSWORD' : 'CONFIRM_EMAIL'
  } else if (code && hasPendingRecovery) {
    actionKind = 'RESET_PASSWORD'
  }

  return {
    actionKind,
    type,
    tokenHash,
    code,
    accessToken,
    error,
    errorCode,
    errorDescription,
    hasAuthParams
  }
}

export function friendlyEmailLinkError(
  errorCode: string | null,
  errorDescription: string | null,
  fallback = 'O link de verificação é inválido ou já expirou.'
): string {
  const code = (errorCode ?? '').toLowerCase()
  const desc = (errorDescription ?? '').toLowerCase()

  if (code === 'otp_expired' || desc.includes('expired')) {
    return 'Este link expirou ou já foi utilizado. Solicite um novo e-mail abaixo.'
  }
  if (code === 'access_denied' || desc.includes('invalid')) {
    return 'Link inválido ou já utilizado anteriormente. Solicite um novo e-mail.'
  }
  if (errorDescription) {
    return errorDescription.replace(/\+/g, ' ').slice(0, 220)
  }
  return fallback
}

export function clearAuthUrlParams(): void {
  if (typeof window === 'undefined') return
  try {
    const cleanUrl = `${window.location.pathname}`
    window.history.replaceState({}, document.title, cleanUrl)
  } catch {
    // ignore
  }
}
