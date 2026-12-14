import { Navigate, Outlet } from 'react-router'
import { ApiError, CLIENT_ERROR_CODE } from '@/api/errors'
import { ErrorState } from '@/components/StatusView'
import { useAuth } from './authContext'

/**
 * 로그인이 필요한 화면을 감쌉니다. 로그인 상태를 확인하는 동안에는 기다리고, 로그인이 안 됐으면 로그인 화면으로 보냅니다.
 * 서버에 닿지 못해 확인하지 못했으면 로그인 화면 대신 다시 시도를 보여 줍니다.
 */
export function RequireAuth() {
  const { status } = useAuth()

  if (status === 'loading') {
    return <p className="py-24 text-center text-muted-foreground">불러오는 중...</p>
  }
  if (status === 'unavailable') {
    return <ServerUnavailable />
  }
  if (status === 'anonymous') {
    return <Navigate to="/login" replace />
  }
  return <Outlet />
}

const UNAVAILABLE_ERROR = new ApiError(
  0,
  CLIENT_ERROR_CODE.NETWORK_ERROR,
  '서버에 연결할 수 없어 로그인 상태를 확인하지 못했어요. 잠시 후 다시 시도해 주세요.',
)

/** 앱을 열 때 서버에 닿지 못한 경우. 로그아웃된 것이 아니므로 다시 시도를 보여 줍니다. */
export function ServerUnavailable() {
  const { retryRestore } = useAuth()
  return (
    <div className="mx-auto max-w-md px-4 py-16">
      <ErrorState error={UNAVAILABLE_ERROR} onRetry={retryRestore} />
    </div>
  )
}
