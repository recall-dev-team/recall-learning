import { useEffect, useState } from 'react'
import { Link } from 'react-router'
import { fetchProblemSets, type ProblemSetSummary } from '@/api/problemSets'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { StatusText } from '@/components/StatusText'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'

type LoadState =
  | { kind: 'loading' }
  | { kind: 'error'; error: unknown }
  | { kind: 'loaded'; problemSets: ProblemSetSummary[] }

// 하루의 기준이 한국 시간이므로 브라우저 시간대와 상관없이 한국 날짜로 보여 줍니다.
const dateFormat = new Intl.DateTimeFormat('ko-KR', { month: 'numeric', day: 'numeric', timeZone: 'Asia/Seoul' })

/**
 * 문제집 보관함. 다른 화면이 따라 만들 기준 화면입니다: 제목 줄(PageHeader), 불러오는 중·빈 목록·오류(StatusView),
 * 표(components/ui/table), 상태 글씨(StatusText)만으로 만듭니다.
 */
export function ProblemSetsPage() {
  const { me } = useAuth()
  const studyId = me?.study?.id
  const [state, setState] = useState<LoadState>({ kind: 'loading' })

  const [attempt, setAttempt] = useState(0)

  // 처음 상태가 loading이라 effect에서는 응답이 오면 결과만 넣습니다. 화면을 떠나면 늦게 온 응답은 버립니다.
  useEffect(() => {
    if (studyId === undefined) {
      return
    }
    let cancelled = false
    fetchProblemSets(studyId).then(
      (problemSets) => !cancelled && setState({ kind: 'loaded', problemSets }),
      (error: unknown) => !cancelled && setState({ kind: 'error', error }),
    )
    return () => {
      cancelled = true
    }
  }, [studyId, attempt])

  const retry = () => {
    setState({ kind: 'loading' })
    setAttempt((count) => count + 1)
  }

  return (
    <section>
      <PageHeader
        eyebrow={me?.study?.name}
        title="문제집"
        action={studyId !== undefined && <UploadButton />}
      />
      {studyId === undefined ? (
        <Empty title="아직 스터디가 없어요" description="스터디를 만들거나 초대 코드로 가입하면 문제집을 볼 수 있어요." />
      ) : (
        <ProblemSetList state={state} onRetry={retry} />
      )}
    </section>
  )
}

function ProblemSetList({ state, onRetry }: { state: LoadState; onRetry: () => void }) {
  if (state.kind === 'loading') {
    return <Loading />
  }
  if (state.kind === 'error') {
    return <ErrorState error={state.error} onRetry={onRetry} />
  }
  if (state.problemSets.length === 0) {
    return <Empty title="아직 올린 문제집이 없어요" description="문제집을 올리면 여기에 모여요." action={<UploadButton />} />
  }
  return (
    <Table className="mt-2 text-base">
      <TableHeader>
        <TableRow>
          <TableHead>제목</TableHead>
          <TableHead className="hidden w-32 sm:table-cell">올린 사람</TableHead>
          <TableHead className="w-20 text-right">문제</TableHead>
          <TableHead className="w-24 text-right">상태</TableHead>
          <TableHead className="hidden w-20 text-right sm:table-cell">올린 날</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {state.problemSets.map((problemSet) => (
          <TableRow key={problemSet.id} className="h-14">
            <TableCell className="font-semibold whitespace-normal">
              <Link to={`/problem-sets/${problemSet.id}`} className="hover:text-primary hover:underline">
                {problemSet.title}
              </Link>
            </TableCell>
            <TableCell className="hidden text-muted-foreground sm:table-cell">{problemSet.uploaderNickname}</TableCell>
            <TableCell className="text-right tabular-nums">{problemSet.questionCount}</TableCell>
            <TableCell className="text-right">
              {problemSet.inUse ? <StatusText tone="brand">사용 중</StatusText> : <StatusText tone="muted">대기</StatusText>}
            </TableCell>
            <TableCell className="hidden text-right text-muted-foreground tabular-nums sm:table-cell">
              {dateFormat.format(new Date(problemSet.createdAt))}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  )
}

function UploadButton() {
  return (
    <Button asChild>
      <Link to="/problem-sets/new">문제집 올리기</Link>
    </Button>
  )
}
