/**
 * Access Token은 메모리에만 둡니다 (docs/API_SPEC.md "인증").
 * localStorage에 두면 XSS로 읽힐 수 있어서입니다. 새로고침하면 사라지므로 앱을 시작할 때
 * Refresh Token 쿠키(HttpOnly)로 다시 받습니다(AuthContext).
 */
let accessToken: string | null = null

export const tokenStore = {
  get: () => accessToken,
  set: (token: string) => {
    accessToken = token
  },
  clear: () => {
    accessToken = null
  },
}
