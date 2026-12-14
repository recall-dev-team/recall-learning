import { useState } from 'react'
import { Link, Outlet } from 'react-router'
import { toApiError } from '../api/errors'
import { useAuth } from '../auth/authContext'

/** 로그인한 화면의 공통 틀(머리글 + 본문). 로그아웃이 실패하면 로그인 상태를 두고 다시 시도하게 합니다. */
export function Layout() {
  const { me, logout } = useAuth()
  const [loggingOut, setLoggingOut] = useState(false)
  const [logoutError, setLogoutError] = useState<string | null>(null)

  const handleLogout = async () => {
    setLoggingOut(true)
    setLogoutError(null)
    try {
      await logout()
    } catch (error) {
      setLogoutError(toApiError(error).message)
      setLoggingOut(false)
    }
  }

  return (
    <div className="layout">
      <header className="layout-header">
        <Link to="/" className="layout-title">
          Recall Learning
        </Link>
        <div className="layout-user">
          <span>{me?.nickname}</span>
          <button type="button" onClick={() => void handleLogout()} disabled={loggingOut}>
            로그아웃
          </button>
        </div>
      </header>
      {logoutError && (
        <p className="error layout-error" role="alert">
          로그아웃하지 못했습니다. {logoutError}
        </p>
      )}
      <main className="layout-main">
        <Outlet />
      </main>
    </div>
  )
}
