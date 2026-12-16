import { useEffect, useState } from 'react'
import { Upload } from 'lucide-react'
import { Link } from 'react-router'
import { fetchProblemSets, type ProblemSetSummary } from '@/api/problemSets'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { StatusText } from '@/components/StatusText'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'

type LoadState =
  | { kind: 'loading' }
  | { kind: 'error'; error: unknown }
  | { kind: 'loaded'; problemSets: ProblemSetSummary[] }

// 하루의 기준이 한국 시간이므로 브라우저 시간대와 상관없이 한국 날짜로 보여 줍니다.
const dateFormat = new Intl.DateTimeFormat('en-CA', {
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  timeZone: 'Asia/Seoul',
})

/**
 * 문제집 보관함. 다른 화면이 따라 만들 기준 화면입니다: 제목 줄(PageHeader), 불러오는 중·빈 목록·오류(StatusView),
 * 표(components/ui/table), 상태 표시(StatusText, Badge)를 사용합니다.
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
        <Empty illustrated title="아직 스터디가 없어요" description="스터디를 만들거나 초대 코드로 가입하면 문제집을 볼 수 있어요." />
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
    return <Empty illustrated title="아직 올린 문제집이 없어요" description="문제집을 올리면 여기에 모여요." action={<UploadButton />} />
  }
  return (
    <Table containerClassName="page-content" className="table-fixed text-base">
      <TableHeader>
        <TableRow>
          <TableHead className="pl-4 sm:pl-6">제목</TableHead>
          <TableHead className="hidden w-28 text-center sm:table-cell lg:w-40">올린 사람</TableHead>
          <TableHead className="w-14 text-center sm:w-16 lg:w-24">문제</TableHead>
          <TableHead className="w-20 text-center lg:w-28">상태</TableHead>
          <TableHead className="hidden w-32 text-center sm:table-cell lg:w-38">올린 날</TableHead>
        </TableRow>
      </TableHeader>
      <TableBody>
        {state.problemSets.map((problemSet) => (
          <TableRow key={problemSet.id} className="group h-16">
            <TableCell className="pl-4 font-semibold whitespace-normal sm:pl-6">
              <Link to={`/problem-sets/${problemSet.id}`} className="flex items-center gap-2 hover:text-primary hover:underline">
                <svg aria-hidden="true" viewBox="0 0 25 33" className="w-[25px] shrink-0 fill-primary group-even:fill-mint">
                  <rect width="25" height="33" rx="2" />
                  <path d="M4 9h13M4 13h9" className="stroke-card" strokeWidth="1.5" />
                </svg>
                <span className="min-w-0 wrap-break-word break-keep">{problemSet.title}</span>
              </Link>
            </TableCell>
            <TableCell className="hidden text-center wrap-anywhere whitespace-normal text-muted-foreground sm:table-cell">
              {problemSet.uploaderNickname}
            </TableCell>
            <TableCell className="text-center tabular-nums">{problemSet.questionCount}</TableCell>
            <TableCell className="text-center">
              {problemSet.inUse ? (
                <Badge variant="secondary" className="h-6 border-mint-border bg-mint-soft px-1.5 text-sm font-bold text-mint">
                  사용 중
                </Badge>
              ) : (
                <StatusText tone="muted">대기</StatusText>
              )}
            </TableCell>
            <TableCell className="hidden text-center text-muted-foreground tabular-nums sm:table-cell">
              {dateFormat.format(new Date(problemSet.createdAt)).replaceAll('-', '.')}
            </TableCell>
          </TableRow>
        ))}
      </TableBody>
    </Table>
  )
}

function UploadButton() {
  return (
    <Button asChild size="sm" className="px-3 text-sm">
      <Link to="/problem-sets/new"><Upload aria-hidden="true" />문제집 올리기</Link>
    </Button>
  )
}
