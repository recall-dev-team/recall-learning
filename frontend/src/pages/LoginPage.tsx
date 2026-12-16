import { useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router'
import { GOOGLE_LOGIN_URL } from '@/api/auth'
import { toApiError } from '@/api/errors'
import { useAuth } from '@/auth/authContext'
import { ChatIllustration } from '@/components/ChatIllustration'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Separator } from '@/components/ui/separator'

/**
 * 로그인 화면. 소셜 로그인이 실패하면 백엔드가 `/login?error`로 돌려보냅니다.
 * 개발용 로그인은 개발 서버(npm run dev)에서만 보입니다. 백엔드 local 프로필의 `/dev/login`을 씁니다.
 * 개발용 사용자 id는 로컬 DB마다 다를 수 있어 직접 입력합니다(백엔드 시작 로그에 나옴).
 *
 * 앱을 열 때 로그인 상태를 되살리는 동안(`loading`)에는 버튼을 막습니다. 그 사이 로그인하면 늦게 끝난 복원 실패가
 * 새로 받은 토큰을 지울 수 있어서입니다.
 */
export function LoginPage() {
  const { status, devLogin } = useAuth()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const [devError, setDevError] = useState<string | null>(null)
  const [devUserId, setDevUserId] = useState('1')
  const restoring = status === 'loading'

  if (status === 'authenticated') {
    return <Navigate to="/" replace />
  }

  const handleDevLogin = async () => {
    const userId = Number(devUserId)
    if (!Number.isInteger(userId) || userId < 1) {
      setDevError('사용자 id를 1 이상의 숫자로 입력해 주세요.')
      return
    }
    setDevError(null)
    try {
      await devLogin(userId)
      navigate('/', { replace: true })
    } catch (error) {
      setDevError(toApiError(error).message)
    }
  }

  return (
    <main className="flex min-h-svh flex-col justify-center px-[max(1.5rem,calc((100%-21rem)/2))] py-8 text-center">
      <ChatIllustration className="mx-auto mb-5 w-64 max-w-full motion-safe:animate-rise" />
      <h1 className="text-[43px] leading-none font-extrabold tracking-tight motion-safe:animate-rise motion-safe:[animation-delay:60ms]">recall</h1>
      <p className="mt-4 mb-8 leading-7 font-medium text-muted-foreground motion-safe:animate-rise motion-safe:[animation-delay:120ms]">
        풀고, 잊기 전에 다시 꺼내고,
        <br />
        모임에서 같이 고쳐요.
      </p>

      {searchParams.has('error') && (
        <p role="alert" className="mb-4 text-sm font-bold text-wrong">
          로그인하지 못했어요. 다시 시도해 주세요.
        </p>
      )}
      {restoring ? (
        <p className="py-3 text-sm text-muted-foreground">로그인 상태를 확인하는 중...</p>
      ) : (
        <Button asChild size="lg" className="h-12 text-base motion-safe:animate-rise motion-safe:[animation-delay:180ms]">
          <a href={GOOGLE_LOGIN_URL}>Google로 로그인</a>
        </Button>
      )}

      {import.meta.env.DEV && (
        <section className="mt-10 motion-safe:animate-rise motion-safe:[animation-delay:240ms]">
          <Separator className="mb-6" />
          <form
            className="flex items-end gap-2"
            onSubmit={(event) => {
              event.preventDefault()
              void handleDevLogin()
            }}
          >
            <div className="flex w-24 flex-col gap-1.5">
              <Label htmlFor="dev-user-id" className="text-muted-foreground">
                개발용 id
              </Label>
              <Input
                id="dev-user-id"
                type="number"
                min={1}
                value={devUserId}
                onChange={(event) => setDevUserId(event.target.value)}
              />
            </div>
            <Button type="submit" variant="outline" className="h-auto flex-1 py-3 text-base md:text-sm" disabled={restoring}>
              개발용 로그인
            </Button>
          </form>
          {devError && (
            <p role="alert" className="mt-2 text-sm text-wrong">
              {devError}
            </p>
          )}
        </section>
      )}
    </main>
  )
}
