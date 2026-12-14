import { useCallback, useEffect, useMemo, useState, type ReactNode } from 'react'
import { useNavigate } from 'react-router'
import * as authApi from '../api/auth'
import { refreshAccessToken, setUnauthenticatedHandler } from '../api/client'
import { toApiError } from '../api/errors'
import { fetchMe, type Me } from '../api/users'
import { AuthContext, type AuthState, type AuthStatus } from './authContext'
import { tokenStore } from './tokenStore'

/**
 * 로그인 상태를 앱 전체에 줍니다.
 *
 * 앱을 열면(새로고침 포함) Refresh Token 쿠키로 Access Token을 다시 받아 로그인 상태를 되살립니다.
 * Google 로그인 뒤 돌아오는 `/login/success`도 이 과정으로 로그인됩니다(주소에 토큰을 싣지 않으므로).
 * 서버에 닿지 못했거나 서버 오류(5xx)면 로그아웃으로 보지 않고 `unavailable`로 둡니다. 쿠키가 남아 있으니 다시 시도하면 됩니다.
 */
export function AuthProvider({ children }: { children: ReactNode }) {
  const navigate = useNavigate()
  const [status, setStatus] = useState<AuthStatus>('loading')
  const [me, setMe] = useState<Me | null>(null)
  const [restoreAttempt, setRestoreAttempt] = useState(0)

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
      .catch((error: unknown) => {
        if (cancelled) {
          return
        }
        const { status: httpStatus } = toApiError(error)
        if (httpStatus === 0 || httpStatus >= 500) {
          setStatus('unavailable')
        } else {
          signOutLocally()
        }
      })
    return () => {
      cancelled = true
    }
  }, [signOutLocally, restoreAttempt])

  const retryRestore = useCallback(() => {
    setStatus('loading')
    setRestoreAttempt((count) => count + 1)
  }, [])

  const value = useMemo<AuthState>(
    () => ({
      status,
      me,
      devLogin: async (userId) => {
        await authApi.devLogin(userId)
        await loadMe()
      },
      reloadMe: loadMe,
      retryRestore,
      logout: async () => {
        await authApi.logout()
        signOutLocally()
      },
    }),
    [status, me, loadMe, signOutLocally, retryRestore],
  )

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}
