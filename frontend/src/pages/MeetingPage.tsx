import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router'
import { toApiError } from '@/api/errors'
import { fetchCurrentMeeting, fetchMeetingProgress, type Meeting, type MeetingProgress } from '@/api/meetings'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Progress } from '@/components/ui/progress'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatDay } from '@/lib/date'
import { useLoad } from '@/lib/useLoad'

// 하루의 기준이 한국 시간이므로 불러온 시각도 한국 시간으로 보여 줍니다.
const timeFormat = new Intl.DateTimeFormat('ko-KR', {
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hourCycle: 'h23',
  timeZone: 'Asia/Seoul',
})

/**
 * 진행 중인 모임과 진행 현황. 모임 정보와 진행 현황은 모두 보고, 모임 만들기·수정 버튼은 스터디장에게만 보입니다
 * (docs/DOMAIN_RULES.md "모임과 학습 범위"). 권한은 서버가 다시 확인합니다.
 */
export function MeetingPage() {
  const { me } = useAuth()

  if (!me?.study) {
    return (
      <section>
        <PageHeader title="모임" />
        <Empty title="아직 스터디가 없어요" description="스터디를 만들거나 초대 코드로 가입하면 모임을 볼 수 있어요." />
      </section>
    )
  }
  return <CurrentMeeting studyId={me.study.id} studyName={me.study.name} isLeader={me.study.role === 'LEADER'} />
}

function CurrentMeeting({ studyId, studyName, isLeader }: { studyId: number; studyName: string; isLeader: boolean }) {
  const load = useCallback(() => fetchCurrentMeeting(studyId), [studyId])
  const { state, retry } = useLoad(load)
  const meeting = state.kind === 'loaded' ? state.data : undefined

  const action =
    isLeader && state.kind === 'loaded' ? (
      <Button asChild size="lg">
        <Link to={meeting ? '/meeting/edit' : '/meeting/new'}>{meeting ? '모임 수정' : '모임 만들기'}</Link>
      </Button>
    ) : undefined

  return (
    <section>
      <PageHeader eyebrow={studyName} title="모임" action={action} />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' &&
        (meeting ? (
          <div className="flex flex-col gap-10 pt-8">
            <MeetingSummary meeting={meeting} />
            <ProgressBlock key={meeting.id} meetingId={meeting.id} />
          </div>
        ) : (
          <Empty
            title="진행 중인 모임이 없어요"
            description={
              isLeader ? '모임을 만들고 범위를 정하면 구성원이 학습을 시작할 수 있어요.' : '스터디장이 모임을 만들면 여기에 표시돼요.'
            }
          />
        ))}
    </section>
  )
}

function MeetingSummary({ meeting }: { meeting: Meeting }) {
  return (
    <section>
      <h2 className="text-2xl font-extrabold">{meeting.title}</h2>
      <p className="mt-1 text-sm font-bold text-muted-foreground">{formatDay(meeting.meetingDate)}</p>
      <div className="mt-5 flex items-baseline justify-between gap-4">
        <h3 className="font-bold">범위</h3>
        <p className="text-sm font-bold text-muted-foreground tabular-nums">{meeting.totalQuestions}문제</p>
      </div>
      <ul className="mt-2 divide-y border-y">
        {meeting.problemSets.map((problemSet) => (
          <li key={problemSet.id} className="flex items-center justify-between gap-4 py-3">
            <span className="font-semibold">{problemSet.title}</span>
            <span className="text-sm text-muted-foreground tabular-nums">{problemSet.questionCount}문제</span>
          </li>
        ))}
      </ul>
    </section>
  )
}

type ProgressState = { data: MeetingProgress; loadedAt: Date } | null

/**
 * 진행 현황. 새로고침하는 동안에도 이전 값을 두고, 새로고침이 실패하면 이전 값 위에 실패 문구만 보여 줍니다.
 * 처음 상태가 불러오는 중이라 effect에서는 응답이 오면 결과만 넣습니다.
 */
function ProgressBlock({ meetingId }: { meetingId: number }) {
  const [loaded, setLoaded] = useState<ProgressState>(null)
  const [error, setError] = useState<unknown>(null)
  const [refreshing, setRefreshing] = useState(false)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    fetchMeetingProgress(meetingId).then(
      (data) => {
        if (!cancelled) {
          setLoaded({ data, loadedAt: new Date() })
          setError(null)
          setRefreshing(false)
        }
      },
      (loadError: unknown) => {
        if (!cancelled) {
          setError(loadError)
          setRefreshing(false)
        }
      },
    )
    return () => {
      cancelled = true
    }
  }, [meetingId, attempt])

  const refresh = () => {
    setRefreshing(true)
    setAttempt((count) => count + 1)
  }

  return (
    <section>
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
        <h2 className="text-xl font-extrabold">진행 현황</h2>
        {loaded && (
          <div className="flex items-center gap-3">
            <span className="text-sm text-muted-foreground tabular-nums">{timeFormat.format(loaded.loadedAt)} 기준</span>
            <Button variant="outline" size="sm" onClick={refresh} disabled={refreshing}>
              {refreshing ? '불러오는 중...' : '새로고침'}
            </Button>
          </div>
        )}
      </div>
      {loaded && error !== null && (
        <p role="alert" className="mt-2 text-right text-sm font-semibold text-wrong">
          새로 불러오지 못했어요. {toApiError(error).message}
        </p>
      )}
      <div className="mt-3">
        {loaded ? (
          <ProgressDetail progress={loaded.data} />
        ) : error !== null ? (
          <ErrorState error={error} onRetry={refresh} />
        ) : (
          <Loading />
        )}
      </div>
    </section>
  )
}

function ProgressDetail({ progress }: { progress: MeetingProgress }) {
  const { daysLeft, totalQuestions, me, members } = progress
  return (
    <div className="flex flex-col gap-8">
      <div className="grid gap-4 sm:grid-cols-2">
        <Stat label="모임까지" value={daysLeftText(daysLeft)} />
        <Stat
          label="내 진행"
          value={`${me.completed} / ${totalQuestions}`}
          note={me.remainingNew > 0 ? `남은 문제 ${me.remainingNew}개` : '범위를 모두 풀었어요'}
        >
          <Progress value={rateOf(me.completed, totalQuestions) * 100} className="mt-3 h-2" aria-label="내 진행률" />
        </Stat>
      </div>
      <Table className="text-base">
        <TableHeader>
          <TableRow>
            <TableHead>구성원</TableHead>
            <TableHead className="w-24 text-right">완료</TableHead>
            <TableHead className="hidden w-48 sm:table-cell">진행률</TableHead>
            <TableHead className="w-16 text-right">%</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {members.map((member, index) => (
            <TableRow key={`${member.nickname}-${index}`} className="h-14">
              <TableCell className="font-semibold">{member.nickname}</TableCell>
              <TableCell className="text-right tabular-nums">
                {member.completed} / {totalQuestions}
              </TableCell>
              <TableCell className="hidden sm:table-cell">
                <Progress value={member.rate * 100} className="h-2" aria-label={`${member.nickname} 진행률`} />
              </TableCell>
              <TableCell className="text-right tabular-nums">{Math.round(member.rate * 100)}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </div>
  )
}

function Stat({ label, value, note, children }: { label: string; value: string; note?: string; children?: React.ReactNode }) {
  return (
    <div className="rounded-xl border p-5">
      <p className="text-sm font-bold text-muted-foreground">{label}</p>
      <p className="mt-1 text-3xl font-extrabold tabular-nums">{value}</p>
      {note && <p className="mt-1 text-sm text-muted-foreground">{note}</p>}
      {children}
    </div>
  )
}

/** `daysLeft`는 오늘을 넣고 모임 당일을 뺀 수라 0이면 당일, 음수면 지난 것입니다(docs/DOMAIN_RULES.md). */
function daysLeftText(daysLeft: number) {
  if (daysLeft > 0) {
    return `${daysLeft}일 남음`
  }
  return daysLeft === 0 ? '오늘 모임' : '모임일 지남'
}

function rateOf(completed: number, total: number) {
  return total === 0 ? 0 : completed / total
}
