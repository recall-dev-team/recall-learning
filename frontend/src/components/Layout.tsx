import { Link, NavLink, Outlet } from 'react-router'
import { cn } from '@/lib/utils'

/** 메뉴. 화면을 추가하면 여기에 한 줄을 더합니다. */
const MENU = [
  { to: '/', label: '오늘', end: true },
  { to: '/problem-sets', label: '문제집', end: false },
  { to: '/study', label: '스터디', end: false },
  { to: '/meeting', label: '모임', end: false },
  { to: '/account', label: '계정', end: false },
]

/**
 * 로그인한 화면의 공통 틀(머리글 + 본문).
 * 메뉴는 좁은 화면에서는 아래에 고정하고, 넓은 화면에서는 머리글 오른쪽에 둡니다.
 */
export function Layout() {
  return (
    <div className="min-h-svh">
      <header className="mx-auto flex h-18 max-w-6xl items-center justify-between gap-2 px-3 min-[400px]:px-4 sm:px-6">
        <Link to="/" className="flex shrink-0 items-center gap-2.5 text-xl font-extrabold tracking-tight">
          <img src="/logo.png" alt="" className="size-8 rounded-lg" />
          <span className="hidden sm:inline">recall</span>
        </Link>
        <nav className="flex min-[400px]:gap-1 max-sm:fixed max-sm:inset-x-0 max-sm:bottom-0 max-sm:z-10 max-sm:justify-around max-sm:border-t max-sm:bg-background max-sm:px-2 max-sm:pt-2 max-sm:pb-[calc(0.5rem+env(safe-area-inset-bottom))]">
          {MENU.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                cn(
                  'rounded-full px-2 py-2 min-[400px]:px-3 text-sm font-bold whitespace-nowrap text-muted-foreground transition-colors hover:text-foreground max-sm:flex max-sm:min-h-11 max-sm:min-w-14 max-sm:items-center max-sm:justify-center sm:px-4',
                  isActive && 'bg-accent text-accent-foreground hover:text-accent-foreground',
                )
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
      </header>
      <main className="mx-auto max-w-6xl px-4 pt-6 pb-16 max-sm:pb-[calc(6rem+env(safe-area-inset-bottom))] sm:px-6">
        <Outlet />
      </main>
    </div>
  )
}
