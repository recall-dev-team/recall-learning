import { useCallback, useState, type FormEvent } from 'react'
import { toApiError } from '@/api/errors'
import { createStudy, fetchStudy, joinStudy, type StudyDetail } from '@/api/studies'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { StatusText } from '@/components/StatusText'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table'
import { useLoad } from '@/lib/useLoad'

/** 스터디. 없으면 만들기·초대 코드로 가입, 있으면 구성원과(스터디장에게만) 초대 코드를 보여 줍니다. */
export function StudyPage() {
  const { me } = useAuth()

  if (!me?.study) {
    return (
      <section>
        <PageHeader title="스터디" />
        <NoStudy />
      </section>
    )
  }
  return <Study studyId={me.study.id} studyName={me.study.name} />
}

type FormKind = 'create' | 'join'

/** 스터디가 없을 때. 두 버튼 중 누른 쪽 양식만 펼칩니다. 성공하면 내 정보를 다시 읽어 스터디 화면으로 바뀝니다. */
function NoStudy() {
  const [form, setForm] = useState<FormKind | null>(null)

  return (
    <>
      <Empty
        title="아직 스터디가 없어요"
        description="스터디를 새로 만들거나, 스터디장에게 받은 초대 코드로 가입해 주세요."
        action={
          <div className="flex gap-2">
            <Button variant={form === 'create' ? 'default' : 'outline'} onClick={() => setForm('create')}>
              스터디 만들기
            </Button>
            <Button variant={form === 'join' ? 'default' : 'outline'} onClick={() => setForm('join')}>
              초대 코드로 가입
            </Button>
          </div>
        }
      />
      {form === 'create' && (
        <StudyForm
          key="create"
          id="study-name"
          label="스터디 이름"
          placeholder="예: CS 면접 스터디"
          maxLength={50}
          submitLabel="만들기"
          pendingLabel="만드는 중..."
          submit={createStudy}
        />
      )}
      {form === 'join' && (
        <StudyForm
          key="join"
          id="invite-code"
          label="초대 코드"
          placeholder="예: K7Q2MX"
          submitLabel="가입하기"
          pendingLabel="가입하는 중..."
          submit={joinStudy}
        />
      )}
    </>
  )
}

interface StudyFormProps {
  id: string
  label: string
  placeholder: string
  /** 서버 검사와 같은 길이 제한. 넘는 입력은 서버가 400으로 거절합니다. */
  maxLength?: number
  submitLabel: string
  pendingLabel: string
  submit: (value: string) => Promise<unknown>
}

function StudyForm({ id, label, placeholder, maxLength, submitLabel, pendingLabel, submit }: StudyFormProps) {
  const { reloadMe } = useAuth()
  const [value, setValue] = useState('')
  const [pending, setPending] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (event: FormEvent) => {
    event.preventDefault()
    setPending(true)
    setError(null)
    try {
      await submit(value)
    } catch (submitError) {
      setError(toApiError(submitError).message)
      setPending(false)
      return
    }
    // 만들기·가입은 끝났으므로 내 정보를 못 읽어도 다시 보내지 않게 합니다. 이 화면은 me.study가 생기면 스터디 화면으로 바뀝니다.
    try {
      await reloadMe()
    } catch (reloadError) {
      setError(`처리했지만 내 정보를 다시 불러오지 못했어요. 화면을 새로 고쳐 주세요. ${toApiError(reloadError).message}`)
    }
  }

  return (
    <form onSubmit={handleSubmit} className="mx-auto flex max-w-sm flex-col gap-3 rounded-xl border p-5">
      <Label htmlFor={id}>{label}</Label>
      <Input id={id} value={value} placeholder={placeholder} maxLength={maxLength} autoFocus onChange={(event) => setValue(event.target.value)} />
      <Button type="submit" size="lg" disabled={pending || value.trim() === ''}>
        {pending ? pendingLabel : submitLabel}
      </Button>
      {error && (
        <p role="alert" className="text-sm font-semibold text-wrong">
          {error}
        </p>
      )}
    </form>
  )
}

function Study({ studyId, studyName }: { studyId: number; studyName: string }) {
  const load = useCallback(() => fetchStudy(studyId), [studyId])
  const { state, retry } = useLoad(load)

  return (
    <section>
      <PageHeader eyebrow="스터디" title={state.kind === 'loaded' ? state.data.name : studyName} />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' && <StudyInfo study={state.data} />}
    </section>
  )
}

function StudyInfo({ study }: { study: StudyDetail }) {
  return (
    <div className="flex flex-col gap-10 pt-8">
      {study.inviteCode !== null && <InviteCode code={study.inviteCode} />}
      <section>
        <div className="flex items-baseline justify-between gap-4">
          <h2 className="text-xl font-extrabold">구성원</h2>
          <p className="text-sm font-bold text-muted-foreground tabular-nums">{study.members.length}명</p>
        </div>
        <Table className="mt-3 text-base">
          <TableHeader>
            <TableRow>
              <TableHead>이름</TableHead>
              <TableHead className="w-24 text-right">역할</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {study.members.map((member, index) => (
              <TableRow key={`${member.nickname}-${index}`} className="h-14">
                <TableCell className="font-semibold">{member.nickname}</TableCell>
                <TableCell className="text-right">
                  {member.role === 'LEADER' ? (
                    <StatusText tone="brand">스터디장</StatusText>
                  ) : (
                    <StatusText tone="muted">구성원</StatusText>
                  )}
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </section>
    </div>
  )
}

/** 초대 코드. 서버가 스터디장에게만 보내 주므로 값이 있을 때만 보입니다. */
function InviteCode({ code }: { code: string }) {
  const [copyResult, setCopyResult] = useState<'copied' | 'failed' | null>(null)

  const copy = () => {
    navigator.clipboard.writeText(code).then(
      () => setCopyResult('copied'),
      () => setCopyResult('failed'),
    )
  }

  return (
    <section className="rounded-xl border p-5">
      <h2 className="text-sm font-bold text-muted-foreground">초대 코드</h2>
      <div className="mt-2 flex flex-wrap items-center gap-3">
        <p className="font-mono text-3xl font-extrabold tracking-widest">{code}</p>
        <Button variant="outline" size="sm" onClick={copy}>
          복사
        </Button>
        {copyResult === 'copied' && <span className="text-sm text-primary">복사했어요</span>}
        {copyResult === 'failed' && <span className="text-sm text-wrong">복사하지 못했어요. 직접 선택해 복사해 주세요.</span>}
      </div>
      <p className="mt-2 text-sm text-muted-foreground">구성원에게 이 코드를 알려 주면 스터디에 가입할 수 있어요.</p>
    </section>
  )
}
