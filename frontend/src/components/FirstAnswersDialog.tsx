import { useCallback } from 'react'
import { Link } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchFirstAnswers } from '@/api/learning'
import { FirstAnswerList } from '@/components/FirstAnswerList'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { useLoad } from '@/lib/useLoad'

/** 화면을 옮기지 않고 첫 답변을 보는 팝업. 옮기면 적던 토론 결과가 사라지기 때문입니다. */
export function FirstAnswersDialog({ questionId, question }: { questionId: number; question: string }) {
  return (
    <Dialog>
      <DialogTrigger className="mt-2 cursor-pointer text-sm font-bold text-primary hover:underline">
        첫 답변 보기
      </DialogTrigger>
      <DialogContent showCloseButton={false} className="max-h-[85svh] overflow-y-auto p-6 text-base sm:max-w-2xl">
        <DialogTitle className="text-xl font-extrabold">첫 답변 비교</DialogTitle>
        <DialogDescription className="text-base font-bold break-words whitespace-pre-wrap text-foreground">
          {question}
        </DialogDescription>
        {/* 팝업을 열 때마다 새로 불러옵니다. */}
        <Content questionId={questionId} />
        <DialogClose asChild>
          <Button variant="outline">닫기</Button>
        </DialogClose>
      </DialogContent>
    </Dialog>
  )
}

function Content({ questionId }: { questionId: number }) {
  const load = useCallback(() => fetchFirstAnswers(questionId), [questionId])
  const { state, retry } = useLoad(load)

  if (state.kind === 'loading') {
    return <Loading />
  }
  if (state.kind === 'error') {
    const apiError = toApiError(state.error)
    // 자기 첫 풀이를 채점하기 전이면 다시 시도해도 같으므로 풀이 화면으로 가게 합니다.
    return apiError.code === 'OWN_GRADING_REQUIRED' ? (
      <Empty
        title={apiError.message}
        action={
          <Button asChild>
            <Link to={`/questions/${questionId}`}>문제 풀러 가기</Link>
          </Button>
        }
      />
    ) : (
      <ErrorState error={state.error} onRetry={retry} />
    )
  }
  return <FirstAnswerList firstAnswers={state.data} />
}
