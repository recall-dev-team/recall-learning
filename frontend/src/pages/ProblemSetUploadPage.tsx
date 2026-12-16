import { useEffect, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router'
import { toApiError, type ApiError } from '@/api/errors'
import { fetchProblemSetGuide, uploadProblemSet, type ProblemSetGuide, type UploadViolation } from '@/api/problemSets'
import { useAuth } from '@/auth/authContext'
import { PageHeader } from '@/components/PageHeader'
import { Empty, ErrorState, Loading } from '@/components/StatusView'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'

type GuideState = { kind: 'loading' } | { kind: 'error'; error: unknown } | { kind: 'loaded'; guide: ProblemSetGuide }

/** 업로드 오류 `details`의 `field`를 화면 말로 바꿉니다. 이름은 업로드 본문의 항목 이름입니다(docs/API_SPEC.md "문제집"). */
const FIELD_LABELS: Record<string, string> = {
  title: '제목',
  questions: '문제 목록',
  question: '질문',
  answer: '모범 답안',
  criterion: 'O 기준',
}

/**
 * 문제집 올리기. 안내(프롬프트, 형식, 예시)를 보여 주고, LLM으로 만든 JSON 파일을 골라 올립니다.
 * 형식 검사는 서버가 하고, 실패하면 몇 번 문제의 어느 항목이 왜 틀렸는지 보여 줍니다.
 */
export function ProblemSetUploadPage() {
  const { me } = useAuth()
  const studyId = me?.study?.id

  return (
    <section>
      <PageHeader eyebrow={me?.study?.name} title="문제집 올리기" />
      {studyId === undefined ? (
        <Empty title="아직 스터디가 없어요" description="스터디를 만들거나 초대 코드로 가입하면 문제집을 올릴 수 있어요." />
      ) : (
        <div className="page-content grid gap-8 lg:grid-cols-[minmax(0,1fr)_22rem]">
          <Guide />
          <UploadForm studyId={studyId} />
        </div>
      )}
    </section>
  )
}

function Guide() {
  const [state, setState] = useState<GuideState>({ kind: 'loading' })
  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    let cancelled = false
    fetchProblemSetGuide().then(
      (guide) => !cancelled && setState({ kind: 'loaded', guide }),
      (error: unknown) => !cancelled && setState({ kind: 'error', error }),
    )
    return () => {
      cancelled = true
    }
  }, [attempt])

  const retry = () => {
    setState({ kind: 'loading' })
    setAttempt((count) => count + 1)
  }

  if (state.kind === 'loading') {
    return <Loading />
  }
  if (state.kind === 'error') {
    return <ErrorState error={state.error} onRetry={retry} />
  }
  const { guide } = state
  return (
    <div className="flex flex-col gap-8">
      <Step number={1} title="프롬프트를 복사해 학습 자료와 함께 LLM에 붙여 넣어요">
        <PromptBox prompt={guide.prompt} />
      </Step>
      <Step number={2} title="받은 JSON을 파일로 저장해요">
        <p className="text-sm whitespace-pre-line text-muted-foreground">{guide.format}</p>
        <details className="mt-3">
          <summary className="cursor-pointer text-sm font-semibold text-primary">예시 보기</summary>
          <pre className="mt-2 max-h-72 overflow-auto rounded-lg bg-muted p-4 font-sans text-xs break-words whitespace-pre-wrap">{JSON.stringify(guide.example, null, 2)}</pre>
        </details>
      </Step>
    </div>
  )
}

function Step({ number, title, children }: { number: number; title: string; children: React.ReactNode }) {
  return (
    <div className="card-surface p-5">
      <h2 className="mb-3 flex items-start gap-2 text-lg font-extrabold">
        <span className="step-number bg-primary text-primary-foreground">{number}</span>
        {title}
      </h2>
      {children}
    </div>
  )
}

function PromptBox({ prompt }: { prompt: string }) {
  const [copyResult, setCopyResult] = useState<'copied' | 'failed' | null>(null)

  const copy = () => {
    navigator.clipboard.writeText(prompt).then(
      () => setCopyResult('copied'),
      () => setCopyResult('failed'),
    )
  }

  return (
    <div>
      <pre className="max-h-64 overflow-auto rounded-lg bg-muted p-4 font-sans text-sm whitespace-pre-wrap">{prompt}</pre>
      <div className="mt-2 flex items-center gap-3">
        <Button variant="outline" onClick={copy}>
          프롬프트 복사
        </Button>
        {copyResult === 'copied' && <span className="text-sm text-primary">복사했어요</span>}
        {copyResult === 'failed' && <span className="text-sm text-wrong">복사하지 못했어요. 직접 선택해 복사해 주세요.</span>}
      </div>
    </div>
  )
}

function UploadForm({ studyId }: { studyId: number }) {
  const navigate = useNavigate()
  const [file, setFile] = useState<File | null>(null)
  const [uploading, setUploading] = useState(false)
  const [error, setError] = useState<ApiError | string | null>(null)

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (!file) {
      return
    }
    if (!file.name.toLowerCase().endsWith('.json')) {
      setError('JSON 파일(.json)만 올릴 수 있어요.')
      return
    }
    setUploading(true)
    setError(null)
    try {
      const created = await uploadProblemSet(studyId, await file.text())
      navigate(`/problem-sets/${created.id}`)
    } catch (uploadError) {
      setError(toApiError(uploadError))
      setUploading(false)
    }
  }

  return (
    <form onSubmit={submit} className="flex min-w-0 flex-col gap-3 self-start overflow-hidden rounded-2xl border border-mint-border bg-card p-5 shadow-summary">
      <h2 className="-mx-5 -mt-5 mb-2 flex min-h-14 items-center gap-2 bg-mint-soft px-5 py-3 text-lg font-extrabold text-mint">
        <span className="step-number bg-mint text-white">3</span>
        JSON 파일을 올려요
      </h2>
      <Label htmlFor="problem-set-file" className="sr-only">
        문제집 JSON 파일
      </Label>
      <Input
        id="problem-set-file"
        type="file"
        accept=".json,application/json"
        onChange={(event) => {
          setFile(event.target.files?.[0] ?? null)
          setError(null)
        }}
      />
      <Button type="submit" size="lg" disabled={!file || uploading}>
        {uploading ? '올리는 중...' : '올리기'}
      </Button>
      {error && <UploadError error={error} />}
    </form>
  )
}

function UploadError({ error }: { error: ApiError | string }) {
  if (typeof error === 'string') {
    return (
      <p role="alert" className="text-sm font-semibold text-wrong">
        {error}
      </p>
    )
  }
  const violations = error.details.filter(isViolation)
  return (
    <div role="alert" className="text-sm">
      <p className="font-semibold text-wrong">{error.message}</p>
      {violations.length > 0 && (
        <ul className="mt-2 flex max-h-60 flex-col gap-1 overflow-auto">
          {violations.map((violation, index) => (
            <li key={index}>
              <span className="font-semibold">
                {violation.index != null && `${violation.index}번 문제 `}
                {FIELD_LABELS[violation.field] ?? violation.field}
              </span>
              <span className="text-muted-foreground">: {violation.reason}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

function isViolation(value: unknown): value is UploadViolation {
  return typeof value === 'object' && value !== null && 'field' in value && 'reason' in value
}
