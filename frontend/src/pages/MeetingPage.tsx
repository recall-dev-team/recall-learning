import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { fetchAgenda, fetchQuestionStats, type AgendaItem, type QuestionStat } from '@/api/discussion'
import { toApiError } from '@/api/errors'
import { fetchCurrentMeeting, fetchMeetingProgress, type Meeting, type MeetingProgress } from '@/api/meetings'
import type { StudyDetail } from '@/api/studies'
import { RefreshControl } from '@/components/RefreshControl'
import { StatusText } from '@/components/StatusText'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Progress } from '@/components/ui/progress'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { formatDay, todayInSeoul } from '@/lib/date'
import { useLoad } from '@/lib/useLoad'
import { cn } from '@/lib/utils'

/**
 * 스터디 화면의 지금 모임 구역. 모임이 학습 → 안건 → 토론 → 완료로 이어지는 것을 단계로 보여 주고, 단계마다 할 일로 가는 버튼을 둡니다.
 * 모임이 없으면 구성원과 역할을 보여 줍니다. 모임 만들기·수정과 안건 고르기는 스터디장에게만 보입니다
 * (docs/DOMAIN_RULES.md "모임과 학습 범위"). 권한은 서버가 다시 확인합니다.
 */
export function MeetingSection({ studyId, isLeader, members }: { studyId: number; isLeader: boolean; members: StudyMember[] }) {
  const load = useCallback(() => fetchCurrentMeeting(studyId), [studyId])
  const { state, retry } = useLoad(load)

  if (state.kind === 'loading') {
    return <Loading />
  }
  if (state.kind === 'error') {
    return <ErrorState error={state.error} onRetry={retry} />
  }
  const meeting = state.data
  if (!meeting) {
    return (
      <div className="flex flex-col gap-10">
        <Empty
          title="진행 중인 모임이 없어요"
          description={
            isLeader
              ? '모임을 만들어 범위를 정하면, 모두 오늘의 학습에서 그 범위를 풀 수 있어요.'
              : '스터디장이 모임을 만들면 여기에 보여요.'
          }
          action={
            isLeader ? (
              <Button asChild>
                <Link to="/meeting/new">모임 만들기</Link>
              </Button>
            ) : undefined
          }
        />
        <MemberRoles members={members} />
      </div>
    )
  }
  return <MeetingBody key={meeting.id} meeting={meeting} isLeader={isLeader} />
}

interface Overview {
  progress: MeetingProgress
  agenda: AgendaItem[]
  /** 안건에는 문제 글이 없어 범위 통계의 `question`으로 잇습니다. */
  questionText: Map<number, string>
}

type OverviewState = { data: Overview; loadedAt: Date } | null

async function loadOverview(meetingId: number): Promise<Overview> {
  const [progress, agenda, stats] = await Promise.all([
    fetchMeetingProgress(meetingId),
    fetchAgenda(meetingId),
    fetchQuestionStats(meetingId),
  ])
  return { progress, agenda, questionText: new Map(stats.map((stat: QuestionStat) => [stat.questionId, stat.question])) }
}

/**
 * 모임 본문. 진행 현황과 안건은 다른 사람이 바꾸므로 새로고침할 수 있고, 새로고침하는 동안에도 이전 값을 둡니다.
 * 새로고침이 실패하면 이전 값 위에 실패 문구만 보여 줍니다.
 */
function MeetingBody({ meeting, isLeader }: { meeting: Meeting; isLeader: boolean }) {
  const [loaded, setLoaded] = useState<OverviewState>(null)
  const [error, setError] = useState<unknown>(null)
  const [refreshing, setRefreshing] = useState(false)
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    loadOverview(meeting.id).then(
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
  }, [meeting.id, attempt])

  const refresh = () => {
    setRefreshing(true)
    setAttempt((count) => count + 1)
  }

  return (
    <div className="flex flex-col gap-10">
      <section>
        <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-2">
          <div>
            <p className="text-sm font-bold text-primary">지금 모임</p>
            <h2 className="mt-1 text-2xl font-extrabold">{meeting.title}</h2>
            <p className="mt-1 text-sm font-bold text-muted-foreground">
              {formatDay(meeting.meetingDate)}
              {loaded && ` · ${daysLeftText(loaded.data.progress.daysLeft)}`}
            </p>
          </div>
          <div className="flex flex-wrap items-center gap-3">
            {loaded && <RefreshControl loadedAt={loaded.loadedAt} refreshing={refreshing} onRefresh={refresh} />}
            {isLeader && (
              <Button asChild variant="outline" size="sm">
                <Link to="/meeting/edit">모임 수정</Link>
              </Button>
            )}
          </div>
        </div>
        <p className="mt-3 text-sm text-muted-foreground">
          범위 {meeting.totalQuestions}문제:{' '}
          {meeting.problemSets.map((problemSet) => `${problemSet.title} ${problemSet.questionCount}`).join(', ')}
        </p>
      </section>
      {loaded && error !== null && (
        <p role="alert" className="-mt-6 text-right text-sm font-semibold text-wrong">
          새로 불러오지 못했어요. {toApiError(error).message}
        </p>
      )}
      {loaded ? (
        <>
          <Stages meeting={meeting} overview={loaded.data} isLeader={isLeader} />
          <MemberProgress progress={loaded.data.progress} />
        </>
      ) : error !== null ? (
        <ErrorState error={error} onRetry={refresh} />
      ) : (
        <Loading />
      )}
    </div>
  )
}

/**
 * 모임의 네 단계. 내가 지금 누를 수 있는 단계를 강조하고, 아직 할 수 없거나 내 일이 아닌 단계는 회색으로 둡니다.
 * 토론은 모임 날짜 당일부터 열립니다. 모임에는 시작 시각이 없어 당일 0시부터로 봅니다.
 * 안건은 모임 전에도 확정할 수 있으므로(docs/DOMAIN_RULES.md "토론과 모임 완료") 구성원도 미리 보고 생각해 올 수 있게 목록을 펼쳐 둡니다.
 */
function Stages({ meeting, overview, isLeader }: { meeting: Meeting; overview: Overview; isLeader: boolean }) {
  const { progress, agenda, questionText } = overview
  const meetingDay = todayInSeoul() >= meeting.meetingDate
  const resultCount = agenda.filter((item) => item.result !== null).length
  const { me, members, totalQuestions } = progress
  const average = members.length === 0 ? 0 : members.reduce((sum, member) => sum + member.rate, 0) / members.length
  const allDiscussed = agenda.length > 0 && resultCount === agenda.length

  return (
    <ol className="flex flex-col gap-3">
      <Stage
        step={1}
        title="학습"
        active
        status={`내 진행 ${me.completed} / ${totalQuestions} · 구성원 평균 ${Math.round(average * 100)}%`}
        action={
          <Button asChild variant={meetingDay ? 'outline' : 'default'}>
            <Link to="/">학습하러 가기</Link>
          </Button>
        }
      >
        <Progress value={rateOf(me.completed, totalQuestions) * 100} className="mt-3 h-2" aria-label="내 진행률" />
        <p className="mt-2 text-sm text-muted-foreground">
          {me.remainingNew === 0
            ? '범위를 모두 풀었어요.'
            : meetingDay
              ? `남은 새 문제 ${me.remainingNew}개`
              : `남은 새 문제 ${me.remainingNew}개를 모임 전날까지 나눠 풀어요.`}
        </p>
      </Stage>
      <Stage
        step={2}
        title="안건"
        active={isLeader || agenda.length > 0}
        status={agenda.length === 0 ? '아직 정하지 않았어요' : `${agenda.length}문제`}
        action={
          isLeader ? (
            <Button asChild variant="outline">
              <Link to="/meeting/discussion">{agenda.length === 0 ? '안건 고르기' : '안건 다시 고르기'}</Link>
            </Button>
          ) : agenda.length > 0 ? (
            // 구성원은 모임 전에도 토론 화면에서 안건의 통계와 첫 답변을 미리 볼 수 있습니다.
            <Button asChild variant="outline">
              <Link to="/meeting/discussion">안건 자세히 보기</Link>
            </Button>
          ) : undefined
        }
      >
        {agenda.length === 0 ? (
          <p className="mt-2 text-sm text-muted-foreground">
            {isLeader
              ? '구성원의 첫 풀이로 만든 토론 후보에서 모임 전에 미리 골라 둘 수 있어요.'
              : '스터디장이 안건을 정하면 여기에 보여요. 미리 보고 생각해 오면 좋아요.'}
          </p>
        ) : (
          <ul className="mt-3 flex flex-col gap-1.5">
            {agenda.map((item) => (
              <li key={item.questionId} className="flex items-start justify-between gap-3">
                <span className="font-semibold break-keep">{questionText.get(item.questionId) ?? `문제 ${item.questionId}`}</span>
                {item.result && <StatusText tone="muted">토론함</StatusText>}
              </li>
            ))}
          </ul>
        )}
      </Stage>
      <Stage
        step={3}
        title="토론"
        active={meetingDay}
        status={meetingDay ? `결과 ${resultCount} / ${agenda.length}` : `${formatDay(meeting.meetingDate)}부터`}
        action={
          meetingDay ? (
            <Button asChild>
              <Link to="/meeting/discussion">토론</Link>
            </Button>
          ) : undefined
        }
      >
        <p className="mt-2 text-sm text-muted-foreground">
          모임에서 안건마다 다른 사람의 첫 답변을 함께 보고 결론을 남겨요. O 기준을 고치면 그 뒤 풀이부터 적용돼요.
        </p>
      </Stage>
      <Stage
        step={4}
        title="완료"
        active={isLeader && allDiscussed}
        status={allDiscussed ? (isLeader ? '완료할 수 있어요' : '결과가 다 모였어요') : undefined}
        action={
          isLeader && allDiscussed ? (
            <Button asChild>
              <Link to="/meeting/discussion">완료하러 가기</Link>
            </Button>
          ) : undefined
        }
      >
        <p className="mt-2 text-sm text-muted-foreground">
          {isLeader
            ? '모든 안건에 결과를 남기면 모임을 완료할 수 있어요. 안건 문제는 공동 복습일이 앞당겨져요.'
            : '스터디장이 모임을 완료하면 끝나요. 안건 문제는 공동 복습일이 앞당겨져요.'}
        </p>
      </Stage>
    </ol>
  )
}

interface StageProps {
  step: number
  title: string
  /** 내가 지금 누를 수 있는 단계. 아니면 회색으로 둡니다(내용은 그대로 읽을 수 있게 글자는 흐리게 하지 않습니다). */
  active?: boolean
  status?: string
  action?: ReactNode
  children?: ReactNode
}

function Stage({ step, title, active = false, status, action, children }: StageProps) {
  return (
    <li className={cn('rounded-xl border p-5', active ? 'border-primary' : 'bg-muted/40')}>
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-3">
        <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1">
          <span
            className={cn(
              'inline-flex size-6 shrink-0 items-center justify-center self-center rounded-full text-sm font-bold',
              active ? 'bg-primary text-primary-foreground' : 'bg-muted text-muted-foreground',
            )}
          >
            {step}
          </span>
          <h3 className="text-lg font-extrabold">{title}</h3>
          {status && <span className="text-sm font-bold text-muted-foreground tabular-nums">{status}</span>}
        </div>
        {action}
      </div>
      {children}
    </li>
  )
}

function MemberProgress({ progress }: { progress: MeetingProgress }) {
  const { totalQuestions, members } = progress
  return (
    <section>
      <h2 className="text-xl font-extrabold">구성원 진행</h2>
      <Table className="mt-3 text-base">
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
    </section>
  )
}

type StudyMember = StudyDetail['members'][number]

/** 모임이 없을 때의 구성원 목록. 모임 중에는 구성원 진행 표가 대신합니다. */
function MemberRoles({ members }: { members: StudyMember[] }) {
  return (
    <section>
      <div className="flex items-baseline justify-between gap-4">
        <h2 className="text-xl font-extrabold">구성원</h2>
        <p className="text-sm font-bold text-muted-foreground tabular-nums">{members.length}명</p>
      </div>
      <Table className="mt-3 text-base">
        <TableHeader>
          <TableRow>
            <TableHead>이름</TableHead>
            <TableHead className="w-24 text-right">역할</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {members.map((member, index) => (
            <TableRow key={`${member.nickname}-${index}`} className="h-14">
              <TableCell className="font-semibold">{member.nickname}</TableCell>
              <TableCell className="text-right">
                {member.role === 'LEADER' ? <StatusText tone="brand">스터디장</StatusText> : <StatusText tone="muted">스터디원</StatusText>}
              </TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </section>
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
