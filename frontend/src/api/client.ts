import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'
import { tokenStore } from '../auth/tokenStore'
import { toApiError } from './errors'

/**
 * 모든 API 호출이 쓰는 axios 인스턴스입니다. 화면은 이 인스턴스로만 호출합니다.
 *
 * - 요청: 메모리의 Access Token을 `Authorization: Bearer`로 붙입니다.
 * - 응답 401 `TOKEN_EXPIRED`: Refresh Token 쿠키로 새 Access Token을 받고 원래 요청을 한 번 다시 보냅니다.
 *   여러 요청이 동시에 만료돼도 refresh는 한 번만 보내고 모두 그 결과를 기다립니다.
 * - 그 밖의 401이거나 refresh가 실패하면 토큰을 지우고 로그인 화면으로 보냅니다(onUnauthenticated).
 * - 실패는 모두 ApiError로 바꿔 던집니다.
 */
const TIMEOUT_MS = 10_000

export const api = axios.create({
  headers: { 'Content-Type': 'application/json' },
  timeout: TIMEOUT_MS,
})

/** 인증 오류 코드. 정본은 백엔드 `UserErrorCode`입니다. */
const TOKEN_EXPIRED = 'TOKEN_EXPIRED'
const REFRESH_URL = '/api/auth/refresh'

interface TokenResponse {
  accessToken: string
  expiresIn: number
}

let refreshing: Promise<string> | null = null

/** Refresh Token 쿠키로 새 Access Token을 받습니다. 동시에 불려도 요청은 하나만 보냅니다. */
export function refreshAccessToken(): Promise<string> {
  if (!refreshing) {
    // api 인스턴스를 쓰면 인터셉터가 다시 돌므로 기본 axios를 쓰고, 응답이 없을 때 계속 기다리지 않도록 제한 시간만 따로 줍니다.
    refreshing = axios
      .post<TokenResponse>(REFRESH_URL, null, { timeout: TIMEOUT_MS })
      .then((response) => {
        tokenStore.set(response.data.accessToken)
        return response.data.accessToken
      })
      .catch((error: unknown) => {
        tokenStore.clear()
        throw toApiError(error)
      })
      .finally(() => {
        refreshing = null
      })
  }
  return refreshing
}

let onUnauthenticated: () => void = () => {}

/** 로그인이 풀렸을 때 할 일(로그인 화면으로 이동 등)을 AuthProvider가 등록합니다. */
export function setUnauthenticatedHandler(handler: () => void) {
  onUnauthenticated = handler
}

api.interceptors.request.use((config) => {
  const token = tokenStore.get()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

type RetriableConfig = InternalAxiosRequestConfig & { _retried?: boolean }

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const apiError = toApiError(error)
    const config = error.config as RetriableConfig | undefined

    if (apiError.status !== 401 || !config) {
      throw apiError
    }
    if (apiError.code === TOKEN_EXPIRED && !config._retried) {
      config._retried = true
      try {
        await refreshAccessToken()
      } catch (refreshError) {
        onUnauthenticated()
        throw refreshError
      }
      return api(config)
    }
    tokenStore.clear()
    onUnauthenticated()
    throw apiError
  },
)
