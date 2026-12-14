import { useCallback, useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { fetchTodayLearning, type TodayLearning } from '@/api/learning'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { StatusText } from '@/components/StatusText'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { formatDay } from '@/lib/date'
import { useLoad } from '@/lib/useLoad'

/** "더 풀기"로 받아 오는 새 문제 수. 서버가 권장량이 없을 때 주는 개수와 같습니다. */
const MORE_NEW_LIMIT = 20

/** 첫 화면: 오늘의 학습. 채점 전 풀이 → 새 학습 → 이월 → 복습 순으로 보여 줍니다. */
export function TodayPage() {
  const { me } = useAuth()

  if (!me?.study) {
    return (
      <section>
        <PageHeader title="오늘의 학습" />
        <Empty
          title="아직 스터디가 없어요"
          description="스터디를 만들거나 초대 코드로 가입하면 학습을 시작할 수 있어요."
          action={
            <Button asChild>
              <Link to="/study">스터디 시작하기</Link>
            </Button>
          }
        />
      </section>
    )
  }
  return <Today studyName={me.study.name} />
}

function Today({ studyName }: { studyName: string }) {
  const [newLimit, setNewLimit] = useState<number>()
  const load = useCallback(() => fetchTodayLearning(newLimit), [newLimit])
  const { state, retry } = useLoad(load)

  return (
    <section>
      <PageHeader
        eyebrow={state.kind === 'loaded' ? `${studyName} · ${formatDay(state.data.date)}` : studyName}
        title="오늘의 학습"
      />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' && <TodayLists today={state.data} onMore={() => setNewLimit(MORE_NEW_LIMIT)} />}
    </section>
  )
}

function TodayLists({ today, onMore }: { today: TodayLearning; onMore: () => void }) {
  const { meeting, newLearning, carryOver, review, unfinishedAttempts } = today

  return (
    <div className="flex flex-col gap-10 pt-8">
      {unfinishedAttempts.length > 0 && (
        <Block title="채점 전 풀이" summary={`${unfinishedAttempts.length}개`}>
          <Rows>
            {unfinishedAttempts.map((item, index) => (
              <Row key={item.attemptId} to={`/attempts/${item.attemptId}`} label={`풀이 ${index + 1}`} action="이어서 채점" />
            ))}
          </Rows>
        </Block>
      )}

      {meeting && newLearning ? (
        <Block
          title="새 학습"
          summary={
            newLearning.recommendedToday === null
              ? `남은 문제 ${newLearning.remaining}개`
              : `오늘 ${newLearning.doneToday}/${newLearning.recommendedToday} · 남은 문제 ${newLearning.remaining}개`
          }
          note={`${meeting.title} · ${formatDay(meeting.meetingDate)} · ${daysLeftText(meeting.daysLeft)}`}
        >
          {newLearning.items.length > 0 ? (
            <Rows>
              {newLearning.items.map((item) => (
                <Row
                  key={item.questionId}
                  to={`/questions/${item.questionId}`}
                  label={`${item.problemSetTitle} ${item.order}번`}
                  action="풀기"
                />
              ))}
            </Rows>
          ) : newLearning.remaining > 0 ? (
            <Note>
              <span>오늘 권장량을 다 풀었어요.</span>
              <Button variant="outline" onClick={onMore}>
                더 풀기
              </Button>
            </Note>
          ) : (
            <Note>이번 범위를 모두 풀었어요.</Note>
          )}
        </Block>
      ) : (
        <Block title="새 학습">
          <Note>
            <span>진행 중인 모임이 없어요.</span>
            <Button asChild variant="outline">
              <Link to="/meeting">모임 보기</Link>
            </Button>
          </Note>
        </Block>
      )}

      <Block
        title="이월"
        summary={`${carryOver.remaining}개`}
        note={
          carryOver.remaining > carryOver.items.length ? `${carryOver.items.length}개까지 보여 드려요.` : undefined
        }
      >
        {carryOver.items.length > 0 ? (
          <Rows>
            {carryOver.items.map((item, index) => (
              <Row
                key={item.questionId}
                to={`/questions/${item.questionId}`}
                label={`이월 ${index + 1}`}
                detail={`${item.problemSetTitle} · ${item.meetingTitle}`}
                action="풀기"
              />
            ))}
          </Rows>
        ) : (
          <Note>이월된 문제가 없어요.</Note>
        )}
      </Block>

      <Block
        title="복습"
        summary={`${review.dueCount}개`}
        note={review.dueCount > review.items.length ? `한 번에 ${review.limit}개까지 보여 드려요.` : undefined}
      >
        {review.items.length > 0 ? (
          <Rows>
            {review.items.map((item, index) => (
              <Row
                key={item.questionId}
                to={`/questions/${item.questionId}`}
                label={`복습 ${index + 1}`}
                detail={`예정일 ${formatDay(item.dueDate)}`}
                status={<ReviewReasonText reason={item.reason} />}
                action="풀기"
              />
            ))}
          </Rows>
        ) : (
          <Note>오늘 복습할 문제가 없어요.</Note>
        )}
      </Block>
    </div>
  )
}

function daysLeftText(daysLeft: number) {
  if (daysLeft > 0) {
    return `${daysLeft}일 남음`
  }
  return daysLeft === 0 ? '오늘 모임' : '모임일이 지났어요'
}

function ReviewReasonText({ reason }: { reason: TodayLearning['review']['items'][number]['reason'] }) {
  if (reason === 'CONFIDENT_WRONG') {
    return <StatusText tone="caution">확신 오답</StatusText>
  }
  if (reason === 'OVERDUE') {
    return <StatusText tone="wrong">기한 지남</StatusText>
  }
  return <StatusText tone="review">오늘</StatusText>
}

interface BlockProps {
  title: string
  summary?: string
  note?: string
  children: ReactNode
}

function Block({ title, summary, note, children }: BlockProps) {
  return (
    <section>
      <div className="flex flex-wrap items-baseline justify-between gap-x-4">
        <h2 className="text-xl font-extrabold">{title}</h2>
        {summary && <p className="text-sm font-bold text-muted-foreground tabular-nums">{summary}</p>}
      </div>
      {note && <p className="mt-1 text-sm text-muted-foreground">{note}</p>}
      <div className="mt-3">{children}</div>
    </section>
  )
}

function Rows({ children }: { children: ReactNode }) {
  return <ul className="divide-y border-y">{children}</ul>
}

interface RowProps {
  to: string
  label: string
  detail?: string
  status?: ReactNode
  action: string
}

function Row({ to, label, detail, status, action }: RowProps) {
  return (
    <li>
      <Link to={to} className="flex min-h-14 items-center gap-4 px-2 py-2 transition-colors hover:bg-muted">
        <span className="min-w-0 flex-1">
          <span className="block font-semibold break-words">{label}</span>
          {detail && <span className="block text-sm text-muted-foreground">{detail}</span>}
        </span>
        {status}
        <span className="text-sm font-bold whitespace-nowrap text-primary">{action}</span>
      </Link>
    </li>
  )
}

function Note({ children }: { children: ReactNode }) {
  return <div className="flex flex-wrap items-center gap-3 border-y px-2 py-4 text-muted-foreground">{children}</div>
}
