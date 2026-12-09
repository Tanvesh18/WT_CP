import { useEffect, useState } from 'react'
import { api, clearLegacyToken } from '../services/api'
import type { Session } from '../types'

export function useSession() {
  const [session, setSession] = useState<Session | null>(null)
  const [checking, setChecking] = useState(true)
  const [expired, setExpired] = useState(false)
  useEffect(() => {
    let active = true
    clearLegacyToken()
    api<Session>('/auth/me').then(user => {
      if (active) setSession(user)
    }).catch(() => { if (active) setSession(null) }).finally(() => { if (active) setChecking(false) })
    const onExpired = () => { setSession(null); setExpired(true) }
    const onPageShow = (event: PageTransitionEvent) => {
      if (event.persisted) api<Session>('/auth/me').then(user => { if (active) setSession(user) }).catch(() => { if (active) setSession(null) })
    }
    window.addEventListener('pageshow', onPageShow)
    window.addEventListener('tripshield-session-expired', onExpired)
    return () => { active = false; window.removeEventListener('pageshow', onPageShow); window.removeEventListener('tripshield-session-expired', onExpired) }
  }, [])
  useEffect(() => {
    if (!session?.expiresAt) return
    const expire = () => {
      if (Date.now() >= Date.parse(session.expiresAt!)) { setSession(null); setExpired(true) }
    }
    expire()
    const timer = window.setInterval(expire, 1000)
    return () => window.clearInterval(timer)
  }, [session])
  async function authenticate(mode: 'login' | 'register', details: { name: string; email: string; password: string }) {
    const user = await api<Session>('/auth/' + mode, { method: 'POST', body: JSON.stringify(details) })
    setSession(user); setExpired(false)
  }
  async function logout() {
    try { await api('/auth/logout', { method: 'POST' }) } finally { setSession(null) }
  }
  return { session, checking, expired, authenticate, logout }
}
