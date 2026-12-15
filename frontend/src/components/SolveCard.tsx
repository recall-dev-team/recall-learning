import { useCallback, useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { toApiError } from '@/api/errors'
import {
  fetchAttempt,
  fetchQuestion,
  gradeAttempt,
  submitAttempt,
  type Attempt,
  type Confidence,
  type Grade,
  type GradeResult,
} from '@/api/learning'
import { StatusText } from '@/components/StatusText'
import { ErrorState, Loading } from '@/components/StatusView'
import { TextBlock } from '@/components/TextBlock'
import { Button } from '@/components/ui/button'
import { Textarea } from '@/components/ui/textarea'
import { formatDay } from '@/lib/date'
import { useLoad } from '@/lib/useLoad'

/** 답안 최대 길이 (docs/DOMAIN_RULES.md "개인 학습"). */
const ANSWER_MAX_LENGTH = 1000

/** 카드에서 풀 문제. 채점 전 풀이가 있으면 답 쓰기를 건너뛰고 채점부터 합니다. */
export type SolveTarget =
  | { kind: 'attempt'; attemptId: number; questionId: number }
  | { kind: 'question'; questionId: number; label: string }

interface SolveCardProps {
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

async function loadStart(questionId: number, attemptId: number | null) {
  const [{ question, unfinishedAttemptId }, knownAttempt] = await Promise.all([
    fetchQuestion(questionId),
    attemptId === null ? null : fetchAttempt(attemptId),
  ])
  if (knownAttempt) {
    return { question, attempt: knownAttempt }
  }
  return { question, attempt: unfinishedAttemptId === null ? null : await fetchAttempt(unfinishedAttemptId) }
}

/**
 * 오늘의 학습 홈에서 문제를 바로 푸는 카드. 카드는 홈의 제자리에서 답 쓰기 → 채점 → 결과로 이어지고, 화면 전체를 덮지 않습니다.
 * 확신도를 누르면 바로 제출하고, 같은 카드에서 정답을 보고 O·X로 채점합니다.
 * 부모는 문제가 바뀔 때 `key`를 바꿔 카드를 새로 만들어야 합니다.
 */
export function SolveCard({ target, position, total, hasNext, onGraded, onNext }: SolveCardProps) {
  const attemptId = target.kind === 'attempt' ? target.attemptId : null
  const load = useCallback(() => loadStart(target.questionId, attemptId), [target.questionId, attemptId])
  const { state, retry } = useLoad(load)
  const cardRef = useRef<HTMLElement>(null)

  /** 카드가 화면 위쪽에 오게 합니다. 키보드가 올라오거나 정답이 나와 카드가 길어져도 버튼이 가려지지 않게 하려는 것입니다. */
  const showCard = useCallback(() => {
    // 키보드가 올라오는 동안 브라우저도 스스로 스크롤하므로, 그것이 끝난 뒤에 맞춥니다.
    window.setTimeout(() => cardRef.current?.scrollIntoView({ block: 'start', behavior: 'smooth' }), 250)
  }, [])

  return (
    <section ref={cardRef} aria-label="지금 풀 문제" className="scroll-mt-4 rounded-3xl border p-5 shadow-sm sm:p-7">
      <div className="flex flex-col gap-4">
        <div className="flex items-baseline justify-between gap-4">
          <p className="text-sm font-bold text-primary">{target.kind === 'attempt' ? '채점 전 풀이' : target.label}</p>
          <p className="text-sm font-bold text-muted-foreground tabular-nums">
            {position} / {total}
          </p>
        </div>
        {state.kind === 'loading' && <Loading rows={2} />}
        {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
        {state.kind === 'loaded' && (
          <CardBody
            questionId={target.questionId}
            question={state.data.question}
            initialAttempt={state.data.attempt}
            onFocus={showCard}
            onSubmitted={showCard}
            hasNext={hasNext}
            onGraded={onGraded}
            onNext={onNext}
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
  /** 제출해 정답이 나왔을 때. */
  onSubmitted: () => void
  hasNext: boolean
  onGraded: () => void
  onNext: () => Promise<void>
}

function CardBody({
  questionId,
  question,
  initialAttempt,
  onFocus,
  onSubmitted,
  hasNext,
  onGraded,
  onNext,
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
      onSubmitted()
    } catch (caught) {
      const apiError = toApiError(caught)
      // 이미 낸 채점 전 풀이가 있으면 그 풀이의 채점으로 이어 갑니다.
      const openAttempt = apiError.details[0] as { attemptId?: number } | undefined
      if (apiError.code === 'ATTEMPT_IN_PROGRESS' && openAttempt?.attemptId !== undefined) {
        try {
          setAttempt(await fetchAttempt(openAttempt.attemptId))
          onSubmitted()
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
      onGraded()
    } catch (caught) {
      const apiError = toApiError(caught)
      if (apiError.code === 'ALREADY_GRADED') {
        // 다른 곳에서 먼저 채점했으면 저장된 결과를 보여 줍니다.
        try {
          setAttempt(await fetchAttempt(current.attemptId))
          setNotice('이미 채점한 풀이라 저장된 결과를 보여 드려요.')
          onGraded()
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
      await onNext()
    } catch (caught) {
      setError(toApiError(caught).message)
      setBusy(false)
    }
  }

  return (
    <>
      <p className="text-xl font-extrabold break-words whitespace-pre-wrap">{question}</p>

      {attempt === null && (
        <AnswerForm
          answer={answer}
          onAnswer={setAnswer}
          onFocus={onFocus}
          busy={busy}
          onSubmit={(confidence) => void handleSubmit(confidence)}
        />
      )}

      {attempt !== null && (
        <>
          <TextBlock label={`내 답 · ${attempt.confidence === 'CONFIDENT' ? '확신' : '애매'}`}>{attempt.answer}</TextBlock>
          <TextBlock label="정답">{attempt.modelAnswer}</TextBlock>
          <TextBlock label="O 기준">{attempt.criterion}</TextBlock>
        </>
      )}

      {attempt !== null && attempt.result === null && (
        <div className="flex flex-col gap-3 border-t pt-4">
          <p className="font-bold">O 기준을 만족했나요? 채점은 한 번만 할 수 있어요.</p>
          <div className="grid grid-cols-2 gap-3">
            <Button
              variant="outline"
              size="lg"
              className="h-14 text-base text-wrong"
              disabled={busy}
              onClick={() => void handleGrade(attempt, 'X')}
            >
              X 틀렸어요
            </Button>
            <Button
              variant="outline"
              size="lg"
              className="h-14 text-base text-correct"
              disabled={busy}
              onClick={() => void handleGrade(attempt, 'O')}
            >
              O 맞았어요
            </Button>
          </div>
        </div>
      )}

      {attempt !== null && attempt.result !== null && (
        <div className="flex flex-col gap-4 border-t pt-4">
          {notice && (
            <p role="status" className="text-sm font-bold text-muted-foreground">
              {notice}
            </p>
          )}
          <div role="status" className="flex flex-wrap items-center gap-x-4 gap-y-1">
            <StatusText tone={attempt.result === 'O' ? 'correct' : 'wrong'}>
              {attempt.result === 'O' ? 'O 맞았어요' : 'X 틀렸어요'}
            </StatusText>
            {grade && <p className="font-bold text-review">다음 복습: {formatDay(grade.nextReviewDate)}</p>}
          </div>
          <div className="flex flex-col gap-2 sm:flex-row">
            <Button size="lg" className="h-14 w-full text-base sm:h-auto sm:w-auto sm:text-sm" disabled={busy} onClick={() => void handleNext()}>
              {hasNext ? '다음 문제' : '오늘 할 일 마치기'}
            </Button>
            <Button asChild size="lg" variant="outline" className="h-14 w-full text-base sm:h-auto sm:w-auto sm:text-sm">
              <Link to={`/questions/${questionId}/first-answers`}>첫 답변 비교</Link>
            </Button>
          </div>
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
    <div className="flex flex-col gap-3">
      <Textarea
        aria-label="내 답"
        aria-describedby="answer-notice"
        placeholder="면접에서 말하듯이 적어 보세요"
        value={answer}
        onChange={(event) => onAnswer(event.target.value)}
        onFocus={onFocus}
        onClick={onFocus}
        maxLength={ANSWER_MAX_LENGTH}
        className="min-h-28"
      />
      <div className="flex justify-between gap-4 text-sm text-muted-foreground">
        <p id="answer-notice">
          답을 적고 확신도를 누르면 바로 제출돼요. 제출한 답은 스터디 안에서 이름 없이 공유될 수 있고, 제출한 뒤에는
          바꿀 수 없어요.
        </p>
        <span className="whitespace-nowrap tabular-nums">
          {answer.length}/{ANSWER_MAX_LENGTH}
        </span>
      </div>
      <div role="group" aria-label="확신도" className="grid grid-cols-2 gap-3">
        {CONFIDENCE_OPTIONS.map((option) => (
          <Button
            key={option.value}
            variant="outline"
            size="lg"
            className="h-14 text-base text-primary"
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
