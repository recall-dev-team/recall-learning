import { useCallback, useState, type FormEvent } from 'react'
import { Copy, UserPlus } from 'lucide-react'
import { toApiError } from '@/api/errors'
import { createStudy, fetchStudy, joinStudy } from '@/api/studies'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Dialog, DialogClose, DialogContent, DialogDescription, DialogTitle, DialogTrigger } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { useLoad } from '@/lib/useLoad'
import { MeetingSection } from '@/pages/MeetingPage'

/**
 * 스터디 탭. 없으면 만들기·초대 코드로 가입, 있으면 지금 모임과 구성원, (스터디장에게만) 초대 코드를 보여 줍니다.
 * 1인 1스터디라 스터디 정보는 자주 보지 않으므로 모임과 한 화면에 둡니다.
 */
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
  return <Study studyId={me.study.id} studyName={me.study.name} isLeader={me.study.role === 'LEADER'} />
}

type FormKind = 'create' | 'join'

/** 스터디가 없을 때. 두 버튼 중 누른 쪽 양식만 펼칩니다. 성공하면 내 정보를 다시 읽어 스터디 화면으로 바뀝니다. */
function NoStudy() {
  const [form, setForm] = useState<FormKind | null>(null)

  return (
    <>
      <Empty
        illustrated
        title="아직 스터디가 없어요"
        description="스터디를 새로 만들거나, 스터디장에게 받은 초대 코드로 가입해 주세요."
        action={
          <div className="flex flex-wrap justify-center gap-2">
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
    <form onSubmit={handleSubmit} className="mx-auto mt-4 flex max-w-sm flex-col gap-3 card-surface p-5">
      <Label htmlFor={id} className="text-lg font-extrabold">{label}</Label>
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

function Study({ studyId, studyName, isLeader }: { studyId: number; studyName: string; isLeader: boolean }) {
  const load = useCallback(() => fetchStudy(studyId), [studyId])
  const { state, retry } = useLoad(load)
  const inviteCode = isLeader && state.kind === 'loaded' ? state.data.inviteCode : null

  return (
    <section>
      <PageHeader
        title={state.kind === 'loaded' ? state.data.name : studyName}
        action={inviteCode && <InviteCodeDialog code={inviteCode} />}
      />
      {state.kind === 'loading' && <Loading />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={retry} />}
      {state.kind === 'loaded' && (
        <MeetingSection studyId={studyId} isLeader={isLeader} members={state.data.members} />
      )}
    </section>
  )
}

function InviteCodeDialog({ code }: { code: string }) {
  return (
    <Dialog>
      <DialogTrigger asChild>
        <Button size="sm" className="px-3 text-sm">
          <UserPlus aria-hidden="true" />초대 코드
        </Button>
      </DialogTrigger>
      <DialogContent showCloseButton={false} className="p-5">
        <DialogTitle className="text-xl font-extrabold">초대 코드</DialogTitle>
        <DialogDescription className="break-keep">
          구성원에게 이 코드를 알려 주면 스터디에 가입할 수 있어요.
        </DialogDescription>
        <InviteCode code={code} />
        <DialogClose asChild>
          <Button variant="outline">닫기</Button>
        </DialogClose>
      </DialogContent>
    </Dialog>
  )
}

function InviteCode({ code }: { code: string }) {
  const [copyResult, setCopyResult] = useState<'copied' | 'failed' | null>(null)

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(code)
      setCopyResult('copied')
    } catch {
      setCopyResult('failed')
    }
  }

  return (
    <div>
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl bg-brand-soft p-4">
        <p className="text-3xl font-extrabold tracking-wide text-primary select-all">{code}</p>
        <Button onClick={copy}>
          <Copy aria-hidden="true" />복사
        </Button>
      </div>
      <p role="status" className="mt-2 text-center text-sm font-semibold empty:mt-0">
        {copyResult === 'copied' && <span className="text-mint">복사했어요</span>}
        {copyResult === 'failed' && <span className="text-wrong">복사하지 못했어요. 직접 선택해 복사해 주세요.</span>}
      </p>
    </div>
  )
}
