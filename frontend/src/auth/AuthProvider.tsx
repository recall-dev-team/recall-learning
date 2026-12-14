import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useNavigate } from 'react-router'
import * as authApi from '../api/auth'
import { refreshAccessToken, setUnauthenticatedHandler } from '../api/client'
import { fetchMe, type Me } from '../api/users'
import { AuthContext, type AuthState, type AuthStatus } from './authContext'
import { tokenStore } from './tokenStore'

/**
 * 로그인 상태를 앱 전체에 줍니다.
 *
 * 앱을 열면(새로고침 포함) Refresh Token 쿠키로 Access Token을 다시 받아 로그인 상태를 되살립니다.
 * Google 로그인 뒤 돌아오는 `/login/success`도 이 과정으로 로그인됩니다(주소에 토큰을 싣지 않으므로).
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const navigate = useNavigate()
  const [status, setStatus] = useState<AuthStatus>('loading')
  const [me, setMe] = useState<Me | null>(null)

  const signOutLocally = useCallback(() => {
    tokenStore.clear()
    setMe(null)
    setStatus('anonymous')
  }, [])

  const loadMe = useCallback(async () => {
    setMe(await fetchMe())
    setStatus('authenticated')
  }, [])

  useEffect(() => {
    setUnauthenticatedHandler(() => {
      signOutLocally()
      navigate('/login', { replace: true })
    })
  }, [navigate, signOutLocally])

  useEffect(() => {
    let cancelled = false
    refreshAccessToken()
      .then(() => fetchMe())
      .then((loaded) => {
        if (!cancelled) {
          setMe(loaded)
          setStatus('authenticated')
        }
      })
      .catch(() => {
        if (!cancelled) {
          signOutLocally()
        }
      })
    return () => {
      cancelled = true
    }
  }, [signOutLocally])

  const value = useMemo<AuthState>(
    () => ({
      status,
      me,
      devLogin: async (userId) => {
        await authApi.devLogin(userId)
        await loadMe()
      },
      reloadMe: loadMe,
      logout: async () => {
        try {
          await authApi.logout()
        } finally {
          signOutLocally()
        }
      },
    }),
    [status, me, loadMe, signOutLocally],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
