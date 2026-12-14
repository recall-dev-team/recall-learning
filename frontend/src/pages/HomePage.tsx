import { useAuth } from '../auth/authContext'

/** 첫 화면. 지금은 내 정보(GET /api/users/me)만 보여 주는 예시입니다. 각 도메인 화면이 생기면 이곳에서 연결합니다. */
export function HomePage() {
  const { me } = useAuth()

  if (!me) {
    return null
  }
  return (
    <section>
      <h1>{me.nickname}님</h1>
      <dl className="info">
        <dt>로그인</dt>
        <dd>{me.provider}</dd>
        <dt>스터디</dt>
        <dd>{me.study ? `${me.study.name} (${me.study.role === 'LEADER' ? '스터디장' : '구성원'})` : '아직 없음'}</dd>
      </dl>
    </section>
  )
}
