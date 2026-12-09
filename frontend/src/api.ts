const BASE: string = import.meta.env.VITE_API_URL ?? 'http://localhost:8080'

export class ApiError extends Error {
  constructor(message: string, public status: number, public code?: string, public failures?: { assetCode: string; message: string }[]) { super(message) }
}

const store = {
  get access() { return localStorage.getItem('access') },
  get refresh() { return localStorage.getItem('refresh') },
  set(access: string, refresh: string) { localStorage.setItem('access', access); localStorage.setItem('refresh', refresh) },
  clear() { localStorage.removeItem('access'); localStorage.removeItem('refresh') },
}

interface Tokens { accessToken: string; refreshToken: string }

export const hasSession = () => !!store.refresh
export const saveTokens = (t: Tokens) => store.set(t.accessToken, t.refreshToken)
export const clearTokens = () => store.clear()

/** Una sola renovación a la vez: varias peticiones que vencen juntas comparten el mismo refresh. */
let refreshing: Promise<boolean> | null = null
function refreshTokens(): Promise<boolean> {
  refreshing ??= (async () => {
    const refresh = store.refresh
    if (!refresh) return false
    const res = await fetch(`${BASE}/api/v1/auth/refresh`, {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ refreshToken: refresh }),
    })
    if (!res.ok) { store.clear(); return false }
    saveTokens(await res.json())
    return true
  })().finally(() => { refreshing = null })
  return refreshing
}

async function send(method: string, path: string, body?: BodyInit | null, json = true, retry = true, extra: Record<string, string> = {}): Promise<Response> {
  const headers: Record<string, string> = { ...extra }
  if (store.access) headers.Authorization = `Bearer ${store.access}`
  if (json && body) headers['Content-Type'] = 'application/json'
  const res = await fetch(`${BASE}/api/v1${path}`, { method, headers, body })
  if (res.status === 401 && retry && !path.startsWith('/auth/') && await refreshTokens()) return send(method, path, body, json, false, extra)
  if (res.status === 401 && !path.startsWith('/auth/')) { window.dispatchEvent(new Event('session-expired')) }
  return res
}

async function parse<T>(res: Response): Promise<T> {
  if (!res.ok) {
    const p = await res.json().catch(() => ({}))
    throw new ApiError(p.detail ?? `Error ${res.status}`, res.status, p.code, p.failures)
  }
  return (res.status === 204 ? null : await res.json()) as T
}

export const api = {
  get: <T>(path: string) => send('GET', path).then(r => parse<T>(r)),
  post: <T>(path: string, body?: unknown) => send('POST', path, body === undefined ? undefined : JSON.stringify(body)).then(r => parse<T>(r)),
  /** Operaciones de custodia: la clave de idempotencia evita duplicados si se reintenta o se hace doble clic. */
  operate: <T>(path: string, body: unknown, key: string) => send('POST', path, JSON.stringify(body ?? {}), true, true, { 'Idempotency-Key': key }).then(r => parse<T>(r)),
  put: <T>(path: string, body: unknown) => send('PUT', path, JSON.stringify(body)).then(r => parse<T>(r)),
  del: (path: string) => send('DELETE', path).then(r => parse<null>(r)),
  upload: <T>(path: string, file: File) => {
    const form = new FormData()
    form.append('file', file)
    return send('POST', path, form, false).then(r => parse<T>(r))
  },
  /** Descarga con autenticación y devuelve una URL temporal (imágenes, PDF). */
  async blobUrl(path: string, method = 'GET', body?: unknown): Promise<string> {
    const res = await send(method, path, body === undefined ? undefined : JSON.stringify(body))
    if (!res.ok) await parse(res)
    return URL.createObjectURL(await res.blob())
  },
}

export const errorMessage = (e: unknown) => (e instanceof Error ? e.message : String(e))
