const BASE = import.meta.env.VITE_API_URL || 'http://localhost:8080'

export const getToken = () => localStorage.getItem('token')
export const setToken = (t) => (t ? localStorage.setItem('token', t) : localStorage.removeItem('token'))

async function call(method, path, body) {
  const res = await fetch(BASE + '/api/v1' + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(getToken() && { Authorization: 'Bearer ' + getToken() }),
    },
    body: body ? JSON.stringify(body) : undefined,
  })
  if (res.status === 401 && path !== '/auth/login') {
    setToken(null)
    location.reload()
  }
  if (!res.ok) {
    const p = await res.json().catch(() => ({}))
    throw new Error(p.detail || `Error ${res.status}`)
  }
  return res.status === 204 ? null : res.json()
}

export const api = {
  get: (p) => call('GET', p),
  post: (p, b) => call('POST', p, b),
  put: (p, b) => call('PUT', p, b),
  del: (p) => call('DELETE', p),
}
