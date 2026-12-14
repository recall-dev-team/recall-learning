import { useCallback, useState } from 'react'
import { Link, useParams } from 'react-router'
import { toApiError } from '@/api/errors'
import {
  fetchAttempt,
  fetchQuestion,
  fetchTodayLearning,
  gradeAttempt,
  type Attempt,
  type Grade,
  type GradeResult,
} from '@/api/learning'
import { PageHeader } from '@/components/PageHeader'
import { StatusText } from '@/components/StatusText'
import { ErrorState, Loading } from '@/components/StatusView'
import { TextBlock } from '@/components/TextBlock'
import { Button } from '@/components/ui/button'
import { formatDay } from '@/lib/date'
import { useLoad } from '@/lib/useLoad'

/** 채점 화면: 낸 답과 정답·O 기준을 보고 O·X를 고릅니다. 채점 전 풀이를 이어서 할 때도 이 화면입니다. */
export function AttemptPage() {
  const { attemptId } = useParams()
  return <AttemptView key={attemptId} attemptId={Number(attemptId)} />
}

async function loadAttempt(attemptId: number) {
  const attempt = await fetchAttempt(attemptId)
  const { question } = await fetchQuestion(attempt.questionId)
  return { attempt, question }
}

function AttemptView({ attemptId }: { attemptId: number }) {
  const load = useCallback(() => loadAttempt(attemptId), [attemptId])
  const { state, retry } = useLoad(load)
  const [alreadyGraded, setAlreadyGraded] = useState(false)
  const reloadGraded = () => {
    setAlreadyGraded(true)
    retry()
  }

  return (
    <section className="mx-auto max-w-2xl">
      <PageHeader title="채점" />
      {alreadyGraded && (
        <p role="status" className="pt-6 text-sm font-bold text-muted-foreground">
          이미 채점한 풀이라 저장된 결과를 보여 드려요.
        </p>
      )}
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' && (
        <Grading attempt={state.data.attempt} question={state.data.question} onStale={reloadGraded} />
      )}
    </section>
  )
}

interface GradingProps {
  attempt: Attempt
  question: string
  /** 다른 곳에서 먼저 채점해 화면이 낡았을 때 다시 불러옵니다. */
  onStale: () => void
}

function Grading({ attempt, question, onStale }: GradingProps) {
  const [grade, setGrade] = useState<Grade | null>(null)
  const [grading, setGrading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const result = grade?.result ?? attempt.result

  const handleGrade = async (chosen: GradeResult) => {
    setGrading(true)
    setError(null)
    try {
      setGrade(await gradeAttempt(attempt.attemptId, chosen))
    } catch (caught) {
      const apiError = toApiError(caught)
      if (apiError.code === 'ALREADY_GRADED') {
        onStale()
        return
      }
      setError(apiError.message)
      setGrading(false)
    }
  }

  return (
    <div className="flex flex-col gap-6 pt-8">
      <p className="text-lg font-bold break-words whitespace-pre-wrap">{question}</p>
      <TextBlock label={`내 답 · ${attempt.confidence === 'CONFIDENT' ? '확신' : '애매'}`}>{attempt.answer}</TextBlock>
      <TextBlock label="정답">{attempt.modelAnswer}</TextBlock>
      <TextBlock label="O 기준">{attempt.criterion}</TextBlock>

      {result === null ? (
        <div className="flex flex-col gap-3 border-t pt-6">
          <p className="font-bold">O 기준을 만족했나요? 채점은 한 번만 할 수 있어요.</p>
          <div className="grid grid-cols-2 gap-3">
            <Button variant="outline" size="lg" className="text-correct" disabled={grading} onClick={() => void handleGrade('O')}>
              O 맞았어요
            </Button>
            <Button variant="outline" size="lg" className="text-wrong" disabled={grading} onClick={() => void handleGrade('X')}>
              X 틀렸어요
            </Button>
          </div>
          {error && (
            <p role="alert" className="text-sm font-bold text-wrong">
              {error}
            </p>
          )}
        </div>
      ) : (
        <div className="flex flex-col gap-4 border-t pt-6">
          <div role="status" className="flex flex-wrap items-center gap-x-4 gap-y-1">
            <StatusText tone={result === 'O' ? 'correct' : 'wrong'}>
              {result === 'O' ? 'O 맞았어요' : 'X 틀렸어요'}
            </StatusText>
            {grade && <p className="font-bold text-review">다음 복습: {formatDay(grade.nextReviewDate)}</p>}
          </div>
          <NextActions questionId={attempt.questionId} />
        </div>
      )}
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
function NextActions({ questionId }: { questionId: number }) {
  const load = useCallback(() => loadNextPath(questionId), [questionId])
  const { state } = useLoad(load)
  const nextPath = state.kind === 'loaded' ? state.data : null

  return (
    <div className="flex flex-wrap gap-2">
      {nextPath && (
        <Button asChild size="lg">
          <Link to={nextPath}>다음 문제</Link>
        </Button>
      )}
      <Button asChild size="lg" variant={nextPath ? 'outline' : 'default'}>
        <Link to="/">오늘의 학습으로</Link>
      </Button>
      <Button asChild size="lg" variant="outline">
        <Link to={`/questions/${questionId}/first-answers`}>첫 답변 비교</Link>
      </Button>
    </div>
  )
}
