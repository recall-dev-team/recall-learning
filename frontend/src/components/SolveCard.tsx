import { useCallback, useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { Pencil } from 'lucide-react'
import { toApiError } from '@/api/errors'
import {
  fetchAttempt,
  fetchQuestion,
  fetchTodayLearning,
  gradeAttempt,
  submitAttempt,
  type Attempt,
  type Confidence,
  type Grade,
  type GradeResult,
} from '@/api/learning'
import { FirstAnswersDialog } from '@/components/FirstAnswersDialog'
import { AnswerReview, GradeButtons, GradeSummary } from '@/components/Grading'
import { QuestionBubble } from '@/components/QuestionBubble'
import { ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { useLoad } from '@/lib/useLoad'
import { cn } from '@/lib/utils'

/** 답안 최대 길이 (docs/DOMAIN_RULES.md "개인 학습"). */
const ANSWER_MAX_LENGTH = 1000

/** 카드에서 풀 문제. 채점 전 풀이가 있으면 답 쓰기를 건너뛰고 채점부터 합니다. */
export type SolveTarget =
  | { kind: 'attempt'; attemptId: number; questionId: number }
  /** `tag`가 있으면 `label` 앞에 구분선과 함께 붙입니다(예: 이월 | 문제집 이름). */
  | { kind: 'question'; questionId: number; label: string; tag?: string }

interface TodayCardProps {
  target: SolveTarget
  /** 오늘 이 화면에서 몇 번째 문제인지, 전체 몇 개인지. */
  position: number
  total: number
  /** 이 문제 뒤에 풀 문제가 더 있는지. */
  hasNext: boolean
  /** 채점이 끝났을 때(오늘 현황을 다시 불러오는 데 씁니다). */
  onGraded: () => void
  /** `다음 문제`를 눌렀을 때. 실패하면 던집니다. 성공하면 부모가 다른 문제로 이 카드를 바꿉니다. */
  onNext: () => Promise<void>
}

interface QuestionCardProps {
  questionId: number
  /** 답을 내 풀이가 저장됐을 때. 개별 풀이 화면은 이때 주소를 그 풀이로 바꿔, 새로고침하거나 돌아와도 같은 풀이를 보여 줍니다. */
  onAttemptSaved?: (attemptId: number) => void
}

type SolveCardProps = TodayCardProps | QuestionCardProps | { attemptId: number }

async function loadSavedAttempt(attemptId: number) {
  const attempt = await fetchAttempt(attemptId)
  const prompt = await fetchQuestion(attempt.questionId)
  return { ...prompt, attempt }
}

async function loadStart(questionId: number, attemptId?: number) {
  const [prompt, knownAttempt] = await Promise.all([
    fetchQuestion(questionId),
    attemptId === undefined ? null : fetchAttempt(attemptId),
  ])
  const attempt = knownAttempt ?? (prompt.unfinishedAttemptId === null ? null : await fetchAttempt(prompt.unfinishedAttemptId))
  return { ...prompt, attempt }
}

/** 홈과 개별 풀이에서 같은 카드로 답을 쓰고 채점합니다. 문제가 바뀌면 부모가 key를 바꿉니다. */
export function SolveCard(props: SolveCardProps) {
  const today = 'target' in props ? props : undefined
  const target = today?.target
  const fromAttempt = 'attemptId' in props
  const id = 'target' in props ? props.target.questionId : fromAttempt ? props.attemptId : props.questionId
  const pendingId = target?.kind === 'attempt' ? target.attemptId : undefined
  const load = useCallback(
    () => fromAttempt ? loadSavedAttempt(id) : loadStart(id, pendingId),
    [fromAttempt, id, pendingId],
  )
  const { state, retry } = useLoad(load)
  const heading = today ? '지금 풀 문제' : fromAttempt ? '제출한 풀이' : '문제'
  const typeLabel = state.kind === 'loaded' && (state.data.type === 'NEW' ? '새 학습' : '복습')
  const label = target ? (target.kind === 'attempt' ? '채점 전 풀이' : target.label) : typeLabel
  const cardRef = useRef<HTMLElement>(null)
  const onAttemptSaved = 'onAttemptSaved' in props ? props.onAttemptSaved : undefined

  /** 카드가 화면 위쪽에 오게 합니다. 키보드가 올라오거나 정답이 나와 카드가 길어져도 버튼이 가려지지 않게 하려는 것입니다. */
  const showCard = useCallback(() => {
    // 키보드가 올라오는 동안 브라우저도 스스로 스크롤하므로, 그것이 끝난 뒤에 맞춥니다.
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches
    window.setTimeout(() => cardRef.current?.scrollIntoView({ block: 'start', behavior: reduced ? 'instant' : 'smooth' }), 250)
  }, [])

  return (
    <section ref={cardRef} aria-label={heading} className={cn('learning-card scroll-mt-4 overflow-hidden', today && 'mb-3')}>
      <div className="flex flex-col gap-2.5 sm:gap-5">
        <header className="today-card-header -mx-4 -mt-4 gap-2 bg-brand-soft px-4 py-2 sm:-mx-6 sm:-mt-6 sm:gap-3 sm:px-6 sm:py-3">
          <span className="shrink-0 rounded-lg bg-primary px-2.5 py-1 text-[13px] font-bold text-primary-foreground sm:text-sm">
            {heading}
          </span>
          <p className="min-w-0 text-sm font-semibold break-words text-foreground sm:text-base">
            {target?.kind === 'question' && target.tag && (
              <>
                {target.tag}
                <span aria-hidden="true" className="mx-2 inline-block h-3 w-px bg-primary/30 align-[-1px]" />
              </>
            )}
            {label}
          </p>
          {today && (
            <p className="number-highlight ml-auto shrink-0 bg-card">
              {today.position} / {today.total}
            </p>
          )}
        </header>
        {state.kind === 'loading' && <Loading rows={2} />}
        {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
        {state.kind === 'loaded' && (
          <CardBody
            questionId={state.data.questionId}
            question={state.data.question}
            initialAttempt={state.data.attempt}
            onFocus={showCard}
            onSubmitted={(attemptId) => {
              showCard()
              onAttemptSaved?.(attemptId)
            }}
            today={today}
          />
        )}
      </div>
    </section>
  )
}

interface CardBodyProps {
  questionId: number
  question: string
  initialAttempt: Attempt | null
  /** 답 입력칸을 눌렀을 때. */
  onFocus: () => void
  /** 제출해 정답이 나왔을 때. 이미 낸 채점 전 풀이로 이어 갈 때도 부릅니다. */
  onSubmitted: (attemptId: number) => void
  today?: TodayCardProps
}

function CardBody({
  questionId,
  question,
  initialAttempt,
  onFocus,
  onSubmitted,
  today,
}: CardBodyProps) {
  const [attempt, setAttempt] = useState(initialAttempt)
  const [grade, setGrade] = useState<Grade | null>(null)
  const [answer, setAnswer] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  const handleSubmit = async (confidence: Confidence) => {
    // 키보드를 먼저 내려 두면, 정답이 나타나는 순간 카드 높이가 한꺼번에 바뀌지 않습니다.
    if (document.activeElement instanceof HTMLElement) {
      document.activeElement.blur()
    }
    setBusy(true)
    setError(null)
    try {
      const submitted = await submitAttempt(questionId, answer, confidence)
      setAttempt({
        attemptId: submitted.attemptId,
        questionId,
        answer,
        confidence,
        modelAnswer: submitted.modelAnswer,
        criterion: submitted.criterion,
        status: 'SUBMITTED',
        result: null,
      })
      onSubmitted(submitted.attemptId)
    } catch (caught) {
      const apiError = toApiError(caught)
      // 이미 낸 채점 전 풀이가 있으면 그 풀이의 채점으로 이어 갑니다.
      const openAttempt = apiError.details[0] as { attemptId?: number } | undefined
      if (apiError.code === 'ATTEMPT_IN_PROGRESS' && openAttempt?.attemptId !== undefined) {
        try {
          setAttempt(await fetchAttempt(openAttempt.attemptId))
          onSubmitted(openAttempt.attemptId)
        } catch (inner) {
          setError(toApiError(inner).message)
        }
      } else {
        setError(apiError.message)
      }
    } finally {
      setBusy(false)
    }
  }

  const handleGrade = async (current: Attempt, chosen: GradeResult) => {
    setBusy(true)
    setError(null)
    try {
      const graded = await gradeAttempt(current.attemptId, chosen)
      setGrade(graded)
      setAttempt({ ...current, status: 'GRADED', result: graded.result })
      today?.onGraded()
    } catch (caught) {
      const apiError = toApiError(caught)
      if (apiError.code === 'ALREADY_GRADED') {
        // 다른 곳에서 먼저 채점했으면 저장된 결과를 보여 줍니다.
        try {
          setAttempt(await fetchAttempt(current.attemptId))
          setNotice('이미 채점한 풀이라 저장된 결과를 보여 드려요.')
          today?.onGraded()
        } catch (inner) {
          setError(toApiError(inner).message)
        }
      } else {
        setError(apiError.message)
      }
    } finally {
      setBusy(false)
    }
  }

  const handleNext = async () => {
    setBusy(true)
    setError(null)
    try {
      await today?.onNext()
    } catch (caught) {
      setError(toApiError(caught).message)
      setBusy(false)
    }
  }

  return (
    <>
      <QuestionBubble>{question}</QuestionBubble>

      {attempt === null && (
        <AnswerForm
          answer={answer}
          onAnswer={setAnswer}
          onFocus={onFocus}
          busy={busy}
          onSubmit={(confidence) => void handleSubmit(confidence)}
        />
      )}

      {attempt !== null && <AnswerReview attempt={attempt} />}

      {attempt !== null && attempt.result === null && (
        <GradeButtons disabled={busy} onGrade={(result) => void handleGrade(attempt, result)} />
      )}

      {attempt !== null && attempt.result !== null && (
        <div className="flex flex-col gap-4 border-t pt-4">
          {notice && (
            <p role="status" className="text-sm font-bold text-muted-foreground">
              {notice}
            </p>
          )}
          <GradeSummary result={attempt.result} grade={grade} />
          {today ? (
            <div className="grid grid-cols-2 gap-3">
              <FirstAnswersDialog source="grading" questionId={questionId} question={question} />
              <Button size="lg" className="h-12 px-2 text-base whitespace-normal" disabled={busy} onClick={() => void handleNext()}>
                {today.hasNext ? '다음 문제' : '오늘 할 일 마치기'}
              </Button>
            </div>
          ) : (
            <NextActions questionId={questionId} question={question} />
          )}
        </div>
      )}

      {error && (
        <p role="alert" className="text-sm font-bold text-wrong">
          {error}
        </p>
      )}
    </>
  )
}

const CONFIDENCE_OPTIONS: { value: Confidence; label: string }[] = [
  { value: 'UNSURE', label: '애매해요' },
  { value: 'CONFIDENT', label: '확신해요' },
]

interface AnswerFormProps {
  answer: string
  onAnswer: (answer: string) => void
  onFocus: () => void
  busy: boolean
  onSubmit: (confidence: Confidence) => void
}

/** 답을 적고 확신도를 누르면 바로 제출합니다. */
function AnswerForm({ answer, onAnswer, onFocus, busy, onSubmit }: AnswerFormProps): ReactNode {
  return (
    <div className="flex flex-col gap-1.5 sm:gap-2">
      <Label htmlFor="answer" className="text-base font-bold">
        내 답 <Pencil aria-hidden="true" className="size-3.5 text-primary" />
      </Label>
      <Textarea
        id="answer"
        aria-describedby="answer-notice"
        placeholder="면접에서 말하듯이 적어 보세요"
        value={answer}
        onChange={(event) => onAnswer(event.target.value)}
        onFocus={onFocus}
        onClick={onFocus}
        maxLength={ANSWER_MAX_LENGTH}
        className="min-h-20 sm:min-h-40"
      />
      <div className="flex justify-between gap-3 text-[13px] leading-5 text-muted-foreground">
        <p id="answer-notice">
          답을 적고 확신도를 누르면 바로 제출돼요. 제출한 답은 스터디 안에서 이름 없이 공유될 수 있고, 제출한 뒤에는
          바꿀 수 없어요.
        </p>
        <span className="whitespace-nowrap tabular-nums">
          {answer.length}/{ANSWER_MAX_LENGTH}
        </span>
      </div>
      <div role="group" aria-label="확신도" className="mt-1 grid grid-cols-2 gap-3 sm:mt-2">
        {CONFIDENCE_OPTIONS.map((option) => (
          <Button
            key={option.value}
            variant="choice"
            size="lg"
            className={cn(
              'h-12',
              option.value === 'UNSURE'
                ? 'border-unsure-border bg-unsure-soft text-unsure hover:bg-unsure-hover active:bg-unsure-hover disabled:border-unsure-disabled-border disabled:bg-unsure-disabled-bg disabled:text-unsure-disabled'
                : 'hover:bg-confident-hover active:bg-confident-hover disabled:border-confident-disabled-border disabled:bg-confident-disabled-bg disabled:text-confident-disabled',
            )}
            disabled={busy || !answer.trim()}
            onClick={() => onSubmit(option.value)}
          >
            {option.label}
          </Button>
        ))}
      </div>
    </div>
  )
}

/** 방금 채점한 문제를 뺀 오늘의 학습 첫 항목. 순서는 오늘 화면과 같고, 남은 항목이 없으면 null입니다. */
async function loadNextPath(gradedQuestionId: number) {
  const { unfinishedAttempts, newLearning, carryOver, review } = await fetchTodayLearning()
  const unfinished = unfinishedAttempts.find((item) => item.questionId !== gradedQuestionId)
  if (unfinished) {
    return `/attempts/${unfinished.attemptId}`
  }
  const next = [...(newLearning?.items ?? []), ...carryOver.items, ...review.items].find(
    (item) => item.questionId !== gradedQuestionId,
  )
  return next ? `/questions/${next.questionId}` : null
}

/** 채점한 뒤 갈 곳. 다음 문제를 못 불러와도 나머지 버튼으로 이어 갈 수 있어 오류는 따로 보여 주지 않습니다. */
function NextActions({ questionId, question }: { questionId: number; question: string }) {
  const load = useCallback(() => loadNextPath(questionId), [questionId])
  const { state } = useLoad(load)
  const nextPath = state.kind === 'loaded' ? state.data : null

  return (
    <div className="grid grid-cols-2 gap-3">
      <FirstAnswersDialog source="grading" questionId={questionId} question={question} />
      {state.kind === 'loading' ? (
        <Button size="lg" className="h-12" disabled>불러오는 중...</Button>
      ) : (
        <Button asChild size="lg" className="h-12 px-2 text-base whitespace-normal">
          <Link to={nextPath ?? '/'}>{nextPath ? '다음 문제' : '오늘의 학습으로'}</Link>
        </Button>
      )}
      {nextPath && (
        <Button asChild size="lg" variant="outline" className="col-span-2">
          <Link to="/">오늘의 학습으로</Link>
        </Button>
      )}
    </div>
  )
}
