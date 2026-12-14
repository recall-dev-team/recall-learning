import { Navigate, Outlet } from 'react-router'
import { useAuth } from './authContext'

/** 로그인이 필요한 화면을 감쌉니다. 로그인 상태를 확인하는 동안에는 기다리고, 로그인이 안 됐으면 로그인 화면으로 보냅니다. */
export function RequireAuth() {
  const { status } = useAuth()

  if (status === 'loading') {
    return <p className="py-24 text-center text-muted-foreground">불러오는 중...</p>
  }
  if (status === 'anonymous') {
    return <Navigate to="/login" replace />
  }
  return <Outlet />
}
