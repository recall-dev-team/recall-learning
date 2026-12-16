import { useState, type ReactNode } from 'react'
import { BadgeCheck, KeyRound, LogOut, UserRound, UsersRound, type LucideIcon } from 'lucide-react'
import { Link } from 'react-router'
import { toApiError } from '@/api/errors'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

/** 로그인 제공자 표시 이름. 목록에 없으면 서버 값을 그대로 보여 줍니다. */
const PROVIDER_NAMES: Record<string, string> = { google: 'Google', kakao: '카카오', naver: '네이버', dev: '개발용' }

/** 계정 화면: 내 정보와 로그아웃. 로그아웃이 실패하면 로그인 상태를 두고 다시 시도하게 합니다. */
export function AccountPage() {
  const { me, logout } = useAuth()
  const [loggingOut, setLoggingOut] = useState(false)
  const [error, setError] = useState<string | null>(null)

  if (!me) {
    return null
  }

  const handleLogout = async () => {
    setLoggingOut(true)
    setError(null)
    try {
      await logout()
    } catch (caught) {
      setError(toApiError(caught).message)
      setLoggingOut(false)
    }
  }

  return (
    <section>
      <PageHeader title="계정" />
      <dl className="page-content mx-auto max-w-2xl divide-y card-surface px-4 py-2">
        <Item label="닉네임" icon={UserRound}>{me.nickname}</Item>
        <Item label="로그인 방식" icon={KeyRound}>{PROVIDER_NAMES[me.provider] ?? me.provider}</Item>
        <Item label="스터디" icon={UsersRound} mint>
          <Link to="/study" className="text-primary underline-offset-4 hover:underline">
            {me.study ? me.study.name : '스터디 시작하기'}
          </Link>
        </Item>
        {me.study && <Item label="역할" icon={BadgeCheck} mint>{me.study.role === 'LEADER' ? '스터디장' : '스터디원'}</Item>}
      </dl>
      <div className="mx-auto flex max-w-2xl flex-col items-end gap-2 pt-6">
        <Button variant="outline" size="lg" className="text-wrong" onClick={() => void handleLogout()} disabled={loggingOut}>
          <LogOut aria-hidden="true" /> 로그아웃
        </Button>
        {error && (
          <p role="alert" className="text-sm font-bold text-wrong">
            로그아웃하지 못했어요. {error}
          </p>
        )}
      </div>
    </section>
  )
}

interface ItemProps {
  label: string
  icon: LucideIcon
  children: ReactNode
  mint?: boolean
}

function Item({ label, icon: Icon, children, mint }: ItemProps) {
  return (
    <div className="flex items-center justify-between gap-4 py-3">
      <dt className="flex shrink-0 items-center gap-2 text-sm font-medium text-muted-foreground">
        <span className={cn('grid size-[38px] place-items-center rounded-full', mint ? 'bg-mint-soft text-mint' : 'bg-accent text-primary')}>
          <Icon aria-hidden="true" className="size-4" />
        </span>
        {label}
      </dt>
      <dd className="min-w-0 text-right font-bold break-words">{children}</dd>
    </div>
  )
}
