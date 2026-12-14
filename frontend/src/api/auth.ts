import { tokenStore } from '../auth/tokenStore'
import { api } from './client'

interface TokenResponse {
  accessToken: string
  expiresIn: number
}

/** Google 로그인 시작 주소. 화면 이동으로 엽니다(개발 서버가 Spring으로 넘김). */
export const GOOGLE_LOGIN_URL = '/oauth2/authorization/google'

/** 개발용 로그인. 백엔드 local 프로필에서만 열립니다. */
export async function devLogin(userId: number): Promise<void> {
  const response = await api.post<TokenResponse>('/dev/login', { userId })
  tokenStore.set(response.data.accessToken)
}

export async function logout(): Promise<void> {
  try {
    await api.post('/api/auth/logout')
  } finally {
    tokenStore.clear()
  }
}
