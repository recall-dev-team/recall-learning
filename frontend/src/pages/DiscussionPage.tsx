import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router'
import {
  completeMeeting,
  confirmAgenda,
  fetchAgenda,
  fetchCandidates,
  fetchQuestionStats,
  saveAgendaResult,
  type AgendaItem,
  type AgendaResult,
  type Candidate,
  type CandidateReason,
  type MeetingCompletion,
  type QuestionStat,
} from '@/api/discussion'
import { toApiError } from '@/api/errors'
import { fetchFirstAnswers } from '@/api/learning'
import { fetchCurrentMeeting, type Meeting } from '@/api/meetings'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { RefreshControl } from '@/components/RefreshControl'
import { StatusText } from '@/components/StatusText'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { TextBlock } from '@/components/TextBlock'
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Label } from '@/components/ui/label'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { Textarea } from '@/components/ui/textarea'
import { formatDay, todayInSeoul } from '@/lib/date'
import { useLoad } from '@/lib/useLoad'

const REASONS: Record<CandidateReason, { label: string; tone: 'caution' | 'wrong' }> = {
  CONFIDENT_WRONG: { label: '확신 오답', tone: 'caution' },
  SPLIT: { label: '갈림', tone: 'caution' },
  LOW_CORRECT_RATE: { label: '정답률 낮음', tone: 'wrong' },
}

/** 프론트에서 동작을 바꾸는 코드만 적습니다. 정본은 백엔드 `LearningErrorCode`입니다. */
const OWN_GRADING_REQUIRED = 'OWN_GRADING_REQUIRED'

// 하루의 기준이 한국 시간이므로 완료 시각도 한국 시간으로 보여 줍니다.
const dateTimeFormat = new Intl.DateTimeFormat('ko-KR', {
  month: 'long',
  day: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23',
  timeZone: 'Asia/Seoul',
})

/**
 * 토론 화면: 첫 풀이 통계, 토론 후보, 안건, 토론 결과, 모임 완료 (docs/DOMAIN_RULES.md "토론과 모임 완료").
 * 통계·후보·안건·결과는 구성원 모두 보고, 안건 확정·결과 저장·모임 완료는 스터디장에게만 보입니다. 권한은 서버가 다시 확인합니다.
 */
export function DiscussionPage() {
  const { me } = useAuth()

  if (!me?.study) {
    return (
      <section>
        <PageHeader title="토론" />
        <Empty title="아직 스터디가 없어요" description="스터디를 만들거나 초대 코드로 가입하면 토론을 볼 수 있어요." />
      </section>
    )
  }
  return <CurrentDiscussion key={me.study.id} studyId={me.study.id} isLeader={me.study.role === 'LEADER'} />
}

type Completed = { meeting: Meeting; completion: MeetingCompletion }

/**
 * 진행 중인 모임을 찾아 토론을 보여 줍니다. 완료하면 진행 중인 모임 조회가 비므로, 완료한 모임과 완료 결과를 화면 상태로 들고
 * 읽기 전용으로 계속 보여 줍니다. 화면을 다시 열면 진행 중인 모임이 없는 상태가 됩니다.
 */
function CurrentDiscussion({ studyId, isLeader }: { studyId: number; isLeader: boolean }) {
  const load = useCallback(() => fetchCurrentMeeting(studyId), [studyId])
  const { state, retry } = useLoad(load)
  const [completed, setCompleted] = useState<Completed | null>(null)

  if (completed) {
    return (
      <Discussion
        studyId={studyId}
        meeting={completed.meeting}
        isLeader={isLeader}
        completion={completed.completion}
      />
    )
  }
  if (state.kind !== 'loaded' || state.data === null) {
    return (
      <section>
        <PageHeader title="토론" />
        {state.kind === 'loading' && <Loading />}
        {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
        {state.kind === 'loaded' && (
          <Empty
            title="진행 중인 모임이 없어요"
            description="모임이 진행 중일 때 안건을 정하고 토론 결과를 남길 수 있어요."
            action={
              <Button asChild variant="outline">
                <Link to="/meeting">모임으로</Link>
              </Button>
            }
          />
        )}
      </section>
    )
  }
  const meeting = state.data
  return (
    <Discussion
      key={meeting.id}
      studyId={studyId}
      meeting={meeting}
      isLeader={isLeader}
      onCompleted={(completion) => setCompleted({ meeting, completion })}
    />
  )
}

interface DiscussionData {
  stats: QuestionStat[]
  candidates: Candidate[]
  agenda: AgendaItem[]
}

interface DiscussionProps {
  studyId: number
  meeting: Meeting
  isLeader: boolean
  /** 있으면 완료한 모임이라 바꾸는 기능을 감춥니다. */
  completion?: MeetingCompletion
  onCompleted?: (completion: MeetingCompletion) => void
}

interface Loaded {
  /** 마지막으로 받은 이 모임의 정보(제목, 날짜). */
  meeting: Meeting
  /** 새로고침 때 진행 중인 모임이 없거나 다른 모임이었으면 true. 다른 곳에서 완료됐거나 바뀐 것입니다. */
  gone: boolean
  data: DiscussionData
  loadedAt: Date
}

/**
 * 통계·후보·안건을 함께 불러옵니다. 새로고침하는 동안에도 이전 값을 두고, 새로고침이 실패하면 이전 값 위에 실패 문구만 보여 줍니다.
 * 처음 상태가 불러오는 중이라 effect에서는 응답이 오면 결과만 넣습니다.
 *
 * 새로고침할 때는 진행 중인 모임도 다시 불러옵니다. 다른 곳에서 모임 날짜를 바꾸면 완료 버튼 조건이 달라지기 때문입니다.
 * 처음에는 넘겨받은 모임을 쓰고, 완료한 뒤에는 진행 중인 모임이 없는 것이 정상이라 부르지 않습니다.
 */
function Discussion({ studyId, meeting, isLeader, completion, onCompleted }: DiscussionProps) {
  const [loaded, setLoaded] = useState<Loaded | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [refreshing, setRefreshing] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const meetingId = meeting.id

  useEffect(() => {
    let cancelled = false
    const currentRequest: Promise<Meeting | null> =
      attempt === 0 || completion ? Promise.resolve(meeting) : fetchCurrentMeeting(studyId)
    Promise.all([currentRequest, fetchQuestionStats(meetingId), fetchCandidates(meetingId), fetchAgenda(meetingId)]).then(
      ([current, stats, candidates, agenda]) => {
        if (!cancelled) {
          const same = current?.id === meetingId
          setLoaded((previous) => ({
            meeting: same && current ? current : (previous?.meeting ?? meeting),
            gone: !same,
            data: { stats, candidates, agenda },
            loadedAt: new Date(),
          }))
          setError(null)
          setRefreshing(false)
        }
      },
      (loadError: unknown) => {
        if (!cancelled) {
          setError(loadError)
          setRefreshing(false)
        }
      },
    )
    return () => {
      cancelled = true
    }
  }, [studyId, meeting, meetingId, completion, attempt])

  const refresh = () => {
    setRefreshing(true)
    setAttempt((count) => count + 1)
  }
  const retry = () => {
    setError(null)
    refresh()
  }

  // 바꾸는 요청의 응답이 곧 최신 상태라 바로 넣습니다. 다시 불러오기를 기다리는 동안 이전 값으로 다시 저장되지 않게 하려는 것입니다.
  // 그리고 시도 번호를 올려, 요청 전에 시작해 이전 상태를 들고 올 조회는 버리고(effect의 cancelled) 새로 불러옵니다.
  const invalidate = () => setAttempt((count) => count + 1)
  const applyAgenda = (agenda: AgendaItem[]) => {
    setLoaded((previous) => previous && { ...previous, data: { ...previous.data, agenda } })
    invalidate()
  }
  const applyResult = (saved: AgendaResult) => {
    setLoaded(
      (previous) =>
        previous && {
          ...previous,
          data: {
            ...previous.data,
            agenda: previous.data.agenda.map((item) =>
              item.questionId === saved.questionId
                ? { ...item, result: { conclusion: saved.conclusion, criterionChanged: saved.criterionChanged } }
                : item,
            ),
          },
        },
    )
    invalidate()
  }

  const shown = loaded?.meeting ?? meeting
  const gone = loaded?.gone ?? false
  const editable = isLeader && !completion && !gone
  const questionText = (questionId: number) =>
    loaded?.data.stats.find((stat) => stat.questionId === questionId)?.question ?? `문제 ${questionId}`

  return (
    <section>
      <PageHeader
        eyebrow={`${shown.title} · ${formatDay(shown.meetingDate)}`}
        title="토론"
        action={
          editable && loaded && onCompleted ? (
            <CompleteButton meeting={shown} agenda={loaded.data.agenda} onCompleted={onCompleted} />
          ) : undefined
        }
      />
      {loaded && (
        <div className="flex flex-col items-end gap-1 pt-4">
          <RefreshControl loadedAt={loaded.loadedAt} refreshing={refreshing} onRefresh={refresh} />
          {error !== null && (
            <p role="alert" className="text-sm font-semibold text-wrong">
              새로 불러오지 못했어요. {toApiError(error).message}
            </p>
          )}
        </div>
      )}
      {gone ? (
        <Empty
          title="이 모임은 더 이상 진행 중이 아니에요"
          description="다른 곳에서 모임을 완료했거나 새 모임이 시작됐어요."
          action={
            <Button asChild variant="outline">
              <Link to="/meeting">모임으로</Link>
            </Button>
          }
        />
      ) : loaded ? (
        <div className="flex flex-col gap-12 pt-4">
          {completion && <CompletionSummary completion={completion} questionText={questionText} />}
          <AgendaSection
            meetingId={meetingId}
            agenda={loaded.data.agenda}
            questionText={questionText}
            editable={editable}
            comparable={!completion}
            onResultSaved={applyResult}
          />
          <SelectSection
            meetingId={meetingId}
            data={loaded.data}
            editable={editable}
            onConfirmed={applyAgenda}
          />
        </div>
      ) : error !== null ? (
        <ErrorState error={error} onRetry={retry} />
      ) : (
        <Loading />
      )}
    </section>
  )
}

/** 완료할 수 없는 이유. 서버가 다시 확인하므로 여기서는 버튼을 누르기 전에 알려 주기만 합니다. */
function completeBlocker(meeting: Meeting, agenda: AgendaItem[]): string | null {
  if (todayInSeoul() < meeting.meetingDate) {
    return `${formatDay(meeting.meetingDate)}부터 완료할 수 있어요`
  }
  if (agenda.length === 0) {
    return '안건을 확정해야 완료할 수 있어요'
  }
  const missing = agenda.filter((item) => item.result === null).length
  return missing > 0 ? `결과가 없는 안건이 ${missing}개 있어요` : null
}

function CompleteButton({
  meeting,
  agenda,
  onCompleted,
}: {
  meeting: Meeting
  agenda: AgendaItem[]
  onCompleted: (completion: MeetingCompletion) => void
}) {
  const [completing, setCompleting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const blocker = completeBlocker(meeting, agenda)

  const complete = async () => {
    setCompleting(true)
    setError(null)
    try {
      onCompleted(await completeMeeting(meeting.id))
    } catch (completeError) {
      setError(toApiError(completeError).message)
      setCompleting(false)
    }
  }

  return (
    <div className="flex shrink-0 flex-col items-end gap-2">
      <AlertDialog>
        <AlertDialogTrigger asChild>
          <Button size="lg" disabled={blocker !== null || completing}>
            {completing ? '완료하는 중...' : '모임 완료'}
          </Button>
        </AlertDialogTrigger>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>모임을 완료할까요?</AlertDialogTitle>
            <AlertDialogDescription>
              안건 {agenda.length}개의 결과로 모임을 마쳐요. 완료하면 안건과 결과를 바꿀 수 없고, 안건 문제의 공동 복습일이
              당겨져요.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>취소</AlertDialogCancel>
            <AlertDialogAction onClick={() => void complete()}>완료</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
      {blocker && <p className="text-sm text-muted-foreground">{blocker}</p>}
      {error && (
        <p role="alert" className="max-w-xs text-right text-sm font-semibold text-wrong">
          {error}
        </p>
      )}
    </div>
  )
}

function CompletionSummary({
  completion,
  questionText,
}: {
  completion: MeetingCompletion
  questionText: (questionId: number) => string
}) {
  return (
    <section className="rounded-xl border p-5">
      <h2 className="text-xl font-extrabold">모임을 완료했어요</h2>
      <p className="mt-1 text-sm text-muted-foreground">{dateTimeFormat.format(new Date(completion.completedAt))} 완료</p>
      <h3 className="mt-5 font-bold">공동 복습이 당겨진 인원</h3>
      <ul className="mt-2 divide-y border-y">
        {completion.rescheduled.map((item) => (
          <li key={item.questionId} className="flex items-start justify-between gap-4 py-3">
            <span className="font-semibold">{questionText(item.questionId)}</span>
            <span className="shrink-0 text-sm text-muted-foreground tabular-nums">{item.affectedMembers}명</span>
          </li>
        ))}
      </ul>
    </section>
  )
}

function AgendaSection({
  meetingId,
  agenda,
  questionText,
  editable,
  comparable,
  onResultSaved,
}: {
  meetingId: number
  agenda: AgendaItem[]
  questionText: (questionId: number) => string
  editable: boolean
  /** 완료한 모임은 화면을 떠나면 다시 볼 수 없어 첫 답변 비교 링크를 감춥니다. */
  comparable: boolean
  onResultSaved: (saved: AgendaResult) => void
}) {
  return (
    <section>
      <div className="flex items-baseline justify-between gap-4">
        <h2 className="text-xl font-extrabold">안건</h2>
        <p className="text-sm font-bold text-muted-foreground tabular-nums">{agenda.length}개</p>
      </div>
      {agenda.length === 0 ? (
        <Empty
          title="아직 안건이 없어요"
          description={editable ? '아래 토론 후보에서 골라 안건을 확정하세요.' : '스터디장이 안건을 확정하면 여기에 보여요.'}
        />
      ) : (
        <ol className="mt-3 divide-y border-y">
          {agenda.map((item) => (
            <AgendaRow
              key={item.questionId}
              meetingId={meetingId}
              item={item}
              question={questionText(item.questionId)}
              editable={editable}
              comparable={comparable}
              onSaved={onResultSaved}
            />
          ))}
        </ol>
      )}
    </section>
  )
}

function AgendaRow({
  meetingId,
  item,
  question,
  editable,
  comparable,
  onSaved,
}: {
  meetingId: number
  item: AgendaItem
  question: string
  editable: boolean
  comparable: boolean
  onSaved: (saved: AgendaResult) => void
}) {
  const [editing, setEditing] = useState(false)
  const { snapshot, result } = item

  return (
    <li className="flex flex-col gap-3 py-5">
      <div className="flex items-start justify-between gap-4">
        <div>
          <p className="font-semibold break-words whitespace-pre-wrap">{question}</p>
          <p className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-sm text-muted-foreground tabular-nums">
            <span>
              확정 때 첫 풀이 {snapshot.firstAttempts}명 · 정답률 {rateText(snapshot.firstAttempts, snapshot.correctRate)} · 확신
              오답 {snapshot.confidentWrong}명
            </span>
            <Reasons reasons={snapshot.reasons} />
          </p>
          {/* 결과를 적는 중에는 화면을 옮기면 입력이 사라지므로 감춥니다. */}
          {comparable && !editing && (
            <Link
              to={`/questions/${item.questionId}/first-answers`}
              state={{ from: 'discussion' }}
              className="mt-2 inline-block text-sm font-bold text-primary hover:underline"
            >
              첫 답변 보기
            </Link>
          )}
        </div>
        {editable && !editing && (
          <Button variant="outline" size="sm" onClick={() => setEditing(true)}>
            {result ? '결과 수정' : '결과 적기'}
          </Button>
        )}
      </div>
      {editing ? (
        <ResultForm
          meetingId={meetingId}
          item={item}
          onCancel={() => setEditing(false)}
          onSaved={(saved) => {
            setEditing(false)
            onSaved(saved)
          }}
        />
      ) : result ? (
        <div className="flex flex-col gap-2 rounded-lg bg-muted/50 p-4">
          <TextBlock label="결론">{result.conclusion}</TextBlock>
          {result.criterionChanged && (
            <div>
              <StatusText tone="caution">O 기준 바뀜</StatusText>
            </div>
          )}
        </div>
      ) : (
        <StatusText tone="muted">토론 결과 없음</StatusText>
      )}
    </li>
  )
}

type CriterionState = { kind: 'loading' } | { kind: 'loaded'; value: string } | { kind: 'unavailable'; message: string }

/**
 * 토론 결과 입력. O 기준 칸은 지금 기준(first-answers의 `currentCriterion`)으로 채우고, 고치지 않으면 그 값을 그대로 보내
 * 기준이 바뀌지 않게 합니다. 서버는 새 기준이 없으면 이 안건에서 바꿨던 기준을 처음 기준으로 되돌리기 때문입니다.
 * 스터디장이 그 문제 첫 풀이를 채점하지 않았으면 지금 기준을 받을 수 없어 빈칸으로 둡니다.
 */
function ResultForm({
  meetingId,
  item,
  onCancel,
  onSaved,
}: {
  meetingId: number
  item: AgendaItem
  onCancel: () => void
  onSaved: (saved: AgendaResult) => void
}) {
  const questionId = item.questionId
  const criterionChanged = item.result?.criterionChanged ?? false
  const [conclusion, setConclusion] = useState(item.result?.conclusion ?? '')
  const [current, setCurrent] = useState<CriterionState>({ kind: 'loading' })
  const [criterionInput, setCriterionInput] = useState<string | null>(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false
    fetchFirstAnswers(questionId).then(
      (firstAnswers) => !cancelled && setCurrent({ kind: 'loaded', value: firstAnswers.currentCriterion }),
      (loadError: unknown) => {
        if (cancelled) {
          return
        }
        const apiError = toApiError(loadError)
        setCurrent({
          kind: 'unavailable',
          message:
            apiError.code === OWN_GRADING_REQUIRED
              ? '내 첫 풀이를 채점하지 않아 지금 O 기준을 불러오지 못했어요. 기준을 바꿀 때만 새 기준을 적어 주세요.'
              : `지금 O 기준을 불러오지 못했어요. ${apiError.message} 기준을 바꿀 때만 새 기준을 적어 주세요.`,
        })
      },
    )
    return () => {
      cancelled = true
    }
  }, [questionId])

  const criterion = criterionInput ?? (current.kind === 'loaded' ? current.value : '')
  const criterionBlank = criterion.trim() === ''
  const conclusionBlank = conclusion.trim() === ''

  const save = async (newCriterion: string | undefined) => {
    setSaving(true)
    setError(null)
    try {
      onSaved(await saveAgendaResult(meetingId, questionId, { conclusion, newCriterion }))
    } catch (saveError) {
      setError(toApiError(saveError).message)
      setSaving(false)
    }
  }

  const conclusionId = `conclusion-${questionId}`
  const criterionId = `criterion-${questionId}`
  return (
    <form
      className="flex flex-col gap-4 rounded-lg border p-4"
      onSubmit={(event) => {
        event.preventDefault()
        void save(criterionBlank ? undefined : criterion)
      }}
    >
      <div className="flex flex-col gap-2">
        <Label htmlFor={conclusionId}>결론</Label>
        <Textarea id={conclusionId} value={conclusion} onChange={(event) => setConclusion(event.target.value)} />
      </div>
      <div className="flex flex-col gap-2">
        <Label htmlFor={criterionId}>O 기준</Label>
        <p className="text-sm text-muted-foreground">
          고치면 저장할 때 이 문제의 O 기준이 바로 바뀌고, 그 뒤에 내는 풀이부터 새 기준을 써요.
        </p>
        <Textarea
          id={criterionId}
          value={criterion}
          disabled={current.kind === 'loading'}
          placeholder={current.kind === 'loading' ? '지금 기준을 불러오는 중...' : undefined}
          onChange={(event) => setCriterionInput(event.target.value)}
        />
        {current.kind === 'unavailable' && <p className="text-sm text-muted-foreground">{current.message}</p>}
        {criterionChanged && criterionBlank && (
          <p className="text-sm font-semibold text-caution">
            새 기준을 비워 두고 저장하면 이 안건에서 바꿨던 O 기준이 처음 기준으로 돌아가요.
          </p>
        )}
      </div>
      {error && (
        <p role="alert" className="text-sm font-semibold text-wrong">
          {error}
        </p>
      )}
      <div className="flex flex-wrap justify-end gap-2">
        <Button type="button" variant="ghost" onClick={onCancel} disabled={saving}>
          취소
        </Button>
        {criterionChanged && (
          <Button type="button" variant="outline" disabled={saving || conclusionBlank} onClick={() => void save(undefined)}>
            처음 기준으로 되돌리기
          </Button>
        )}
        <Button type="submit" disabled={saving || conclusionBlank || current.kind === 'loading'}>
          {saving ? '저장하는 중...' : '저장'}
        </Button>
      </div>
    </form>
  )
}

/**
 * 토론 후보와 범위 전체 통계. 스터디장은 체크해 안건을 확정합니다. 기본은 후보에서 고르고, 범위 전체를 펼치면 후보가 아닌
 * 범위 문제도 고를 수 있습니다(후보가 아니어도 범위 문제면 안건이 될 수 있음). O 기준을 바꾼 안건은 서버가 빼지 못하게 하므로
 * 화면에서도 체크 해제를 막습니다.
 */
function SelectSection({
  meetingId,
  data,
  editable,
  onConfirmed,
}: {
  meetingId: number
  data: DiscussionData
  editable: boolean
  onConfirmed: (agenda: AgendaItem[]) => void
}) {
  const { stats, candidates, agenda } = data
  const [edited, setEdited] = useState<Set<number> | null>(null)
  const [showAll, setShowAll] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const locked = new Set(agenda.filter((item) => item.result?.criterionChanged).map((item) => item.questionId))
  const selected = new Set([...(edited ?? agenda.map((item) => item.questionId)), ...locked])

  const toggle = (questionId: number, checked: boolean) => {
    if (locked.has(questionId)) {
      return
    }
    const next = new Set(selected)
    if (checked) {
      next.add(questionId)
    } else {
      next.delete(questionId)
    }
    setEdited(next)
  }

  const confirm = async () => {
    setConfirming(true)
    setError(null)
    try {
      // 서버는 안건을 범위 순서로 돌려주므로 보낼 때도 범위 순서로 맞춥니다.
      const agenda = await confirmAgenda(
        meetingId,
        stats.map((stat) => stat.questionId).filter((questionId) => selected.has(questionId)),
      )
      setEdited(null)
      onConfirmed(agenda)
    } catch (confirmError) {
      setError(toApiError(confirmError).message)
    } finally {
      setConfirming(false)
    }
  }

  const selection = editable ? { selected, locked, onToggle: toggle } : undefined
  return (
    <section className="flex flex-col gap-10">
      <div>
        <h2 className="text-xl font-extrabold">토론 후보</h2>
        <p className="mt-1 text-sm text-muted-foreground">
          {editable ? '체크한 문제로 안건을 확정해요. ' : ''}첫 풀이 인원이 참여자의 절반 이상이면서 2명 이상인 문제예요.
        </p>
        {candidates.length === 0 ? (
          <Empty
            title="토론 후보가 없어요"
            description={editable ? '범위 전체에서 안건을 고를 수 있어요.' : '구성원이 첫 풀이를 채점하면 후보가 생겨요.'}
          />
        ) : (
          <QuestionTable rows={candidates} showReasons selection={selection} />
        )}
      </div>
      <div>
        <div className="flex items-baseline justify-between gap-4">
          <h2 className="text-xl font-extrabold">범위 전체 첫 풀이 통계</h2>
          <Button variant="ghost" size="sm" onClick={() => setShowAll((open) => !open)}>
            {showAll ? '접기' : editable ? `범위 전체에서 고르기 (${stats.length}문제)` : `펼치기 (${stats.length}문제)`}
          </Button>
        </div>
        {showAll && <QuestionTable rows={stats} showOx selection={selection} />}
      </div>
      {editable && (
        <div className="flex flex-col items-end gap-2 border-t pt-4">
          <div className="flex items-center gap-3">
            <span className="text-sm font-bold text-muted-foreground tabular-nums">{selected.size}개 선택</span>
            <Button onClick={() => void confirm()} disabled={selected.size === 0 || confirming}>
              {confirming ? '확정하는 중...' : '안건 확정'}
            </Button>
          </div>
          {error && (
            <p role="alert" className="text-sm font-semibold text-wrong">
              {error}
            </p>
          )}
        </div>
      )}
    </section>
  )
}

interface Selection {
  selected: Set<number>
  locked: Set<number>
  onToggle: (questionId: number, checked: boolean) => void
}

function QuestionTable({
  rows,
  showReasons = false,
  showOx = false,
  selection,
}: {
  rows: (QuestionStat & { reasons?: CandidateReason[] })[]
  showReasons?: boolean
  showOx?: boolean
  selection?: Selection
}) {
  return (
    <Table className="mt-2 text-base">
      <TableHeader>
        <TableRow>
          {selection && <TableHead className="w-10" aria-label="안건 선택" />}
          <TableHead>문제</TableHead>
          <TableHead className="w-20 text-right">첫 풀이</TableHead>
          {showOx && <TableHead className="hidden w-20 text-right sm:table-cell">O / X</TableHead>}
          <TableHead className="w-20 text-right">정답률</TableHead>
          <TableHead className="hidden w-20 text-right sm:table-cell">확신 오답</TableHead>
          {showReasons && <TableHead className="w-28 text-right">사유</TableHead>}
        </TableRow>
      </TableHeader>
      <TableBody>
        {rows.map((row) => {
          const checkboxId = `select-${showOx ? 'all' : 'candidate'}-${row.questionId}`
          const locked = selection?.locked.has(row.questionId) ?? false
          return (
            <TableRow key={row.questionId} className="h-14">
              {selection && (
                <TableCell className="align-top">
                  <Checkbox
                    id={checkboxId}
                    checked={selection.selected.has(row.questionId)}
                    disabled={locked}
                    onCheckedChange={(checked) => selection.onToggle(row.questionId, checked === true)}
                    className="mt-1"
                  />
                </TableCell>
              )}
              <TableCell className="whitespace-normal">
                {selection ? (
                  <label htmlFor={checkboxId} className="font-semibold break-words">
                    {row.question}
                  </label>
                ) : (
                  <span className="font-semibold break-words">{row.question}</span>
                )}
                {locked && (
                  <p className="mt-1 text-sm text-muted-foreground">
                    O 기준을 바꾼 안건이라 뺄 수 없어요. 결과에서 처음 기준으로 되돌리면 뺄 수 있어요.
                  </p>
                )}
              </TableCell>
              <TableCell className="text-right tabular-nums">{row.firstAttempts}명</TableCell>
              {showOx && (
                <TableCell className="hidden text-right tabular-nums sm:table-cell">
                  {row.oCount} / {row.xCount}
                </TableCell>
              )}
              <TableCell className="text-right tabular-nums">{rateText(row.firstAttempts, row.correctRate)}</TableCell>
              <TableCell className="hidden text-right tabular-nums sm:table-cell">{row.confidentWrong}명</TableCell>
              {showReasons && (
                <TableCell className="text-right">
                  <Reasons reasons={row.reasons ?? []} />
                </TableCell>
              )}
            </TableRow>
          )
        })}
      </TableBody>
    </Table>
  )
}

function Reasons({ reasons }: { reasons: CandidateReason[] }) {
  return (
    <span className="inline-flex flex-wrap justify-end gap-x-2">
      {reasons.map((reason) => (
        <StatusText key={reason} tone={REASONS[reason].tone}>
          {REASONS[reason].label}
        </StatusText>
      ))}
    </span>
  )
}

/** 첫 풀이가 없으면 정답률이 0으로 오므로 0%와 구분해 "-"로 보여 줍니다. */
function rateText(firstAttempts: number, correctRate: number) {
  return firstAttempts === 0 ? '-' : `${Math.round(correctRate * 100)}%`
}
