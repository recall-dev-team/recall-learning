import { useCallback } from 'react'
import { MessagesSquare } from 'lucide-react'
import { Link } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchFirstAnswers, fetchQuestion } from '@/api/learning'
import { FirstAnswerList } from '@/components/FirstAnswerList'
import { QuestionBubble } from '@/components/QuestionBubble'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { useLoad } from '@/lib/useLoad'

interface FirstAnswersDialogProps {
  questionId: number
  question: string
  source: 'grading' | 'discussion'
}

/** 채점 결과와 작성 중인 토론 내용을 유지한 채 첫 답변을 비교합니다. */
export function FirstAnswersDialog({ questionId, question, source }: FirstAnswersDialogProps) {
  return (
    <Dialog>
      <DialogTrigger asChild>
        {source === 'discussion' ? (
          <Button className="mt-3 w-full" variant="secondary">
            <MessagesSquare aria-hidden="true" /> 첫 답변 보기
          </Button>
        ) : (
          <Button size="lg" variant="outline" className="h-12 px-2 text-base whitespace-normal">
            첫 답변 비교
          </Button>
        )}
      </DialogTrigger>
      <FirstAnswersDialogContent questionId={questionId} question={question} />
    </Dialog>
  )
}

interface ContentProps {
  questionId: number
  /** 기존 비교 주소로 직접 들어왔을 때만 문제를 별도로 조회합니다. */
  question?: string
}

export function FirstAnswersDialogContent(props: ContentProps) {
  return (
    <DialogContent showCloseButton={false} className="max-h-[85svh] grid-rows-[auto_minmax(0,1fr)_auto] bg-muted p-4 text-base sm:max-w-2xl sm:p-6">
      <DialogTitle className="text-xl font-extrabold">첫 답변 비교</DialogTitle>
      <div className="min-w-0 overflow-y-auto overscroll-contain">
        <Content {...props} />
      </div>
      <DialogClose asChild>
        <Button variant="outline">닫기</Button>
      </DialogClose>
    </DialogContent>
  )
}

function Content({ questionId, question }: ContentProps) {
  const load = useCallback(async () => {
    const [prompt, firstAnswers] = await Promise.all([
      question ?? fetchQuestion(questionId).then((data) => data.question),
      fetchFirstAnswers(questionId),
    ])
    return { prompt, firstAnswers }
  }, [questionId, question])
  const { state, retry } = useLoad(load)
  const text = state.kind === 'loaded' ? state.data.prompt : question
  const prompt = (
    <DialogDescription>
      {text && <QuestionBubble>{text}</QuestionBubble>}
    </DialogDescription>
  )

  if (state.kind === 'loaded') {
    return <FirstAnswerList question={prompt} firstAnswers={state.data.firstAnswers} />
  }
  const apiError = state.kind === 'error' ? toApiError(state.error) : null
  return (
    <>
      {question ? <div className="card-surface min-w-0 p-4 sm:p-6">{prompt}</div> : prompt}
      {state.kind === 'loading' ? (
        <Loading />
      ) : apiError?.code === 'OWN_GRADING_REQUIRED' ? (
        <Empty
          title={apiError.message}
          action={question === undefined && (
            <Button asChild>
              <Link to={`/questions/${questionId}`}>문제 풀러 가기</Link>
            </Button>
          )}
        />
      ) : (
        <ErrorState error={state.error} onRetry={retry} />
      )}
    </>
  )
}
