import { Library, Sun, UserRound, UsersRound, type LucideIcon } from 'lucide-react'
import { Link, NavLink, Outlet, useLocation } from 'react-router'
import { cn } from '@/lib/utils'

/**
 * 메뉴. 화면을 추가하면 여기에 한 줄을 더합니다. `also`는 그 메뉴를 켜 둘 다른 경로의 앞부분입니다.
 * 모임 화면(만들기·수정·토론)은 스터디 탭에서 들어가므로 스터디를 켭니다.
 */
const MENU: { to: string; label: string; icon: LucideIcon; end: boolean; also: string[] }[] = [
  { to: '/', label: '오늘', icon: Sun, end: true, also: ['/questions', '/attempts'] },
  { to: '/problem-sets', label: '문제집', icon: Library, end: false, also: [] },
  { to: '/study', label: '스터디', icon: UsersRound, end: false, also: ['/meeting'] },
  { to: '/account', label: '계정', icon: UserRound, end: false, also: [] },
]

/**
 * 로그인한 화면의 공통 틀(머리글 + 본문).
 * 메뉴는 좁은 화면에서는 아래에 고정하고, 넓은 화면에서는 머리글 오른쪽에 둡니다.
 */
export function Layout() {
  const { pathname } = useLocation()
  return (
    <div className="min-h-svh">
      <header className="mx-auto flex h-14 max-w-6xl items-center justify-between gap-2 px-4 sm:h-18 sm:px-6">
        <Link to="/" className="flex shrink-0 items-center gap-2.5 text-xl font-extrabold tracking-tight">
          <img src="/logo.png" alt="" className="size-8 rounded-full" />
          <span>recall</span>
        </Link>
        <nav className="flex min-[400px]:max-sm:gap-1 sm:gap-3 max-sm:fixed max-sm:inset-x-0 max-sm:bottom-0 max-sm:z-10 max-sm:justify-around max-sm:border-t max-sm:bg-card max-sm:px-2 max-sm:pt-2 max-sm:pb-[calc(0.5rem+env(safe-area-inset-bottom))]">
          {MENU.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.end}
              className={({ isActive }) =>
                cn(
                  'flex items-center justify-center gap-2 rounded-lg px-2 py-2 text-sm whitespace-nowrap focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary max-sm:min-h-11 max-sm:min-w-16 max-sm:flex-col max-sm:gap-1 max-sm:text-[13px] min-[400px]:px-3 sm:px-4',
                  isActive || item.also.some((prefix) => pathname === prefix || pathname.startsWith(`${prefix}/`))
                    ? 'bg-primary font-extrabold text-primary-foreground [&>svg]:fill-menu-icon/30'
                    : 'font-semibold text-foreground hover:bg-card/80 hover:text-primary',
                )
              }
            >
              <item.icon aria-hidden="true" className="size-5" />
              {/* 고른 메뉴만 굵게 하면 글자 너비가 바뀌어 메뉴들이 밀립니다. 보이지 않는 굵은 글자를 겹쳐 두어 늘 굵은 너비를 차지하게 합니다. */}
              <span className="grid">
                <span className="col-start-1 row-start-1">{item.label}</span>
                <span aria-hidden="true" className="invisible col-start-1 row-start-1 font-extrabold">
                  {item.label}
                </span>
              </span>
            </NavLink>
          ))}
        </nav>
      </header>
      <main className="mx-auto max-w-6xl px-4 pt-3 pb-16 max-sm:pb-[calc(6rem+env(safe-area-inset-bottom))] sm:px-6 sm:pt-6">
        <Outlet />
      </main>
    </div>
  )
}
