import { useCallback } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchFirstAnswers, fetchQuestion, type FirstAnswers } from '@/api/learning'
import { PageHeader } from '@/components/PageHeader'
import { StatusText } from '@/components/StatusText'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { TextBlock } from '@/components/TextBlock'
import { Badge } from '@/components/ui/badge'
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
  const fromDiscussion = (useLocation().state as { from?: string } | null)?.from === 'discussion'

  return (
    <section className="mx-auto max-w-2xl">
      <PageHeader
        title="첫 답변 비교"
        action={
          <Button asChild variant="outline">
            {fromDiscussion ? <Link to="/meeting/discussion">토론으로</Link> : <Link to="/">오늘의 학습</Link>}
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
  const { currentCriterion, answers } = firstAnswers

  return (
    <div className="flex flex-col gap-6 pt-8">
      <p className="text-lg font-bold break-words whitespace-pre-wrap">{question}</p>
      <TextBlock label="지금의 O 기준">{currentCriterion}</TextBlock>
      {answers.length === 0 ? (
        <Empty title="아직 비교할 답이 없어요" />
      ) : (
        <ul className="divide-y border-y">
          {answers.map((item, index) => (
            // 응답에 id가 없고 순서가 화면에서 바뀌지 않으므로 위치를 key로 씁니다.
            <li key={index} className="flex flex-col gap-2 py-4">
              <div className="flex items-center gap-3">
                <StatusText tone={item.result === 'O' ? 'correct' : 'wrong'}>{item.result}</StatusText>
                <StatusText tone="muted">{item.confidence === 'CONFIDENT' ? '확신' : '애매'}</StatusText>
                {item.mine && <Badge variant="secondary">내 답</Badge>}
              </div>
              <p className="break-words whitespace-pre-wrap">{item.answer}</p>
              {item.criterionAtThatTime !== currentCriterion && (
                <p className="text-sm break-words whitespace-pre-wrap text-muted-foreground">
                  풀 때의 O 기준: {item.criterionAtThatTime}
                </p>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
