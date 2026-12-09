import { reactive } from 'vue'
import { api, clearTokens, hasSession, saveTokens } from './api'
import type { Me } from './types'

export const session = reactive<{ me: Me | null }>({ me: null })

export const can = (permission: string) => !!session.me?.permissions.includes(permission)

export async function loadSession(): Promise<boolean> {
  if (session.me) return true
  if (!hasSession()) return false
  try { session.me = await api.get<Me>('/auth/me'); return true }
  catch { clearTokens(); return false }
}

export async function login(login: string, password: string) {
  api.clearCache()
  saveTokens(await api.post('/auth/login', { login, password }))
  session.me = await api.get<Me>('/auth/me')
}

export async function logout() {
  const refreshToken = localStorage.getItem('refresh')
  if (refreshToken) await api.post('/auth/logout', { refreshToken }).catch(() => undefined)
  clearTokens()
  session.me = null
}
