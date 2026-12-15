import { useReducer, useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchTodayLearning, type TodayLearning } from '@/api/learning'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { SolveCard, type SolveTarget } from '@/components/SolveCard'
import { StatusText } from '@/components/StatusText'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Progress } from '@/components/ui/progress'
import { formatDay } from '@/lib/date'
import { useLoad } from '@/lib/useLoad'

/** "더 풀기"로 받아 오는 새 문제 수. 서버가 권장량이 없을 때 주는 개수와 같습니다. */
const MORE_NEW_LIMIT = 20

/**
 * 첫 화면: 오늘의 학습. 모임까지 남은 날과 오늘의 진행, 지금 풀 문제 카드, 다음 차례를 한 화면에 보여 줍니다.
 * 풀 문제의 순서는 채점 전 풀이 → 새 학습 → 이월 → 복습입니다.
 */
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

/** 화면을 열 때 한 번 불러옵니다. 컴포넌트 밖 함수라 `useLoad`가 다시 불러오지 않습니다. */
const loadToday = () => fetchTodayLearning()

function Today({ studyName }: { studyName: string }) {
  const { state, retry } = useLoad(loadToday)

  return (
    <section>
      <PageHeader
        eyebrow={state.kind === 'loaded' ? `${studyName} · ${formatDay(state.data.date)}` : studyName}
        title="오늘의 학습"
      />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' && <TodayLists initial={state.data} />}
    </section>
  )
}

/** 지금 풀 문제를 고르는 순서. 이 화면에서 이미 마친 문제는 뺍니다. */
function buildQueue(today: TodayLearning, doneIds: number[]): SolveTarget[] {
  const queue: SolveTarget[] = []
  const add = (target: SolveTarget) => {
    if (!doneIds.includes(target.questionId) && !queue.some((item) => item.questionId === target.questionId)) {
      queue.push(target)
    }
  }
  for (const item of today.unfinishedAttempts) {
    add({ kind: 'attempt', attemptId: item.attemptId, questionId: item.questionId })
  }
  for (const item of today.newLearning?.items ?? []) {
    add({ kind: 'question', questionId: item.questionId, label: `새 학습 · ${item.problemSetTitle} ${item.order}번` })
  }
  for (const item of today.carryOver.items) {
    add({ kind: 'question', questionId: item.questionId, label: `이월 · ${item.problemSetTitle}` })
  }
  for (const item of today.review.items) {
    add({ kind: 'question', questionId: item.questionId, label: '복습' })
  }
  return queue
}

interface ListsState {
  today: TodayLearning
  /** 이 화면에서 마친 문제. */
  doneIds: number[]
  /** 카드의 문제. `다음 문제`를 누를 때만 다른 문제로 바뀌고, 비어 있으면 목록의 첫 문제로 채웁니다. */
  current: SolveTarget | null
}

type ListsAction =
  /** 오늘의 학습을 새로 받았습니다. 목록만 바꾸고, 카드는 비어 있을 때만 채웁니다. */
  | { type: 'loaded'; today: TodayLearning }
  /** `다음 문제`. 새로 받은 목록이 없으면(더 나중에 보낸 조회가 있으면) 지금 목록에서 고릅니다. */
  | { type: 'next'; today: TodayLearning | null }

/**
 * 목록, 마친 문제, 카드를 한곳에서 바꿉니다.
 * 조회 응답이 보낸 순서와 다르게 도착해도, 응답을 받은 시점의 상태로 카드를 정하려는 것입니다.
 */
function listsReducer(state: ListsState, action: ListsAction): ListsState {
  if (action.type === 'loaded') {
    return {
      ...state,
      today: action.today,
      current: state.current ?? buildQueue(action.today, state.doneIds)[0] ?? null,
    }
  }
  if (state.current === null) {
    return state
  }
  const today = action.today ?? state.today
  const doneIds = [...state.doneIds, state.current.questionId]
  return { today, doneIds, current: buildQueue(today, doneIds)[0] ?? null }
}

function TodayLists({ initial }: { initial: TodayLearning }) {
  const [{ today, doneIds, current }, dispatch] = useReducer(listsReducer, initial, (first) => ({
    today: first,
    doneIds: [],
    current: buildQueue(first, [])[0] ?? null,
  }))
  // `더 풀기`를 누른 뒤의 새 문제 수. 이 뒤의 조회도 같은 개수로 받습니다.
  const [newLimit, setNewLimit] = useState<number>()
  const [moreBusy, setMoreBusy] = useState(false)
  const [moreError, setMoreError] = useState<string | null>(null)
  const lastRequest = useRef(0)
  const { meeting, newLearning, carryOver, review, unfinishedAttempts } = today

  const queue = buildQueue(today, doneIds)
  const currentInQueue = current !== null && queue.some((item) => item.questionId === current.questionId)
  const total = doneIds.length + queue.length + (current !== null && !currentInQueue ? 1 : 0)
  const hasNext = queue.some((item) => item.questionId !== current?.questionId)
  const isOther = (questionId: number) => questionId !== current?.questionId && !doneIds.includes(questionId)

  /** 오늘의 학습을 받습니다. 그사이 더 나중에 보낸 조회가 있으면 이 응답은 버리고 `null`을 돌려줍니다. */
  const fetchLatest = async (limit: number | undefined) => {
    lastRequest.current += 1
    const request = lastRequest.current
    const fresh = await fetchTodayLearning(limit)
    return request === lastRequest.current ? fresh : null
  }

  const handleGraded = () => {
    fetchLatest(newLimit).then(
      (fresh) => {
        if (fresh) {
          dispatch({ type: 'loaded', today: fresh })
        }
      },
      () => {
        // 현황을 못 불러와도 채점 결과는 이미 저장됐습니다. 다음 문제를 누를 때 다시 불러옵니다.
      },
    )
  }
  /**
   * 오늘 권장량을 다 푼 뒤 새 문제를 더 받습니다. 화면을 다시 불러오지 않고 목록만 바꿔서, 카드에 쓰던 답이 남습니다.
   * 누르는 즉시 받는 개수를 늘려서, 응답을 기다리는 동안 보낸 다른 조회도 같은 개수로 받습니다.
   */
  const handleMore = async () => {
    const previousLimit = newLimit
    setNewLimit(MORE_NEW_LIMIT)
    setMoreBusy(true)
    setMoreError(null)
    try {
      const fresh = await fetchLatest(MORE_NEW_LIMIT)
      if (fresh) {
        dispatch({ type: 'loaded', today: fresh })
      }
    } catch (caught) {
      setNewLimit(previousLimit)
      setMoreError(toApiError(caught).message)
    } finally {
      setMoreBusy(false)
    }
  }
  const handleNext = async () => {
    dispatch({ type: 'next', today: await fetchLatest(newLimit) })
  }

  const nextUnfinished = unfinishedAttempts.filter((item) => isOther(item.questionId))
  const nextNew = (newLearning?.items ?? []).filter((item) => isOther(item.questionId))
  const nextCarry = carryOver.items.filter((item) => isOther(item.questionId))
  const nextReview = review.items.filter((item) => isOther(item.questionId))

  return (
    <div className="grid gap-6 pt-6 md:grid-cols-[minmax(0,1fr)_18rem] md:gap-10 md:pt-8">
      <Summary today={today} />
      <div className="flex flex-col gap-10 md:col-start-1 md:row-start-1">
        {current ? (
          <SolveCard
            key={current.questionId}
            target={current}
            position={doneIds.length + 1}
            total={total}
            hasNext={hasNext}
            onGraded={handleGraded}
            onNext={handleNext}
          />
        ) : (
          <section aria-label="지금 풀 문제" className="rounded-3xl border p-7 text-center">
            <h2 className="text-xl font-extrabold">
              {doneIds.length > 0 ? '오늘 할 일을 마쳤어요' : '지금 풀 문제가 없어요'}
            </h2>
          </section>
        )}

        {nextUnfinished.length > 0 && (
          <Block title="채점 전 풀이" summary={`${nextUnfinished.length}개`}>
            <Rows>
              {nextUnfinished.map((item, index) => (
                <Row
                  key={item.attemptId}
                  to={`/attempts/${item.attemptId}`}
                  label={`풀이 ${index + 1}`}
                  action="이어서 채점"
                />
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
          >
            {nextNew.length > 0 ? (
              <Rows>
                {nextNew.map((item) => (
                  <Row
                    key={item.questionId}
                    to={`/questions/${item.questionId}`}
                    label={`${item.problemSetTitle} ${item.order}번`}
                    action="풀기"
                  />
                ))}
              </Rows>
            ) : newLearning.items.length > 0 ? (
              <Note>다음 차례가 없어요.</Note>
            ) : newLearning.remaining > 0 ? (
              <Note>
                <span>오늘 권장량을 다 풀었어요.</span>
                <Button variant="outline" disabled={moreBusy} onClick={() => void handleMore()}>
                  더 풀기
                </Button>
                {moreError && (
                  <span role="alert" className="text-sm font-bold text-wrong">
                    {moreError}
                  </span>
                )}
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
          {nextCarry.length > 0 ? (
            <Rows>
              {nextCarry.map((item, index) => (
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
            <Note>{carryOver.items.length > 0 ? '다음 차례가 없어요.' : '이월된 문제가 없어요.'}</Note>
          )}
        </Block>

        <Block
          title="복습"
          summary={`${review.dueCount}개`}
          note={review.dueCount > review.items.length ? `한 번에 ${review.limit}개까지 보여 드려요.` : undefined}
        >
          {nextReview.length > 0 ? (
            <Rows>
              {nextReview.map((item, index) => (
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
            <Note>{review.items.length > 0 ? '다음 차례가 없어요.' : '오늘 복습할 문제가 없어요.'}</Note>
          )}
        </Block>
      </div>
    </div>
  )
}

/** 모임까지 남은 날과 오늘의 진행. 넓은 화면에서는 오른쪽에, 좁은 화면에서는 맨 위에 둡니다. */
function Summary({ today }: { today: TodayLearning }) {
  const { meeting, newLearning, carryOver, review } = today
  const recommended = newLearning?.recommendedToday ?? null

  return (
    <aside className="rounded-2xl bg-muted p-4 md:col-start-2 md:row-start-1 md:self-start md:p-5">
      {meeting && newLearning ? (
        <>
          <p className="text-sm text-muted-foreground">{meeting.title}까지</p>
          <p className="mt-1 text-3xl font-extrabold tabular-nums md:text-4xl">{daysLeftBig(meeting.daysLeft)}</p>
          <p className="text-sm text-muted-foreground">{formatDay(meeting.meetingDate)}</p>
          {recommended !== null && recommended > 0 && (
            <div className="mt-3 flex flex-col gap-1.5">
              <p className="font-bold tabular-nums">
                오늘 새 학습 {newLearning.doneToday} / {recommended}
              </p>
              <Progress value={Math.min(100, (newLearning.doneToday / recommended) * 100)} aria-label="오늘 새 학습 진행" />
            </div>
          )}
          <p className="mt-2 text-sm text-muted-foreground">남은 문제 {newLearning.remaining}개</p>
        </>
      ) : (
        <div className="flex flex-col items-start gap-2">
          <p className="font-bold">진행 중인 모임이 없어요.</p>
          <Button asChild variant="outline" size="sm">
            <Link to="/meeting">모임 보기</Link>
          </Button>
        </div>
      )}
      <dl className="mt-3 flex gap-6">
        <div>
          <dt className="text-sm text-muted-foreground">이월</dt>
          <dd className="text-xl font-extrabold tabular-nums">{carryOver.remaining}</dd>
        </div>
        <div>
          <dt className="text-sm text-muted-foreground">복습</dt>
          <dd className="text-xl font-extrabold text-review tabular-nums">{review.dueCount}</dd>
        </div>
      </dl>
    </aside>
  )
}

function daysLeftBig(daysLeft: number) {
  if (daysLeft > 0) {
    return `${daysLeft}일`
  }
  return daysLeft === 0 ? '오늘' : '지났어요'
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
