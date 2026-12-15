import { useState } from 'react'
import { Link, NavLink, Outlet } from 'react-router'
import { toApiError } from '@/api/errors'
import { useAuth } from '@/auth/authContext'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

/** 머리글 메뉴. 화면을 추가하면 여기에 한 줄을 더합니다. */
const MENU = [
  { to: '/', label: '오늘', end: true },
  { to: '/problem-sets', label: '문제집', end: false },
  { to: '/study', label: '스터디', end: false },
  { to: '/meeting', label: '모임', end: false },
]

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
    <div className="min-h-svh">
      <header className="mx-auto flex h-18 max-w-6xl items-center justify-between gap-2 px-3 min-[400px]:px-4 sm:px-6">
        <Link to="/" className="flex shrink-0 items-center gap-2.5 text-xl font-extrabold tracking-tight">
          <img src="/logo.png" alt="" className="size-8 rounded-lg" />
          <span className="hidden sm:inline">recall</span>
        </Link>
        <nav className="flex min-[400px]:gap-1">
          {MENU.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                cn(
                  'rounded-full px-2 py-2 min-[400px]:px-3 text-sm font-bold whitespace-nowrap text-muted-foreground transition-colors hover:text-foreground sm:px-4',
                  isActive && 'bg-accent text-accent-foreground hover:text-accent-foreground',
                )
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
        <div className="flex shrink-0 items-center gap-3">
          <span className="hidden text-sm text-muted-foreground sm:inline">{me?.nickname}</span>
          <Button variant="ghost" size="sm" onClick={() => void handleLogout()} disabled={loggingOut}>
            로그아웃
          </Button>
        </div>
      </header>
      {logoutError && (
        <p role="alert" className="mx-auto max-w-6xl px-4 text-right text-sm text-wrong sm:px-6">
          로그아웃하지 못했습니다. {logoutError}
        </p>
      )}
      <main className="mx-auto max-w-6xl px-4 pt-6 pb-16 sm:px-6">
        <Outlet />
      </main>
    </div>
  )
}
