import { Navigate } from 'react-router'
import { useAuth } from '@/auth/authContext'
import { ServerUnavailable } from '@/auth/RequireAuth'

/**
 * Google 로그인 성공 뒤 백엔드가 보내는 화면. 주소에 토큰이 없고, 백엔드가 심은 Refresh Token 쿠키로
 * AuthProvider가 Access Token을 받습니다. 그 결과에 따라 첫 화면이나 로그인 화면으로 보냅니다.
 */
export function LoginSuccessPage() {
  const { status } = useAuth()

  if (status === 'loading') {
    return <p className="py-24 text-center text-muted-foreground">로그인하는 중...</p>
  }
  if (status === 'unavailable') {
    return <ServerUnavailable />
  }
  return <Navigate to={status === 'authenticated' ? '/' : '/login?error'} replace />
}
