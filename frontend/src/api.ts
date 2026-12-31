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
export const clearTokens = () => { store.clear(); clearCache() }

// ---------- Caché en memoria (se borra con F5, al cerrar sesión o al cambiar algo) ----------
// - Catálogos (categorías, ubicaciones, roles…): casi no cambian, se reutilizan 5 minutos sin volver a llamar.
// - Listados y fichas: api.swr() muestra al instante lo que ya se vio y solo vuelve a llamar si pasaron más de 60 s.
// - Cualquier cambio hecho desde esta pantalla (guardar, mover, borrar…) invalida lo afectado.
// - Imágenes de adjuntos y QR no cambian nunca: se descargan una sola vez por sesión.
interface Entry { at: number; data: unknown }
const cache = new Map<string, Entry>()
const inflight = new Map<string, Promise<unknown>>()
const blobs = new Map<string, Promise<string>>()
const CATALOG_SEGS = ['asset-categories', 'locations', 'location-types', 'roles', 'permissions', 'label-templates', 'users']
const TTL_CATALOG = Infinity // sin caducidad: solo F5, login/logout o un cambio propio la renuevan
const TTL_FRESH = Infinity
const IMMUTABLE_BLOB = /^\/(attachments\/\d+\/content|assets\/\d+\/qr\.png)/
const segOf = (path: string) => path.split(/[/?]/)[1] ?? ''
const isCatalog = (path: string) => CATALOG_SEGS.includes(segOf(path)) || path === '/reports'
const copy = <T>(d: T): T => structuredClone(d)
// Qué catálogos se ven afectados al modificar cada recurso (el árbol de ubicaciones trae conteos de herramientas)
const RELATED: Record<string, string[]> = { users: ['users', 'roles'], roles: ['roles', 'users'], 'location-types': ['location-types', 'locations'] }

export function clearCache() {
  cache.clear(); inflight.clear()
  blobs.forEach(p => p.then(u => URL.revokeObjectURL(u)).catch(() => undefined)); blobs.clear()
}
function invalidate(path: string) {
  const seg = segOf(path)
  const drop = new Set(RELATED[seg] ?? [seg])
  if (!CATALOG_SEGS.includes(seg)) drop.add('locations')
  for (const k of [...cache.keys()]) if (!isCatalog(k) || drop.has(segOf(k))) cache.delete(k)
}
function remember(path: string, data: unknown) {
  cache.set(path, { at: Date.now(), data })
  if (cache.size > 200) cache.delete(cache.keys().next().value!)
}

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
  // Ingresar y renovar no llevan token: uno vencido o de otra base (p. ej. tras reiniciarla) haría que el servidor rechace la petición con 401.
  if (store.access && path !== '/auth/login' && path !== '/auth/refresh') headers.Authorization = `Bearer ${store.access}`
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

/** Una sola petición por dirección a la vez, aunque varias pantallas la pidan juntas. */
function fetchStore<T>(path: string): Promise<T> {
  let p = inflight.get(path) as Promise<T> | undefined
  if (!p) {
    p = send('GET', path).then(r => parse<T>(r)).then(d => { remember(path, d); return d }).finally(() => inflight.delete(path))
    inflight.set(path, p)
  }
  return p
}
/** Tras un cambio exitoso, invalida lo afectado. */
const changed = (path: string) => (r: Response) => { if (r.ok) invalidate(path); return r }

export const api = {
  /** Catálogos: caché de 5 minutos. El resto de direcciones siempre va a la red. */
  get: <T>(path: string): Promise<T> => {
    if (!isCatalog(path)) return send('GET', path).then(r => parse<T>(r))
    const hit = cache.get(path)
    if (hit && Date.now() - hit.at < TTL_CATALOG) return Promise.resolve(copy(hit.data as T))
    return fetchStore<T>(path).then(copy)
  },
  /** Stale-while-revalidate: entrega al instante lo guardado y, si tiene más de `ttl`, lo actualiza en segundo plano. */
  async swr<T>(path: string, onData: (d: T) => void, ttl = TTL_FRESH): Promise<void> {
    const hit = cache.get(path)
    if (hit) { onData(copy(hit.data as T)); if (Date.now() - hit.at < ttl) return }
    try { onData(copy(await fetchStore<T>(path))) } catch (e) { if (!hit) throw e }
  },
  clearCache,
  post: <T>(path: string, body?: unknown) => send('POST', path, body === undefined ? undefined : JSON.stringify(body)).then(changed(path)).then(r => parse<T>(r)),
  /** POST con clave de idempotencia: un reintento o doble clic no duplica la operación. */
  operate: <T>(path: string, body: unknown, key: string) => send('POST', path, JSON.stringify(body ?? {}), true, true, { 'Idempotency-Key': key }).then(changed(path)).then(r => parse<T>(r)),
  put: <T>(path: string, body: unknown) => send('PUT', path, JSON.stringify(body)).then(changed(path)).then(r => parse<T>(r)),
  del: (path: string) => send('DELETE', path).then(changed(path)).then(r => parse<null>(r)),
  upload: <T>(path: string, file: File) => {
    const form = new FormData()
    form.append('file', file)
    return send('POST', path, form, false).then(changed(path)).then(r => parse<T>(r))
  },
  /** Descarga con autenticación y devuelve una URL temporal (imágenes, PDF). */
  async blobUrl(path: string, method = 'GET', body?: unknown): Promise<string> {
    // Adjuntos y QR no cambian: una sola descarga por sesión. Esas URL las administra la caché (no se revocan en las pantallas).
    const keep = method === 'GET' && IMMUTABLE_BLOB.test(path)
    const hit = keep ? blobs.get(path) : undefined
    if (hit) return hit
    const p = (async () => {
      const res = await send(method, path, body === undefined ? undefined : JSON.stringify(body))
      if (!res.ok) await parse(res)
      return URL.createObjectURL(await res.blob())
    })()
    if (keep) { blobs.set(path, p); p.catch(() => blobs.delete(path)) }
    return p
  },
}

export const errorMessage = (e: unknown) => (e instanceof Error ? e.message : String(e))
