import { createContext, useContext } from 'react'
import type { Me } from '../api/users'

/** `unavailable`: 앱을 열 때 서버에 닿지 못해 로그인 상태를 확인하지 못함. 로그아웃과 구분해 다시 시도를 보여 줍니다. */
export type AuthStatus = 'loading' | 'authenticated' | 'anonymous' | 'unavailable'

export interface AuthState {
  status: AuthStatus
  /** 로그인한 사용자. `status`가 authenticated일 때만 있습니다. */
  me: Me | null
  /** 개발용 로그인(local 전용) 뒤 내 정보를 불러옵니다. */
  devLogin: (userId: number) => Promise<void>
  /** 스터디 가입처럼 내 정보가 바뀐 뒤 다시 불러옵니다. */
  reloadMe: () => Promise<void>
  /** `unavailable`일 때 로그인 상태 확인을 다시 합니다. */
  retryRestore: () => void
  logout: () => Promise<void>
}

export const AuthContext = createContext<AuthState | null>(null)

export function useAuth(): AuthState {
  const auth = useContext(AuthContext)
  if (!auth) {
    throw new Error('useAuth는 AuthProvider 안에서만 쓸 수 있습니다.')
  }
  return auth
}
