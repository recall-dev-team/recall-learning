import { useEffect, useState } from 'react'
import { ArrowLeft, ChevronRight } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchCurrentRangeQuestionIds, fetchRangeOptions } from '@/api/meetings'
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
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

type LoadState =
  | { kind: 'loading' }
  | { kind: 'error'; error: unknown }
  | { kind: 'loaded'; problemSet: ProblemSetDetail; inUse: boolean; ranges: QuestionRanges }

/** 문제마다 어느 범위에 들었는지. 범위 표시는 덧붙이는 정보라, 불러오지 못하면 비워 둡니다. */
interface QuestionRanges {
  current: Set<number>
  /** 지난 모임의 범위에 든 문제. 아직 어느 범위에도 들지 않은 문제(`remainingQuestionIds`)와 이번 범위를 뺀 나머지입니다. */
  past: Set<number>
  /** 지난 범위를 알아냈는지. 모르면 범위에 든 문제를 가릴 수 없어, 쓰인 문제집의 모든 문제에 풀기를 둡니다. */
  known: boolean
}

async function fetchQuestionRanges(studyId: number, problemSet: ProblemSetDetail): Promise<QuestionRanges> {
  const [current, options] = await Promise.all([
    fetchCurrentRangeQuestionIds(studyId),
    fetchRangeOptions(studyId, [problemSet.id]).catch(() => null),
  ])
  const remaining = options?.find((option) => option.problemSetId === problemSet.id)?.remainingQuestionIds
  if (remaining === undefined) {
    return { current, past: new Set(), known: false }
  }
  const past = problemSet.questions.map((question) => question.id).filter((id) => !current.has(id) && !remaining.includes(id))
  return { current, past: new Set(past), known: true }
}

const NO_RANGES: QuestionRanges = { current: new Set(), past: new Set(), known: true }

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
    // 범위 표시는 범위에 쓰인 문제집에서만 부릅니다. 쓰인 적 없는 문제집은 표시할 범위가 없습니다.
    const load = async () => {
      const [problemSet, summaries] = await Promise.all([fetchProblemSet(setId), studyId === undefined ? [] : fetchProblemSets(studyId)])
      const inUse = summaries.some((summary) => summary.id === setId && summary.inUse)
      const ranges = studyId !== undefined && inUse ? await fetchQuestionRanges(studyId, problemSet) : NO_RANGES
      return { kind: 'loaded', problemSet, inUse, ranges } as const
    }
    load().then(
      (loaded) => !cancelled && setState(loaded),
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
        <Detail problemSet={state.problemSet} inUse={state.inUse} ranges={state.ranges} />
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

function Detail({ problemSet, inUse, ranges }: { problemSet: ProblemSetDetail; inUse: boolean; ranges: QuestionRanges }) {
  const currentCount = problemSet.questions.filter((question) => ranges.current.has(question.id)).length
  const pastCount = problemSet.questions.filter((question) => ranges.past.has(question.id)).length
  return (
    <>
      <PageHeader
        eyebrow={
          <div className="flex flex-wrap items-center gap-x-3">
            <BackToProblemSets />
            <span className="text-muted-foreground">{problemSet.uploaderNickname}<span className="ml-3">문제 {problemSet.questions.length}개</span></span>
            {currentCount > 0 && <span className="font-bold text-mint">이번 범위 {currentCount}문제</span>}
            {pastCount > 0 && <span className="text-muted-foreground">지난 범위 {pastCount}문제</span>}
          </div>
        }
        title={problemSet.title}
        action={<DeleteButton setId={problemSet.id} title={problemSet.title} inUse={inUse} />}
      />
      {inUse && <p className="page-content text-sm text-muted-foreground">학습 범위에 포함된 문제집이라 삭제할 수 없어요.</p>}
      <ol className="page-content divide-y card-surface px-4 sm:px-5">
        {problemSet.questions.map((question) => {
          const inRange = ranges.current.has(question.id)
          return (
            <li key={question.id} className="flex items-center gap-4 py-4">
              <span className={cn('number-highlight min-w-8 shrink-0 self-start text-center', inRange && 'bg-mint text-white')}>
                {question.order}
              </span>
              {/* 좁은 화면에서는 문제 글이 칩에 밀려 좁아지지 않게 칩을 글 아래로 내립니다. */}
              <div className="flex min-w-0 flex-1 flex-col items-start gap-2 sm:flex-row sm:items-center sm:gap-4">
                <p className="min-w-0 break-words whitespace-pre-line sm:flex-1">{question.question}</p>
                {/* 옆의 풀기 링크와 같은 글씨로 두면 링크처럼 보여서, 목록의 "사용됨"과 같은 칩으로 상태임을 나타냅니다. */}
                {inRange && (
                  <Badge variant="secondary" className="h-5 border-mint-border bg-mint-soft px-1.5 text-xs font-bold text-mint">
                    이번 범위
                  </Badge>
                )}
                {ranges.past.has(question.id) && (
                  <Badge variant="secondary" className="h-5 border-border bg-muted px-1.5 text-xs font-bold text-muted-foreground">
                    지난 범위
                  </Badge>
                )}
              </div>
              {/* 오늘 목록에는 복습 예정일이 된 문제만 나와서, 이미 푼 문제를 다시 풀 입구를 여기 둡니다.
                  풀 수 있는 문제는 이번 범위와 지난 범위의 문제뿐이라(docs/DOMAIN_RULES.md "개인 학습") 그 문제에만 둡니다. */}
              {(ranges.known ? inRange || ranges.past.has(question.id) : inUse) && (
                <Link
                  to={`/questions/${question.id}`}
                  className="-my-2 flex shrink-0 items-center gap-1 rounded-lg p-2 text-sm font-bold whitespace-nowrap text-primary hover:bg-muted"
                >
                  풀기
                  <ChevronRight aria-hidden="true" className="size-3.5" />
                </Link>
              )}
            </li>
          )
        })}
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
