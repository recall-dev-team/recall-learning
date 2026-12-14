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

/**
 * 로그아웃. 서버가 Refresh Token을 지우고 쿠키를 만료시켜야 끝난 것이므로, 요청이 실패하면 토큰을 지우지 않고 오류를 던집니다.
 * 실패했는데 화면만 로그아웃하면 쿠키가 남아 새로고침할 때 다시 로그인됩니다.
 */
export async function logout(): Promise<void> {
  await api.post('/api/auth/logout')
  tokenStore.clear()
}
