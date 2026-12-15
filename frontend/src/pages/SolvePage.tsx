import { useCallback, useState, type FormEvent } from 'react'
import { Navigate, useNavigate, useParams } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchQuestion, submitAttempt, type Confidence, type QuestionToSolve } from '@/api/learning'
import { PageHeader } from '@/components/PageHeader'
import { ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/textarea'
import { useLoad } from '@/lib/useLoad'

/** 답안 최대 길이 (docs/DOMAIN_RULES.md "개인 학습"). */
const ANSWER_MAX_LENGTH = 1000

/** 오른손 엄지가 닿기 쉽게 '확신해요'를 오른쪽에 둡니다. */
const CONFIDENCE_OPTIONS: { value: Confidence; label: string }[] = [
  { value: 'UNSURE', label: '애매해요' },
  { value: 'CONFIDENT', label: '확신해요' },
]

/** 풀이 화면: 문제를 보고 답과 확신도를 냅니다. 정답 확인과 채점은 AttemptPage에서 합니다. */
export function SolvePage() {
  const { questionId } = useParams()
  // 문제가 바뀌면 입력하던 답이 남지 않도록 새로 만듭니다.
  return <Solve key={questionId} questionId={Number(questionId)} />
}

function Solve({ questionId }: { questionId: number }) {
  const load = useCallback(() => fetchQuestion(questionId), [questionId])
  const { state, retry } = useLoad(load)

  if (state.kind === 'loaded' && state.data.unfinishedAttemptId !== null) {
    return <Navigate to={`/attempts/${state.data.unfinishedAttemptId}`} replace />
  }
  return (
    <section className="mx-auto max-w-2xl">
      <PageHeader
        eyebrow={state.kind === 'loaded' ? (state.data.type === 'NEW' ? '새 문제' : '복습') : undefined}
        title="문제 풀기"
      />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' && <AnswerForm question={state.data} />}
    </section>
  )
}

function AnswerForm({ question }: { question: QuestionToSolve }) {
  const navigate = useNavigate()
  const [answer, setAnswer] = useState('')
  const [confidence, setConfidence] = useState<Confidence | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault()
    if (!confidence) {
      return
    }
    setSubmitting(true)
    setError(null)
    try {
      const attempt = await submitAttempt(question.questionId, answer, confidence)
      navigate(`/attempts/${attempt.attemptId}`, { replace: true })
    } catch (caught) {
      const apiError = toApiError(caught)
      // 이미 낸 채점 전 풀이가 있으면 그 풀이의 채점으로 이어 갑니다.
      const openAttempt = apiError.details[0] as { attemptId?: number } | undefined
      if (apiError.code === 'ATTEMPT_IN_PROGRESS' && openAttempt?.attemptId !== undefined) {
        navigate(`/attempts/${openAttempt.attemptId}`, { replace: true })
        return
      }
      setError(apiError.message)
      setSubmitting(false)
    }
  }

  return (
    <form onSubmit={(event) => void handleSubmit(event)} className="flex flex-col gap-6 pt-8">
      <p className="text-lg font-bold break-words whitespace-pre-wrap">{question.question}</p>

      <div className="flex flex-col gap-2">
        <Label htmlFor="answer">내 답</Label>
        <Textarea
          id="answer"
          value={answer}
          onChange={(event) => setAnswer(event.target.value)}
          maxLength={ANSWER_MAX_LENGTH}
          className="min-h-40"
          aria-describedby="answer-notice"
        />
        <div className="flex justify-between gap-4 text-sm text-muted-foreground">
          <p id="answer-notice">제출한 답은 스터디 안에서 이름 없이 공유될 수 있어요. 제출한 뒤에는 바꿀 수 없어요.</p>
          <span className="whitespace-nowrap tabular-nums">
            {answer.length}/{ANSWER_MAX_LENGTH}
          </span>
        </div>
      </div>

      <fieldset>
        <legend className="mb-2 text-sm font-medium">확신도</legend>
        <div className="flex gap-2">
          {CONFIDENCE_OPTIONS.map((option) => (
            <label
              key={option.value}
              className="flex cursor-pointer items-center gap-2 rounded-lg border border-input px-4 py-2 font-bold has-checked:border-primary has-checked:bg-accent has-checked:text-accent-foreground"
            >
              <input
                type="radio"
                name="confidence"
                value={option.value}
                checked={confidence === option.value}
                onChange={() => setConfidence(option.value)}
                className="accent-primary"
              />
              {option.label}
            </label>
          ))}
        </div>
      </fieldset>

      {error && (
        <p role="alert" className="text-sm font-bold text-wrong">
          {error}
        </p>
      )}
      <Button type="submit" size="lg" disabled={submitting || !answer.trim() || !confidence}>
        {submitting ? '제출하는 중...' : '제출하고 정답 보기'}
      </Button>
    </form>
  )
}
