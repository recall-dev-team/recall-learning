import { Children, useCallback, useReducer, useRef, useState, type ReactNode } from 'react'
import { BookOpen, CalendarDays, ChevronDown, ChevronRight, Copy, ListChecks, RefreshCw } from 'lucide-react'
import { Link } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchTodayLearning, type TodayLearning } from '@/api/learning'
import { fetchQuestionIndex, type QuestionInfo } from '@/api/problemSets'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { SolveCard, type SolveTarget } from '@/components/SolveCard'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Progress } from '@/components/ui/progress'
import { formatDay } from '@/lib/date'
import { useLoad } from '@/lib/useLoad'
import { cn } from '@/lib/utils'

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
          illustrated
          title="아직 스터디가 없어요"
          description="스터디를 만들거나 초대 코드로 가입하면 학습을 시작할 수 있어요."
          action={
            <Button asChild size="lg">
              <Link to="/study">스터디 시작하기</Link>
            </Button>
          }
        />
      </section>
    )
  }
  return <Today studyId={me.study.id} studyName={me.study.name} />
}

/** 화면을 열 때 한 번 불러옵니다. 컴포넌트 밖 함수라 `useLoad`가 다시 불러오지 않습니다. */
const loadToday = () => fetchTodayLearning()

function Today({ studyId, studyName }: { studyId: number; studyName: string }) {
  const { state, retry } = useLoad(loadToday)
  // 목록에 질문을 붙이려고 따로 받습니다. 못 받아도 목록은 문제집 이름과 사유로 보여 줍니다.
  const loadQuestions = useCallback(() => fetchQuestionIndex(studyId), [studyId])
  const { state: questionsState } = useLoad(loadQuestions)
  const questions = questionsState.kind === 'loaded' ? questionsState.data : undefined

  return (
    <section>
      <PageHeader
        eyebrow={
          <>
            <CalendarDays aria-hidden="true" className="mr-1.5 inline size-3.5 align-[-2px]" />
            {studyName}
            {state.kind === 'loaded' && <span className="ml-3 font-medium text-muted-foreground">{formatDay(state.data.date)}</span>}
          </>
        }
        title="오늘의 학습"
        illustrated
      />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' && <TodayLists initial={state.data} questions={questions} />}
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
    add({ kind: 'question', questionId: item.questionId, label: `${item.problemSetTitle} ${item.order}번` })
  }
  for (const item of today.carryOver.items) {
    add({ kind: 'question', questionId: item.questionId, tag: '이월', label: item.problemSetTitle })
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

function TodayLists({ initial, questions }: { initial: TodayLearning; questions?: Map<number, QuestionInfo> }) {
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
  // 목록의 질문을 한 번에 펼치거나 접습니다.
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
    <div className="page-content grid gap-5 md:grid-cols-[minmax(0,1fr)_18rem] md:gap-10">
      <Summary today={today} />
      <div className="flex min-w-0 flex-col gap-5 md:col-start-1 md:row-start-1">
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
          <section aria-label="지금 풀 문제" className="card-surface p-7 text-center">
            <h2 className="text-xl font-extrabold motion-safe:animate-rise">
              {doneIds.length > 0 ? '오늘 할 일을 마쳤어요' : '지금 풀 문제가 없어요'}
            </h2>
          </section>
        )}

        <div className="card-surface divide-y divide-border px-5">
          {nextUnfinished.length > 0 && (
            <Block title="채점 전 풀이" toggle={questions !== undefined}>
              {(show) => (
                <Rows>
                  {nextUnfinished.map((item, index) => {
                    const info = questions?.get(item.questionId)
                    return (
                      <Row
                        key={item.attemptId}
                        kind="ungraded"
                        to={`/attempts/${item.attemptId}`}
                        label={info ? numbered(info) : `풀이 ${index + 1}`}
                        question={show ? info?.question : undefined}
                        action="이어서 채점"
                      />
                    )
                  })}
                </Rows>
              )}
            </Block>
          )}

          {meeting && newLearning && (
            <Block title="남은 새 학습" toggle={questions !== undefined && nextNew.length > 0}>
              {(show) => nextNew.length > 0 ? (
                <Rows>
                  {nextNew.map((item) => {
                    const question = questions?.get(item.questionId)?.question
                    const place = `${item.problemSetTitle} ${item.order}번`
                    return (
                      <Row
                        key={item.questionId}
                        kind="new"
                        to={`/questions/${item.questionId}`}
                        label={place}
                        question={show ? question : undefined}
                        action="풀기"
                      />
                    )
                  })}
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
                <Note>이번 학습 범위를 모두 풀었어요.</Note>
              )}
            </Block>
          )}

          <Block
            title="이월"
            toggle={questions !== undefined && nextCarry.length > 0}
            note={
              carryOver.remaining > carryOver.items.length ? `전체 ${carryOver.remaining}개 중 일부만 보여 드려요.` : undefined
            }
          >
            {(show) => nextCarry.length > 0 ? (
              <Rows>
                {nextCarry.map((item) => {
                  const info = questions?.get(item.questionId)
                  return (
                    <Row
                      key={item.questionId}
                      to={`/questions/${item.questionId}`}
                      label={info ? numbered(info) : item.problemSetTitle}
                      kind="carryOver"
                      detail={`${item.meetingTitle}에서 넘어왔어요`}
                      question={show ? info?.question : undefined}
                      action="풀기"
                    />
                  )
                })}
              </Rows>
            ) : (
              <Note>{carryOver.items.length > 0 ? '다음 차례가 없어요.' : '이월된 문제가 없어요.'}</Note>
            )}
          </Block>

          <Block
            title="복습"
            toggle={questions !== undefined && nextReview.length > 0}
            note={review.dueCount > review.items.length ? `전체 ${review.dueCount}개 중 일부만 보여 드려요.` : undefined}
          >
            {(show) => nextReview.length > 0 ? (
              <Rows>
                {nextReview.map((item) => {
                  const info = questions?.get(item.questionId)
                  const reason = REVIEW_REASONS[item.reason]
                  return (
                    <Row
                      key={item.questionId}
                      to={`/questions/${item.questionId}`}
                      label={
                        <>
                          <span className={reason.color}>{reason.label}</span>
                          <span aria-hidden="true" className="mx-2 inline-block h-3 w-px bg-border align-[-1px]" />
                          {info && numbered(info)}
                        </>
                      }
                      kind="review"
                      detail={`예정일 ${formatDay(item.dueDate)}`}
                      question={show ? info?.question : undefined}
                      action="풀기"
                    />
                  )
                })}
              </Rows>
            ) : (
              <Note>{review.items.length > 0 ? '다음 차례가 없어요.' : '오늘 복습할 문제가 없어요.'}</Note>
            )}
          </Block>
        </div>
      </div>
    </div>
  )
}

/** 모임까지 남은 날과 오늘의 진행. 넓은 화면에서는 오른쪽에, 좁은 화면에서는 맨 위에 둡니다. */
function Summary({ today }: { today: TodayLearning }) {
  const { meeting, newLearning, carryOver, review } = today
  // 모임 당일과 그 뒤에는 서버가 권장량을 주지 않습니다(남은 날이 0일). 당일에도 새 학습은 풀 수 있으므로
  // 남은 날을 하루로 보고 아침에 남은 문제 전부(오늘 푼 수 + 남은 수)를 권장량으로 둡니다. 서버 계산과 같은 방식입니다.
  const recommended = newLearning ? (newLearning.recommendedToday ?? newLearning.doneToday + newLearning.remaining) : null

  return (
    <aside className="overflow-hidden rounded-2xl border border-correct-border bg-card px-4 pb-2 shadow-summary md:col-start-2 md:row-start-1 md:self-start md:px-5 md:pb-5">
      {meeting && newLearning ? (
        <>
          <header className="today-card-header -mx-4 flex-wrap justify-between gap-x-2 gap-y-1 bg-correct-soft px-4 py-1.5 text-sm text-muted-foreground md:-mx-5 md:px-5 md:py-3">
            <p className="font-semibold">
              {meeting.title}까지{' '}
              <strong className={cn('text-xl font-extrabold tabular-nums', meeting.daysLeft < 0 ? 'text-wrong' : 'text-correct')}>
                {daysLeftBig(meeting.daysLeft)}
              </strong>
            </p>
            <p className="text-[13px]">{formatDay(meeting.meetingDate)}</p>
          </header>
          {recommended !== null && recommended > 0 && (
            <div className="mt-2 flex flex-col gap-1.5 md:mt-3 md:gap-2.5">
              <p className="flex items-center justify-between gap-2 text-lg font-extrabold tabular-nums">
                오늘 새 학습
                <span className="rounded-lg bg-correct px-2.5 py-0.5 text-sm text-primary-foreground">
                  <strong className="text-xl font-extrabold">{newLearning.doneToday}</strong> / {recommended}
                </span>
              </p>
              <Progress tone="personal" value={Math.min(100, (newLearning.doneToday / recommended) * 100)} aria-label="오늘 새 학습 진행" />
            </div>
          )}
        </>
      ) : (
        <div className="flex flex-col gap-2">
          <p className="today-card-header -mx-4 bg-correct-soft px-4 py-2 font-bold md:-mx-5 md:px-5">진행 중인 모임이 없어요.</p>
          <Button asChild variant="outline" size="sm">
            <Link className="self-start" to="/meeting">모임 보기</Link>
          </Button>
        </div>
      )}
      <dl className="mt-1.5 flex flex-wrap items-center justify-between gap-2 text-sm font-medium text-muted-foreground tabular-nums md:mt-3">
        {meeting && newLearning && (
          <div className="flex items-center gap-1">
            <dt>남은 문제</dt>
            <dd className="text-base font-extrabold text-foreground">{newLearning.remaining}개</dd>
          </div>
        )}
        <div className="flex items-center gap-1">
          <dt>이월</dt>
          <dd className="text-base font-extrabold text-mint">{carryOver.remaining}개</dd>
        </div>
        <div className="flex items-center gap-1">
          <dt>복습</dt>
          <dd className="text-base font-extrabold text-review">{review.dueCount}개</dd>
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

/** 목록 줄의 보조 설명에 쓰는 문제집 이름과 번호. */
function numbered(info: QuestionInfo) {
  return `${info.problemSetTitle} ${info.order}번`
}

/** 복습 사유. 호박·빨강·인디고는 사유 글자에만 씁니다. */
const REVIEW_REASONS = {
  CONFIDENT_WRONG: { label: '확신 오답', color: 'text-caution' },
  OVERDUE: { label: '기한 지남', color: 'text-wrong' },
  DUE_TODAY: { label: '오늘 복습', color: 'text-review' },
}

interface BlockProps {
  title: string
  note?: string
  /** 제목 오른쪽에 이 구역 문제 내용을 펼치는 버튼을 둡니다. 구역마다 따로 펼칩니다. */
  toggle?: boolean
  children: ReactNode | ((showQuestions: boolean) => ReactNode)
}

function Block({ title, note, toggle = false, children }: BlockProps) {
  const [showQuestions, setShowQuestions] = useState(false)
  return (
    <section className="py-6 has-[ul]:pb-3">
      <div className="flex min-h-9 items-center justify-between gap-2">
        <h2 className="text-xl font-extrabold">{title}</h2>
        {toggle && (
          <Button
            variant="ghost"
            size="sm"
            aria-pressed={showQuestions}
            onClick={() => setShowQuestions((value) => !value)}
            className="-mr-2 text-muted-foreground"
          >
            {showQuestions ? '문제 접기' : '문제 펼치기'}
            <ChevronDown aria-hidden="true" className={cn('transition-transform', showQuestions && 'rotate-180')} />
          </Button>
        )}
      </div>
      {note && <p className="mt-1 text-sm text-muted-foreground">{note}</p>}
      {typeof children === 'function' ? children(showQuestions) : children}
    </section>
  )
}

/** 구역마다 처음에 보여 줄 줄 수. 문제가 많으면 목록이 길어져 아래 구역이 밀리므로 나머지는 더 보기로 펼칩니다. */
const VISIBLE_ROWS = 5

function Rows({ children }: { children: ReactNode }) {
  const [expanded, setExpanded] = useState(false)
  const rows = Children.toArray(children)
  const hidden = rows.length - VISIBLE_ROWS
  return (
    <>
      <ul className="mt-2">{expanded || hidden <= 0 ? rows : rows.slice(0, VISIBLE_ROWS)}</ul>
      {hidden > 0 && (
        // 위의 문제 펼치기 버튼처럼 오른쪽에 둡니다. 오른쪽 끝도 그 버튼과 맞춥니다.
        <div className="mt-1 -mr-2 flex justify-end">
          <Button
            variant="ghost"
            size="sm"
            aria-expanded={expanded}
            onClick={() => setExpanded((value) => !value)}
            className="text-muted-foreground"
          >
            {expanded ? '접기' : `${hidden}개 더 보기`}
            <ChevronDown aria-hidden="true" className={cn('transition-transform', expanded && 'rotate-180')} />
          </Button>
        </div>
      )}
    </>
  )
}

const ROW_ICONS = {
  new: { icon: BookOpen, colors: 'text-primary' },
  carryOver: { icon: Copy, colors: 'text-mint' },
  review: { icon: RefreshCw, colors: 'text-review-icon' },
  ungraded: { icon: ListChecks, colors: 'text-ungraded-icon' },
}

interface RowProps {
  to: string
  kind: keyof typeof ROW_ICONS
  label: ReactNode
  detail?: string
  /** 있으면 줄 아래에 질문을 보여 줍니다. */
  question?: string
  action: string
}

function Row({ to, kind, label, detail, question, action }: RowProps) {
  const { icon: Icon, colors } = ROW_ICONS[kind]
  return (
    <li>
      <Link to={to} className="-mx-3 flex items-center gap-3 rounded-[12px] p-3 hover:bg-muted">
        <span className={cn('grid size-6 shrink-0 place-items-center self-start', colors)}>
          <Icon className="size-5" aria-hidden="true" />
        </span>
        <span className="min-w-0 flex-1">
          <span className="block truncate font-semibold">{label}</span>
          {detail && <span className="block text-sm text-muted-foreground">{detail}</span>}
          {question && <span className="mt-2 block border-t border-dashed pt-2 text-sm break-words text-foreground">{question}</span>}
        </span>
        <span className="flex items-center gap-1 text-sm font-bold whitespace-nowrap text-primary">
          {action}
          <ChevronRight aria-hidden="true" className="size-3.5" />
        </span>
      </Link>
    </li>
  )
}

function Note({ children }: { children: ReactNode }) {
  return <div className="mt-2 flex flex-wrap items-center gap-3 text-sm text-muted-foreground">{children}</div>
}
