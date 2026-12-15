import { useCallback, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { toApiError } from '@/api/errors'
import {
  createMeeting,
  fetchCurrentMeeting,
  fetchMeetingProgress,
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
import {
  AlertDialog,
  AlertDialogAction,
  AlertDialogCancel,
  AlertDialogContent,
  AlertDialogDescription,
  AlertDialogFooter,
  AlertDialogHeader,
  AlertDialogTitle,
} from '@/components/ui/alert-dialog'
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
 * 범위는 문제집을 넣고 순서를 정한 뒤, 고를 문제 수만큼 그 순서대로 앞에서부터 고르고, 문제 목록에서 하나씩 빼거나 더합니다.
 * 고를 수 있는 문제는 아직 어느 범위에도 들지 않은 문제(`range-options`)이고, 수정할 때는 지금 범위의 문제도 더합니다.
 * 보내는 순서는 넣은 문제집 순서, 그 안에서는 문제집 안 순서입니다.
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
      <Link to="/study">모임으로</Link>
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
  /**
   * 학습이 시작되어 범위를 바꿀 수 없는지. 진행 현황에서 채점까지 끝낸 첫 풀이가 있는지로 미리 판단합니다.
   * 서버는 채점 전 제출까지 세므로, 제출만 있고 채점 전인 경우는 저장할 때 서버가 막습니다(LEARNING_STARTED).
   */
  rangeLocked: boolean
}

async function loadFormSource(studyId: number, mode: Mode): Promise<FormSource> {
  const meeting = await fetchCurrentMeeting(studyId)
  if (mode === 'create' && meeting) {
    return { meeting, problemSets: [], options: [], currentIds: [], details: [], rangeLocked: false }
  }
  if (mode === 'edit' && !meeting) {
    return { meeting: null, problemSets: [], options: [], currentIds: [], details: [], rangeLocked: false }
  }
  const problemSets = await fetchProblemSets(studyId)
  const [options, currentIds, details, progress] = await Promise.all([
    fetchRangeOptions(
      studyId,
      problemSets.map((problemSet) => problemSet.id),
    ),
    meeting ? fetchRangeQuestionIds(meeting.id) : Promise.resolve([]),
    meeting ? Promise.all(meeting.problemSets.map((problemSet) => fetchProblemSet(problemSet.id))) : Promise.resolve([]),
    meeting ? fetchMeetingProgress(meeting.id) : Promise.resolve(null),
  ])
  const rangeLocked = progress !== null && progress.members.some((member) => member.completed > 0)
  return { meeting, problemSets, options, currentIds, details, rangeLocked }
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
        description="범위는 문제집에서 골라요. 문제집을 먼저 올려 주세요."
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
  // 범위에 넣은 문제집과 그 순서. 보내는 범위 순서가 되고, 오늘의 학습에 새 문제가 나오는 순서이기도 합니다.
  // 수정할 때는 지금 범위에 나온 순서로 시작합니다.
  const [setOrder, setSetOrder] = useState(() => meeting?.problemSets.map((problemSet) => problemSet.id) ?? [])
  // 스터디장이 문제집 순서를 직접 바꿨는지. 바꿨을 때만 같은 문제라도 범위를 다시 보냅니다.
  const [orderTouched, setOrderTouched] = useState(false)
  // 고를 문제 수. 손대기 전(null)에는 넣은 문제집의 남은 문제 수(200개까지)를 기본값으로 따라갑니다.
  // 수정할 때는 지금 범위의 문제 수로 시작합니다.
  const [countDraft, setCountDraft] = useState<string | null>(() => (meeting ? String(source.currentIds.length) : null))
  // 적용 뒤 문제별로 넣거나 뺐는지. 그 상태에서 다시 적용하면 손으로 고른 것이 사라지므로 한 번 묻습니다.
  const [manuallyEdited, setManuallyEdited] = useState(false)
  const [confirmingApply, setConfirmingApply] = useState(false)
  const [applyCount, setApplyCount] = useState(0)
  // 고르기를 누른 결과 안내. 남은 문제가 모자랐을 때만 주의 색으로 보여 줍니다.
  const [applyNote, setApplyNote] = useState<{ text: string; short: boolean } | null>(null)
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
  const available = setOrder.reduce((sum, setId) => sum + poolOf(setId).length, 0)
  const countInput = countDraft ?? (setOrder.length > 0 ? String(Math.min(available, MAX_RANGE)) : '')
  const count = Math.trunc(Number(countInput))
  const countValid = countInput.trim() !== '' && Number.isFinite(count) && count > 0

  // 범위에 넣은 문제집(순서대로)과 아직 넣지 않은 문제집(원래 순서)을 따로 보여 줍니다.
  const included = new Set(setOrder)
  const byId = new Map(source.problemSets.map((problemSet) => [problemSet.id, problemSet]))
  const chosen = setOrder.map((setId) => byId.get(setId)).filter((problemSet) => problemSet !== undefined)
  const others = source.problemSets.filter((problemSet) => !included.has(problemSet.id))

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

  /** 문제집을 범위에 넣거나 뺍니다. 넣으면 맨 뒤에 붙고, 빼면 그 문제집에서 고른 문제도 뺍니다. */
  const toggleIncluded = (setId: number, include: boolean) => {
    setApplyNote(null)
    if (include) {
      setSetOrder((prev) => (prev.includes(setId) ? prev : [...prev, setId]))
      return
    }
    setExpanded((prev) => {
      const next = new Set(prev)
      next.delete(setId)
      return next
    })
    setSetOrder((prev) => prev.filter((id) => id !== setId))
    setSelected((prev) => {
      const next = new Set(prev)
      poolOf(setId).forEach((id) => next.delete(id))
      return next
    })
  }

  const move = (setId: number, step: -1 | 1) => {
    setSetOrder((prev) => {
      const from = prev.indexOf(setId)
      const to = from + step
      if (from < 0 || to < 0 || to >= prev.length) {
        return prev
      }
      const next = [...prev]
      ;[next[from], next[to]] = [next[to], next[from]]
      return next
    })
    setOrderTouched(true)
  }

  /** 넣은 문제집 순서대로 남은 문제를 앞에서부터 개수만큼 고릅니다. 고른 것은 통째로 바뀝니다. */
  const apply = () => {
    const picked: number[] = []
    for (const setId of setOrder) {
      for (const id of poolOf(setId)) {
        if (picked.length >= count) {
          break
        }
        picked.push(id)
      }
    }
    setSelected(new Set(picked))
    setManuallyEdited(false)
    setApplyCount((prev) => prev + 1)
    const short = picked.length < count
    setApplyNote({
      text: short
        ? `넣은 문제집에 남은 문제가 ${picked.length}개뿐이라 모두 골랐어요.`
        : `넣은 문제집 순서대로 앞에서부터 ${picked.length}문제를 골랐어요.`,
      short,
    })
  }

  const requestApply = () => {
    if (manuallyEdited) {
      setConfirmingApply(true)
    } else {
      apply()
    }
  }

  const toggleQuestion = (questionId: number, checked: boolean) => {
    setSelected((prev) => {
      const next = new Set(prev)
      if (checked) {
        next.add(questionId)
      } else {
        next.delete(questionId)
      }
      return next
    })
    setManuallyEdited(true)
    setApplyNote(null)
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
        await updateMeeting(meeting.id, changedFields(meeting, source.currentIds, { title, meetingDate, questionIds }, orderTouched))
      } else {
        await createMeeting(studyId, { title, meetingDate, questionIds })
      }
      navigate('/study')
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
        <Field
          id="meeting-date"
          label="모임 날짜"
          error={meetingDate === '' ? null : dateError}
          hint="모임 전날까지 남은 문제를 나눠 하루 학습량을 정해요."
        >
          <Input id="meeting-date" type="date" value={meetingDate} min={minDate} onChange={(event) => setMeetingDate(event.target.value)} />
        </Field>
      </div>

      {source.rangeLocked && meeting ? (
        <LockedRange meeting={meeting} currentIds={source.currentIds} details={source.details} />
      ) : (
        <section>
          <div className="flex flex-wrap items-baseline justify-between gap-x-4">
            <h2 className="text-xl font-extrabold">범위</h2>
            <p className="text-sm font-bold text-muted-foreground tabular-nums">
              고른 문제{' '}
              <span
                className={cn(
                  'font-extrabold',
                  total > MAX_RANGE ? 'text-wrong' : total > 0 ? 'text-primary' : 'text-foreground',
                )}
              >
                {total}
              </span>{' '}
              / {MAX_RANGE}
            </p>
          </div>
          <p className="mt-1 text-sm text-muted-foreground">
            아래 문제집 목록에서 범위에 넣을 문제집을 넣고 순서를 정한 뒤 고를 문제 수를 넣고 고르기를 누르면, 그 순서대로 남은 문제를 앞에서부터
            골라요. 펼친 목록에서 문제별로 빼거나 더할 수 있어요. 한 모임에 {MAX_RANGE}문제까지 넣을 수 있어요.
          </p>

          <div className="mt-5 rounded-xl border p-4">
            <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3">
              <h3 className="font-bold">범위에 넣은 문제집</h3>
              <div className="flex flex-wrap items-center gap-2">
                <Label htmlFor="range-count" className="mr-1">
                  고를 문제 수
                </Label>
                <Input
                  id="range-count"
                  type="number"
                  inputMode="numeric"
                  min={1}
                  max={MAX_RANGE}
                  value={countInput}
                  onChange={(event) => setCountDraft(event.target.value)}
                  onKeyDown={(event) => {
                    // 고를 문제 수 칸에서 Enter는 모임 저장이 아니라 적용으로 봅니다.
                    if (event.key === 'Enter') {
                      event.preventDefault()
                      if (countValid && setOrder.length > 0) {
                        requestApply()
                      }
                    }
                  }}
                  className="w-24 text-right tabular-nums"
                />
                <Button type="button" variant="outline" onClick={requestApply} disabled={!countValid || setOrder.length === 0}>
                  고르기
                </Button>
              </div>
            </div>
            {setOrder.length > 0 && <p className="mt-2 text-sm text-muted-foreground tabular-nums">넣은 문제집에 남은 문제 {available}개</p>}
            {/* 고르기를 누를 때마다 다시 그려 같은 문구여도 바뀐 것이 보이게 합니다. */}
            <p role="status" className="text-sm font-semibold">
              {applyNote && (
                <span key={applyCount} className={cn('mt-2 block duration-300 animate-in fade-in-0 slide-in-from-top-1', applyNote.short ? 'text-caution' : 'text-primary')}>
                  {applyNote.text}
                </span>
              )}
            </p>
            {chosen.length === 0 ? (
              <p className="mt-4 rounded-lg bg-muted/50 p-4 text-center text-sm text-muted-foreground">아래 문제집 목록에서 넣어 주세요.</p>
            ) : (
              <ul className="mt-3 divide-y border-t">
                {chosen.map((problemSet, position) => (
                  <ChosenRow
                    key={problemSet.id}
                    problemSet={problemSet}
                    pool={poolOf(problemSet.id)}
                    selected={selected}
                    position={position}
                    last={position === chosen.length - 1}
                    expanded={expanded.has(problemSet.id)}
                    detail={details.get(problemSet.id)}
                    onRemove={() => toggleIncluded(problemSet.id, false)}
                    onMove={(step) => move(problemSet.id, step)}
                    onToggleExpanded={() => toggleExpanded(problemSet.id)}
                    onToggleQuestion={toggleQuestion}
                    onRetryDetail={() => loadDetail(problemSet.id)}
                  />
                ))}
              </ul>
            )}
          </div>

          <h3 className="mt-6 font-bold">문제집 목록</h3>
          {others.length === 0 ? (
            <p className="mt-2 text-sm text-muted-foreground">모든 문제집을 범위에 넣었어요.</p>
          ) : (
            <ul className="mt-2 divide-y border-y">
              {others.map((problemSet) => (
                <OtherRow
                  key={problemSet.id}
                  problemSet={problemSet}
                  remaining={poolOf(problemSet.id).length}
                  onAdd={() => toggleIncluded(problemSet.id, true)}
                />
              ))}
            </ul>
          )}
        </section>
      )}

      <AlertDialog open={confirmingApply} onOpenChange={setConfirmingApply}>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>다시 앞에서부터 고를까요?</AlertDialogTitle>
            <AlertDialogDescription>
              문제별로 넣거나 뺀 것이 사라지고, 넣은 문제집 순서대로 남은 문제를 앞에서부터 {count}개 골라요.
            </AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>취소</AlertDialogCancel>
            <AlertDialogAction onClick={apply}>다시 고르기</AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>

      <div className="flex flex-col items-end gap-2">
        {(error || (total > 0 && rangeError)) && (
          <p role="alert" className="text-sm font-semibold text-wrong">
            {error ?? rangeError}
          </p>
        )}
        <div className="flex gap-2">
          <Button asChild variant="outline" size="lg">
            <Link to="/study">취소</Link>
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
 * 수정할 때는 바뀐 항목만 보냅니다. 범위는 고른 문제가 지금 범위와 같고 문제집 순서도 손대지 않았으면 보내지 않습니다.
 * 같은 문제를 다른 순서로 보내도 변경으로 보고, 학습이 시작된 뒤에는 거절되기 때문입니다(docs/DOMAIN_RULES.md "모임과 학습 범위").
 */
function changedFields(meeting: Meeting, currentIds: number[], input: MeetingInput, orderTouched: boolean): Partial<MeetingInput> {
  const changed: Partial<MeetingInput> = {}
  if (input.title !== meeting.title) {
    changed.title = input.title
  }
  if (input.meetingDate !== meeting.meetingDate) {
    changed.meetingDate = input.meetingDate
  }
  const current = new Set(currentIds)
  const sameRange = input.questionIds.length === current.size && input.questionIds.every((id) => current.has(id))
  const sameOrder = sameRange && input.questionIds.every((id, index) => id === currentIds[index])
  if (!sameRange || (orderTouched && !sameOrder)) {
    changed.questionIds = input.questionIds
  }
  return changed
}

/** 학습이 시작된 모임의 범위. 바꿀 수 없으므로 고르기 없이, 문제집을 펼쳐 범위에 든 문제만 볼 수 있게 합니다. */
function LockedRange({ meeting, currentIds, details }: { meeting: Meeting; currentIds: number[]; details: ProblemSetDetail[] }) {
  const [expanded, setExpanded] = useState<Set<number>>(() => new Set())
  const inRange = new Set(currentIds)
  const detailById = new Map(details.map((detail) => [detail.id, detail]))

  const toggle = (setId: number) =>
    setExpanded((prev) => {
      const next = new Set(prev)
      if (next.has(setId)) {
        next.delete(setId)
      } else {
        next.add(setId)
      }
      return next
    })

  return (
    <section>
      <div className="flex flex-wrap items-baseline justify-between gap-x-4">
        <h2 className="text-xl font-extrabold">범위</h2>
        <p className="text-sm font-bold text-muted-foreground tabular-nums">{meeting.totalQuestions}문제</p>
      </div>
      <p className="mt-2 rounded-lg bg-muted/50 p-4 text-sm text-muted-foreground">
        학습이 시작되어 범위는 바꿀 수 없어요. 제목과 날짜만 바꿀 수 있어요. 새 문제집은 다음 모임 범위에 넣어 주세요.
      </p>
      <ol className="mt-3 divide-y border-y">
        {meeting.problemSets.map((problemSet, index) => {
          const questions = [...(detailById.get(problemSet.id)?.questions ?? [])]
            .sort((x, y) => x.order - y.order)
            .filter((question) => inRange.has(question.id))
          const open = expanded.has(problemSet.id)
          return (
            <li key={problemSet.id} className="py-3">
              <div className="flex items-center gap-2">
                <span className="w-6 shrink-0 text-center font-bold text-muted-foreground tabular-nums">{index + 1}</span>
                <div className="min-w-0 flex-1">
                  <p className="leading-snug font-semibold">{problemSet.title}</p>
                  <p className="mt-1 text-sm text-muted-foreground tabular-nums">범위 문제 {problemSet.questionCount}</p>
                </div>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  className={TAP}
                  disabled={questions.length === 0}
                  onClick={() => toggle(problemSet.id)}
                  aria-expanded={open}
                >
                  {open ? '접기' : '펼치기'}
                </Button>
              </div>
              {open && (
                <ul className="mt-3 flex max-h-80 flex-col gap-1 overflow-auto rounded-lg bg-muted/50 p-3">
                  {questions.map((question) => (
                    <li key={question.id} className="py-1 leading-snug">
                      <span className="mr-2 font-semibold text-muted-foreground tabular-nums">{question.order}번</span>
                      {question.question}
                    </li>
                  ))}
                </ul>
              )}
            </li>
          )
        })}
      </ol>
    </section>
  )
}

interface FieldProps {
  id: string
  label: string
  error: string | null
  /** 입력 칸 아래 안내. 오류가 있으면 오류만 보여 줍니다. */
  hint?: string
  children: React.ReactNode
}

function Field({ id, label, error, hint, children }: FieldProps) {
  return (
    <div className="flex flex-col gap-2">
      <Label htmlFor={id}>{label}</Label>
      {children}
      {error ? <p className="text-sm text-wrong">{error}</p> : hint && <p className="text-sm text-muted-foreground">{hint}</p>}
    </div>
  )
}

interface ChosenRowProps {
  problemSet: ProblemSetSummary
  pool: number[]
  selected: Set<number>
  /** 범위에 넣은 문제집 안에서의 순서(0부터). */
  position: number
  last: boolean
  expanded: boolean
  detail: DetailLoad | undefined
  onRemove: () => void
  onMove: (step: -1 | 1) => void
  onToggleExpanded: () => void
  onToggleQuestion: (questionId: number, checked: boolean) => void
  onRetryDetail: () => void
}

/** 휴대폰에서 누르기 쉬운 크기(44px)로 키웁니다. PC에서는 작은 버튼 그대로입니다. */
const TAP = 'max-sm:h-11 max-sm:min-w-11 max-sm:text-base'

/** 범위에 넣은 문제집 한 줄. 순서를 바꾸고, 펼쳐서 문제별로 고르고, 범위에서 뺄 수 있습니다. */
function ChosenRow({
  problemSet,
  pool,
  selected,
  position,
  last,
  expanded,
  detail,
  onRemove,
  onMove,
  onToggleExpanded,
  onToggleQuestion,
  onRetryDetail,
}: ChosenRowProps) {
  const count = pool.filter((id) => selected.has(id)).length
  const empty = pool.length === 0

  return (
    <li className="py-3">
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
        <span className="w-6 shrink-0 text-center font-bold text-primary tabular-nums">{position + 1}</span>
        <div className="min-w-0 flex-1 max-sm:basis-[calc(100%-2rem)]">
          <p className="leading-snug font-semibold">{problemSet.title}</p>
          <p className="mt-1 text-sm text-muted-foreground tabular-nums">
            고른 문제 {count} / 남은 문제 {pool.length}
          </p>
        </div>
        {/* 좁은 화면에서는 버튼을 제목 아래 줄로 내려 제목이 잘리지 않게 합니다. */}
        <div className="flex shrink-0 max-sm:w-full max-sm:justify-end">
          <Button type="button" variant="ghost" size="sm" className={TAP} disabled={position === 0} onClick={() => onMove(-1)} aria-label={`${problemSet.title} 위로`}>
            ↑
          </Button>
          <Button type="button" variant="ghost" size="sm" className={TAP} disabled={last} onClick={() => onMove(1)} aria-label={`${problemSet.title} 아래로`}>
            ↓
          </Button>
          <Button type="button" variant="ghost" size="sm" className={TAP} disabled={empty} onClick={onToggleExpanded} aria-expanded={expanded}>
            {expanded ? '접기' : '펼치기'}
          </Button>
          <Button type="button" variant="ghost" size="sm" className={cn(TAP, 'text-muted-foreground')} onClick={onRemove}>
            빼기
          </Button>
        </div>
      </div>
      {expanded && !empty && (
        <QuestionList pool={pool} selected={selected} detail={detail} onToggle={onToggleQuestion} onRetry={onRetryDetail} />
      )}
    </li>
  )
}

/** 아직 범위에 넣지 않은 문제집 한 줄. 남은 문제가 없으면 넣을 수 없습니다. */
function OtherRow({ problemSet, remaining, onAdd }: { problemSet: ProblemSetSummary; remaining: number; onAdd: () => void }) {
  const empty = remaining === 0
  return (
    <li className={cn('flex items-center gap-3 py-3', empty && 'opacity-50')}>
      <div className="min-w-0 flex-1">
        <p className="leading-snug font-semibold">{problemSet.title}</p>
        <p className="mt-1 text-sm text-muted-foreground tabular-nums">
          {empty ? '남은 문제 없음' : `남은 문제 ${remaining}`} / 전체 {problemSet.questionCount}
        </p>
      </div>
      <Button type="button" variant="outline" size="sm" className={TAP} disabled={empty} onClick={onAdd}>
        넣기
      </Button>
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
