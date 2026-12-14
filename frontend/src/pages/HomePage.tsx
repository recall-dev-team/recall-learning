import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'

/** 첫 화면. 지금은 내 정보(GET /api/users/me)만 보여 주는 예시입니다. 오늘의 학습 화면이 생기면 바꿉니다. */
export function HomePage() {
  const { me } = useAuth()

  if (!me) {
    return null
  }
  return (
    <section>
      <PageHeader eyebrow={me.study?.name} title={`${me.nickname}님, 반가워요.`} />
      <dl className="mt-8 grid max-w-md grid-cols-[6rem_1fr] gap-y-3 text-base">
        <dt className="text-muted-foreground">로그인</dt>
        <dd>{me.provider}</dd>
        <dt className="text-muted-foreground">스터디</dt>
        <dd>{me.study ? `${me.study.name} (${me.study.role === 'LEADER' ? '스터디장' : '구성원'})` : '아직 없음'}</dd>
      </dl>
    </section>
  )
}
