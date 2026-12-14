import { useCallback } from 'react'
import { Link, useParams } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchFirstAnswers, fetchQuestion, type FirstAnswers } from '@/api/learning'
import { FirstAnswerList } from '@/components/FirstAnswerList'
import { PageHeader } from '@/components/PageHeader'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { useLoad } from '@/lib/useLoad'

/** 첫 답변 비교. 구성원의 첫 풀이를 이름 없이 보여 줍니다. */
export function FirstAnswersPage() {
  const { questionId } = useParams()
  return <Comparison key={questionId} questionId={Number(questionId)} />
}

async function loadComparison(questionId: number) {
  const [{ question }, firstAnswers] = await Promise.all([fetchQuestion(questionId), fetchFirstAnswers(questionId)])
  return { question, firstAnswers }
}

function Comparison({ questionId }: { questionId: number }) {
  const load = useCallback(() => loadComparison(questionId), [questionId])
  const { state, retry } = useLoad(load)

  return (
    <section className="mx-auto max-w-2xl">
      <PageHeader
        title="첫 답변 비교"
        action={
          <Button asChild variant="outline">
            <Link to="/">오늘의 학습</Link>
          </Button>
        }
      />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' &&
        (toApiError(state.error).code === 'OWN_GRADING_REQUIRED' ? (
          // 자기 첫 풀이를 채점하기 전이면 다시 시도해도 같으므로 풀이 화면으로 보냅니다.
          <Empty
            title={toApiError(state.error).message}
            action={
              <Button asChild>
                <Link to={`/questions/${questionId}`}>문제 풀러 가기</Link>
              </Button>
            }
          />
        ) : (
          <ErrorState error={state.error} onRetry={retry} />
        ))}
      {state.kind === 'loaded' && <Answers question={state.data.question} firstAnswers={state.data.firstAnswers} />}
    </section>
  )
}

function Answers({ question, firstAnswers }: { question: string; firstAnswers: FirstAnswers }) {
  return (
    <div className="flex flex-col gap-6 pt-8">
      <p className="text-lg font-bold break-words whitespace-pre-wrap">{question}</p>
      <FirstAnswerList firstAnswers={firstAnswers} />
    </div>
  )
}
