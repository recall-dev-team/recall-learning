import { useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router'
import { GOOGLE_LOGIN_URL } from '../api/auth'
import { toApiError } from '../api/errors'
import { useAuth } from '../auth/authContext'

const DEV_USER_IDS = [1, 2, 3, 4]

/**
 * 로그인 화면. 소셜 로그인이 실패하면 백엔드가 `/login?error`로 돌려보냅니다.
 * 개발용 로그인 버튼은 개발 서버(npm run dev)에서만 보입니다. 백엔드 local 프로필의 `/dev/login`을 씁니다.
 */
export function LoginPage() {
  const { status, devLogin } = useAuth()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const [devError, setDevError] = useState<string | null>(null)

  if (status === 'authenticated') {
    return <Navigate to="/" replace />
  }

  const handleDevLogin = async (userId: number) => {
    setDevError(null)
    try {
      await devLogin(userId)
      navigate('/', { replace: true })
    } catch (error) {
      setDevError(toApiError(error).message)
    }
  }

  return (
    <main className="login">
      <h1>Recall Learning</h1>
      {searchParams.has('error') && <p className="error">로그인하지 못했습니다. 다시 시도해 주세요.</p>}
      <a className="button" href={GOOGLE_LOGIN_URL}>
        Google로 로그인
      </a>

      {import.meta.env.DEV && (
        <section className="dev-login">
          <h2>개발용 로그인</h2>
          <div className="dev-login-buttons">
            {DEV_USER_IDS.map((userId) => (
              <button key={userId} type="button" onClick={() => void handleDevLogin(userId)}>
                개발용 {userId}
              </button>
            ))}
          </div>
          {devError && <p className="error">{devError}</p>}
        </section>
      )}
    </main>
  )
}
