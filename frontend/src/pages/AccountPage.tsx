import { useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { toApiError } from '@/api/errors'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { Button } from '@/components/ui/button'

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
    <section className="mx-auto max-w-2xl">
      <PageHeader title="계정" />
      <dl className="divide-y border-b">
        <Item label="닉네임">{me.nickname}</Item>
        <Item label="로그인 방식">{PROVIDER_NAMES[me.provider] ?? me.provider}</Item>
        <Item label="스터디">
          <Link to="/study" className="text-primary underline-offset-4 hover:underline">
            {me.study ? me.study.name : '스터디 시작하기'}
          </Link>
        </Item>
        {me.study && <Item label="역할">{me.study.role === 'LEADER' ? '스터디장' : '스터디원'}</Item>}
      </dl>
      <div className="flex flex-col items-end gap-2 pt-6">
        <Button variant="outline" size="lg" className="text-wrong" onClick={() => void handleLogout()} disabled={loggingOut}>
          로그아웃
        </Button>
        {error && (
          <p role="alert" className="text-sm font-bold text-wrong">
            로그아웃하지 못했습니다. {error}
          </p>
        )}
      </div>
    </section>
  )
}

function Item({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex min-h-14 items-center justify-between gap-4 px-2 py-2">
      <dt className="shrink-0 text-muted-foreground">{label}</dt>
      <dd className="min-w-0 text-right font-bold break-words">{children}</dd>
    </div>
  )
}
