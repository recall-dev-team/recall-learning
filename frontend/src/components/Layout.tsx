import { Link, Outlet } from 'react-router'
import { useAuth } from '../auth/authContext'

/** 로그인한 화면의 공통 틀(머리글 + 본문). */
export function Layout() {
  const { me, logout } = useAuth()

  return (
    <div className="layout">
      <header className="layout-header">
        <Link to="/" className="layout-title">
          Recall Learning
        </Link>
        <div className="layout-user">
          <span>{me?.nickname}</span>
          <button type="button" onClick={() => void logout()}>
            로그아웃
          </button>
        </div>
      </header>
      <main className="layout-main">
        <Outlet />
      </main>
    </div>
  )
}
