import { useEffect, useState } from 'react'
import { ArrowLeft } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router'
import { toApiError } from '@/api/errors'
import { deleteProblemSet, fetchProblemSet, fetchProblemSets, type ProblemSetDetail } from '@/api/problemSets'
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
  AlertDialogTrigger,
} from '@/components/ui/alert-dialog'
import { Button } from '@/components/ui/button'

type LoadState =
  | { kind: 'loading' }
  | { kind: 'error'; error: unknown }
  | { kind: 'loaded'; problemSet: ProblemSetDetail; inUse: boolean }

/**
 * 문제집 상세. 질문만 보여 주고 정답과 O 기준은 보여 주지 않습니다(docs/DOMAIN_RULES.md "문제집").
 * 상세 응답에는 모임 사용 여부가 없어서 보관함 목록의 `inUse`로 삭제 버튼을 막습니다.
 * 올린 사람인지는 서버가 판단하고, 거절하면 그 `message`를 보여 줍니다.
 */
export function ProblemSetDetailPage() {
  const { me } = useAuth()
  const studyId = me?.study?.id
  const setId = Number(useParams().setId)
  const validId = Number.isInteger(setId) && setId > 0
  const [state, setState] = useState<LoadState>({ kind: 'loading' })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    if (!validId) {
      return
    }
    let cancelled = false
    Promise.all([fetchProblemSet(setId), studyId === undefined ? [] : fetchProblemSets(studyId)]).then(
      ([problemSet, summaries]) => {
        if (!cancelled) {
          const inUse = summaries.some((summary) => summary.id === setId && summary.inUse)
          setState({ kind: 'loaded', problemSet, inUse })
        }
      },
      (error: unknown) => !cancelled && setState({ kind: 'error', error }),
    )
    return () => {
      cancelled = true
    }
  }, [setId, validId, studyId, attempt])

  const retry = () => {
    setState({ kind: 'loading' })
    setAttempt((count) => count + 1)
  }

  return (
    <section>
      {(!validId || state.kind !== 'loaded') && <BackToProblemSets />}
      {!validId ? (
        <Empty title="문제집을 찾을 수 없어요" />
      ) : state.kind === 'loading' ? (
        <Loading />
      ) : state.kind === 'error' ? (
        <ErrorState error={state.error} onRetry={retry} />
      ) : (
        <Detail problemSet={state.problemSet} inUse={state.inUse} />
      )}
    </section>
  )
}

function BackToProblemSets() {
  return (
    <Link to="/problem-sets" className="inline-flex shrink-0 items-center gap-1 text-primary hover:underline">
      <ArrowLeft aria-hidden="true" className="size-4" />문제집 목록
    </Link>
  )
}

function Detail({ problemSet, inUse }: { problemSet: ProblemSetDetail; inUse: boolean }) {
  return (
    <>
      <PageHeader
        eyebrow={
          <div className="flex flex-wrap items-center gap-x-3">
            <BackToProblemSets />
            <span className="text-muted-foreground">{problemSet.uploaderNickname}<span className="ml-3">문제 {problemSet.questions.length}개</span></span>
          </div>
        }
        title={problemSet.title}
        action={<DeleteButton setId={problemSet.id} title={problemSet.title} inUse={inUse} />}
      />
      {inUse && <p className="page-content text-sm text-muted-foreground">학습 범위에 포함된 문제집이라 삭제할 수 없어요.</p>}
      <ol className="page-content divide-y card-surface px-4 sm:px-5">
        {problemSet.questions.map((question) => (
          <li key={question.id} className="flex gap-4 py-4">
            <span className="number-highlight min-w-8 shrink-0 self-start text-center">{question.order}</span>
            <p className="min-w-0 break-words whitespace-pre-line">{question.question}</p>
          </li>
        ))}
      </ol>
    </>
  )
}

function DeleteButton({ setId, title, inUse }: { setId: number; title: string; inUse: boolean }) {
  const navigate = useNavigate()
  const [deleting, setDeleting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const remove = async () => {
    setDeleting(true)
    setError(null)
    try {
      await deleteProblemSet(setId)
      navigate('/problem-sets', { replace: true })
    } catch (deleteError) {
      setError(toApiError(deleteError).message)
      setDeleting(false)
    }
  }

  return (
    <div className="flex shrink-0 flex-col items-end gap-2">
      <AlertDialog>
        <AlertDialogTrigger asChild>
          <Button variant="outline" size="sm" className="px-3 text-sm" disabled={inUse || deleting}>
            {deleting ? '삭제하는 중...' : '삭제'}
          </Button>
        </AlertDialogTrigger>
        <AlertDialogContent>
          <AlertDialogHeader>
            <AlertDialogTitle>문제집을 삭제할까요?</AlertDialogTitle>
            <AlertDialogDescription>"{title}"과 문제가 모두 삭제되고 되돌릴 수 없어요.</AlertDialogDescription>
          </AlertDialogHeader>
          <AlertDialogFooter>
            <AlertDialogCancel>취소</AlertDialogCancel>
            <AlertDialogAction variant="destructive" onClick={remove}>
              삭제
            </AlertDialogAction>
          </AlertDialogFooter>
        </AlertDialogContent>
      </AlertDialog>
      {error && (
        <p role="alert" className="max-w-xs text-right text-sm text-wrong">
          {error}
        </p>
      )}
    </div>
  )
}
