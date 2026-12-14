import { useCallback, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { toApiError } from '@/api/errors'
import {
  createMeeting,
  fetchCurrentMeeting,
  fetchRangeOptions,
  fetchRangeQuestionIds,
  updateMeeting,
  type Meeting,
  type MeetingInput,
  type RangeOption,
} from '@/api/meetings'
import { fetchProblemSet, fetchProblemSets, type ProblemSetDetail, type ProblemSetSummary } from '@/api/problemSets'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useLoad } from '@/lib/useLoad'
import { cn } from '@/lib/utils'

/** 범위 문제 수 제한(docs/DOMAIN_RULES.md "모임과 학습 범위"). 서버도 같은 검사를 합니다. */
const MAX_RANGE = 200
const TITLE_MAX = 100

type Mode = 'create' | 'edit'

/**
 * 모임 만들기(`/meeting/new`)와 수정(`/meeting/edit`). 스터디장만 양식을 봅니다.
 *
 * 범위는 문제집마다 개수를 넣으면 고를 수 있는 문제의 앞에서부터 그만큼 체크하고, 문제 목록에서 하나씩 빼거나 더합니다.
 * 고를 수 있는 문제는 아직 어느 범위에도 들지 않은 문제(`range-options`)이고, 수정할 때는 지금 범위의 문제도 더합니다.
 * 보내는 순서는 고른 문제집 순서, 그 안에서는 문제집 안 순서입니다.
 */
export function MeetingFormPage({ mode }: { mode: Mode }) {
  const { me } = useAuth()
  const title = mode === 'create' ? '모임 만들기' : '모임 수정'

  if (!me?.study) {
    return (
      <section>
        <PageHeader title={title} />
        <Empty title="아직 스터디가 없어요" description="스터디를 만들거나 초대 코드로 가입하면 모임을 볼 수 있어요." />
      </section>
    )
  }
  if (me.study.role !== 'LEADER') {
    return (
      <section>
        <PageHeader eyebrow={me.study.name} title={title} />
        <Empty title="스터디장만 모임을 만들거나 바꿀 수 있어요" action={<BackToMeeting />} />
      </section>
    )
  }
  return <MeetingFormLoader key={mode} mode={mode} studyId={me.study.id} studyName={me.study.name} title={title} />
}

function BackToMeeting() {
  return (
    <Button asChild variant="outline">
      <Link to="/meeting">모임으로</Link>
    </Button>
  )
}

interface FormSource {
  /** 수정할 모임. 만들 때는 지금 진행 중인 모임(있으면 만들 수 없음)입니다. */
  meeting: Meeting | null
  problemSets: ProblemSetSummary[]
  options: RangeOption[]
  /** 수정할 모임의 지금 범위 문제 id. */
  currentIds: number[]
  /** 지금 범위에 든 문제집의 상세. 지금 범위 문제를 문제집 안 순서로 놓으려고 미리 읽습니다. */
  details: ProblemSetDetail[]
}

async function loadFormSource(studyId: number, mode: Mode): Promise<FormSource> {
  const meeting = await fetchCurrentMeeting(studyId)
  if (mode === 'create' && meeting) {
    return { meeting, problemSets: [], options: [], currentIds: [], details: [] }
  }
  if (mode === 'edit' && !meeting) {
    return { meeting: null, problemSets: [], options: [], currentIds: [], details: [] }
  }
  const problemSets = await fetchProblemSets(studyId)
  const [options, currentIds, details] = await Promise.all([
    fetchRangeOptions(
      studyId,
      problemSets.map((problemSet) => problemSet.id),
    ),
    meeting ? fetchRangeQuestionIds(meeting.id) : Promise.resolve([]),
    meeting ? Promise.all(meeting.problemSets.map((problemSet) => fetchProblemSet(problemSet.id))) : Promise.resolve([]),
  ])
  return { meeting, problemSets, options, currentIds, details }
}

function MeetingFormLoader({ mode, studyId, studyName, title }: { mode: Mode; studyId: number; studyName: string; title: string }) {
  const load = useCallback(() => loadFormSource(studyId, mode), [studyId, mode])
  const { state, retry } = useLoad(load)

  return (
    <section>
      <PageHeader eyebrow={studyName} title={title} />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' && <FormBody mode={mode} studyId={studyId} source={state.data} />}
    </section>
  )
}

function FormBody({ mode, studyId, source }: { mode: Mode; studyId: number; source: FormSource }) {
  if (mode === 'create' && source.meeting) {
    return (
      <Empty
        title="이미 진행 중인 모임이 있어요"
        description="스터디마다 진행 중인 모임은 하나예요. 지금 모임을 수정하거나 완료한 뒤에 만들어 주세요."
        action={<BackToMeeting />}
      />
    )
  }
  if (mode === 'edit' && !source.meeting) {
    return <Empty title="진행 중인 모임이 없어요" action={<BackToMeeting />} />
  }
  if (source.problemSets.length === 0) {
    return (
      <Empty
        title="아직 올린 문제집이 없어요"
        description="범위는 문제집에서 고릅니다. 문제집을 먼저 올려 주세요."
        action={
          <Button asChild>
            <Link to="/problem-sets/new">문제집 올리기</Link>
          </Button>
        }
      />
    )
  }
  return <MeetingForm studyId={studyId} source={source} />
}

/** 문제집 하나에서 고를 수 있는 문제 id(문제집 안 순서). */
function buildPools(source: FormSource): Map<number, number[]> {
  const current = new Set(source.currentIds)
  const pools = new Map<number, number[]>()
  for (const option of source.options) {
    pools.set(option.problemSetId, option.remainingQuestionIds)
  }
  // 지금 범위가 든 문제집은 남은 문제와 지금 범위 문제를 문제집 안 순서로 합칩니다.
  for (const detail of source.details) {
    const remaining = new Set(pools.get(detail.id) ?? [])
    pools.set(
      detail.id,
      [...detail.questions]
        .sort((a, b) => a.order - b.order)
        .map((question) => question.id)
        .filter((id) => remaining.has(id) || current.has(id)),
    )
  }
  return pools
}

type DetailLoad = { kind: 'loading' } | { kind: 'error'; error: unknown } | { kind: 'loaded'; detail: ProblemSetDetail }

function todayInSeoul() {
  // en-CA 형식이 YYYY-MM-DD라 날짜 입력칸 값과 같습니다.
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date())
}

function MeetingForm({ studyId, source }: { studyId: number; source: FormSource }) {
  const navigate = useNavigate()
  const { meeting } = source
  const [pools] = useState(() => buildPools(source))
  const [title, setTitle] = useState(meeting?.title ?? '')
  const [meetingDate, setMeetingDate] = useState(meeting?.meetingDate ?? '')
  const [selected, setSelected] = useState(() => new Set(source.currentIds))
  // 고른 문제집 순서. 보내는 범위 순서가 됩니다. 수정할 때는 지금 범위에 나온 순서로 시작합니다.
  const [setOrder, setSetOrder] = useState(() => meeting?.problemSets.map((problemSet) => problemSet.id) ?? [])
  // 수정할 때는 지금 범위가 든 문제집을 펼쳐 둡니다. 그 문제집의 상세는 이미 읽었습니다.
  const [expanded, setExpanded] = useState(() => new Set(source.details.map((detail) => detail.id)))
  const [details, setDetails] = useState<Map<number, DetailLoad>>(
    () => new Map(source.details.map((detail) => [detail.id, { kind: 'loaded', detail }])),
  )
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const today = todayInSeoul()
  // 날짜가 지난 모임도 완료 전이면 제목을 바꿀 수 있어야 하므로, 원래 날짜가 오늘보다 앞이면 그 날짜까지 허용합니다.
  const minDate = meeting && meeting.meetingDate < today ? meeting.meetingDate : today
  const total = selected.size

  const poolOf = (setId: number) => pools.get(setId) ?? []
  const selectedIn = (setId: number) => poolOf(setId).filter((id) => selected.has(id))

  const loadDetail = (setId: number) => {
    setDetails((prev) => new Map(prev).set(setId, { kind: 'loading' }))
    fetchProblemSet(setId).then(
      (detail) => setDetails((prev) => new Map(prev).set(setId, { kind: 'loaded', detail })),
      (loadError: unknown) => setDetails((prev) => new Map(prev).set(setId, { kind: 'error', error: loadError })),
    )
  }

  const expand = (setId: number) => {
    setExpanded((prev) => new Set(prev).add(setId))
    if (!details.has(setId)) {
      loadDetail(setId)
    }
  }

  const toggleExpanded = (setId: number) => {
    if (expanded.has(setId)) {
      setExpanded((prev) => {
        const next = new Set(prev)
        next.delete(setId)
        return next
      })
    } else {
      expand(setId)
    }
  }

  /** 문제집의 고른 문제를 바꾸고, 고른 문제집 순서를 맞춥니다. */
  const replaceSelection = (setId: number, ids: number[]) => {
    const pool = poolOf(setId)
    setSelected((prev) => {
      const next = new Set(prev)
      pool.forEach((id) => next.delete(id))
      ids.forEach((id) => next.add(id))
      return next
    })
    setSetOrder((prev) => {
      const without = prev.filter((id) => id !== setId)
      if (ids.length === 0) {
        return without
      }
      return prev.includes(setId) ? prev : [...without, setId]
    })
  }

  const changeCount = (setId: number, raw: string) => {
    const pool = poolOf(setId)
    const count = Math.min(Math.max(Math.trunc(Number(raw)) || 0, 0), pool.length)
    replaceSelection(setId, pool.slice(0, count))
    if (count > 0) {
      expand(setId)
    }
  }

  const toggleQuestion = (setId: number, questionId: number, checked: boolean) => {
    const current = selectedIn(setId)
    replaceSelection(setId, checked ? [...current, questionId] : current.filter((id) => id !== questionId))
  }

  const titleError = title.trim() === '' ? '제목을 입력해 주세요.' : null
  const dateError = meetingDate === '' ? '모임 날짜를 골라 주세요.' : meetingDate < minDate ? '모임 날짜는 오늘이거나 그 뒤여야 해요.' : null
  const rangeError =
    total === 0 ? '범위에 넣을 문제를 하나 이상 골라 주세요.' : total > MAX_RANGE ? `범위는 ${MAX_RANGE}개까지 고를 수 있어요.` : null
  const invalid = titleError !== null || dateError !== null || rangeError !== null

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (invalid) {
      return
    }
    const questionIds = setOrder.flatMap((setId) => selectedIn(setId))
    setSaving(true)
    setError(null)
    try {
      if (meeting) {
        await updateMeeting(meeting.id, changedFields(meeting, source.currentIds, { title, meetingDate, questionIds }))
      } else {
        await createMeeting(studyId, { title, meetingDate, questionIds })
      }
      navigate('/meeting')
    } catch (saveError) {
      setError(toApiError(saveError).message)
      setSaving(false)
    }
  }

  return (
    <form onSubmit={submit} className="flex flex-col gap-8 pt-8" noValidate>
      <div className="grid gap-5 sm:grid-cols-[minmax(0,1fr)_12rem]">
        <Field id="meeting-title" label="제목" error={title === '' && !meeting ? null : titleError}>
          <Input
            id="meeting-title"
            value={title}
            maxLength={TITLE_MAX}
            placeholder="예: 12/16 운영체제 모임"
            onChange={(event) => setTitle(event.target.value)}
          />
        </Field>
        <Field id="meeting-date" label="모임 날짜" error={meetingDate === '' ? null : dateError}>
          <Input id="meeting-date" type="date" value={meetingDate} min={minDate} onChange={(event) => setMeetingDate(event.target.value)} />
        </Field>
      </div>

      <section>
        <div className="flex flex-wrap items-baseline justify-between gap-x-4">
          <h2 className="text-xl font-extrabold">범위</h2>
          <p className={cn('text-sm font-bold tabular-nums', total > MAX_RANGE ? 'text-wrong' : 'text-muted-foreground')}>
            {total} / {MAX_RANGE}문제
          </p>
        </div>
        <p className="mt-1 text-sm text-muted-foreground">
          개수를 넣으면 남은 문제 앞에서부터 고르고, 펼친 목록에서 문제별로 빼거나 더할 수 있어요.
        </p>
        <ul className="mt-3 divide-y border-y">
          {source.problemSets.map((problemSet) => (
            <RangeRow
              key={problemSet.id}
              problemSet={problemSet}
              pool={poolOf(problemSet.id)}
              selected={selected}
              expanded={expanded.has(problemSet.id)}
              detail={details.get(problemSet.id)}
              onCount={(raw) => changeCount(problemSet.id, raw)}
              onToggleExpanded={() => toggleExpanded(problemSet.id)}
              onToggleQuestion={(questionId, checked) => toggleQuestion(problemSet.id, questionId, checked)}
              onRetryDetail={() => loadDetail(problemSet.id)}
            />
          ))}
        </ul>
      </section>

      <div className="flex flex-col items-end gap-2">
        {(error || (total > 0 && rangeError)) && (
          <p role="alert" className="text-sm font-semibold text-wrong">
            {error ?? rangeError}
          </p>
        )}
        <div className="flex gap-2">
          <Button asChild variant="outline" size="lg">
            <Link to="/meeting">취소</Link>
          </Button>
          <Button type="submit" size="lg" disabled={invalid || saving}>
            {saving ? '저장하는 중...' : meeting ? '저장' : '만들기'}
          </Button>
        </div>
      </div>
    </form>
  )
}

/**
 * 수정할 때는 바뀐 항목만 보냅니다. 범위는 고른 문제가 지금 범위와 같으면 보내지 않습니다.
 * 같은 문제를 다른 순서로 보내도 변경으로 보고, 학습이 시작된 뒤에는 거절되기 때문입니다(docs/DOMAIN_RULES.md "모임과 학습 범위").
 */
function changedFields(meeting: Meeting, currentIds: number[], input: MeetingInput): Partial<MeetingInput> {
  const changed: Partial<MeetingInput> = {}
  if (input.title !== meeting.title) {
    changed.title = input.title
  }
  if (input.meetingDate !== meeting.meetingDate) {
    changed.meetingDate = input.meetingDate
  }
  const current = new Set(currentIds)
  const sameRange = input.questionIds.length === current.size && input.questionIds.every((id) => current.has(id))
  if (!sameRange) {
    changed.questionIds = input.questionIds
  }
  return changed
}

function Field({ id, label, error, children }: { id: string; label: string; error: string | null; children: React.ReactNode }) {
  return (
    <div className="flex flex-col gap-2">
      <Label htmlFor={id}>{label}</Label>
      {children}
      {error && <p className="text-sm text-wrong">{error}</p>}
    </div>
  )
}

interface RangeRowProps {
  problemSet: ProblemSetSummary
  pool: number[]
  selected: Set<number>
  expanded: boolean
  detail: DetailLoad | undefined
  onCount: (raw: string) => void
  onToggleExpanded: () => void
  onToggleQuestion: (questionId: number, checked: boolean) => void
  onRetryDetail: () => void
}

function RangeRow({ problemSet, pool, selected, expanded, detail, onCount, onToggleExpanded, onToggleQuestion, onRetryDetail }: RangeRowProps) {
  const count = pool.filter((id) => selected.has(id)).length
  const empty = pool.length === 0
  const inputId = `range-count-${problemSet.id}`

  return (
    <li className={cn('py-3', empty && 'opacity-50')}>
      <div className="flex items-center gap-3">
        <div className="min-w-0 flex-1">
          <Label htmlFor={inputId} className="block leading-snug font-semibold">
            {problemSet.title}
          </Label>
          <p className="mt-1 text-sm text-muted-foreground tabular-nums">
            고를 수 있는 문제 {pool.length} / 전체 {problemSet.questionCount}
          </p>
        </div>
        <Input
          id={inputId}
          type="number"
          inputMode="numeric"
          min={0}
          max={pool.length}
          value={count}
          disabled={empty}
          onChange={(event) => onCount(event.target.value)}
          className="w-20 text-right tabular-nums"
          aria-label={`${problemSet.title} 고른 문제 수`}
        />
        <Button type="button" variant="ghost" size="sm" disabled={empty} onClick={onToggleExpanded} aria-expanded={expanded}>
          {expanded ? '접기' : '펼치기'}
        </Button>
      </div>
      {expanded && !empty && (
        <QuestionList pool={pool} selected={selected} detail={detail} onToggle={onToggleQuestion} onRetry={onRetryDetail} />
      )}
    </li>
  )
}

function QuestionList({
  pool,
  selected,
  detail,
  onToggle,
  onRetry,
}: {
  pool: number[]
  selected: Set<number>
  detail: DetailLoad | undefined
  onToggle: (questionId: number, checked: boolean) => void
  onRetry: () => void
}) {
  if (!detail || detail.kind === 'loading') {
    return <Loading rows={2} />
  }
  if (detail.kind === 'error') {
    return <ErrorState error={detail.error} onRetry={onRetry} />
  }
  const inPool = new Set(pool)
  const questions = [...detail.detail.questions].sort((a, b) => a.order - b.order).filter((question) => inPool.has(question.id))
  return (
    <ul className="mt-3 flex max-h-80 flex-col gap-1 overflow-auto rounded-lg bg-muted/50 p-3">
      {questions.map((question) => {
        const id = `range-question-${question.id}`
        return (
          <li key={question.id} className="flex items-start gap-3 py-1">
            <Checkbox
              id={id}
              checked={selected.has(question.id)}
              onCheckedChange={(checked) => onToggle(question.id, checked === true)}
              className="mt-0.5"
            />
            <Label htmlFor={id} className="block leading-snug font-normal">
              <span className="mr-2 font-semibold text-muted-foreground tabular-nums">{question.order}번</span>
              {question.question}
            </Label>
          </li>
        )
      })}
    </ul>
  )
}
