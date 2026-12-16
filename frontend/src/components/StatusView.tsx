import type { ReactNode } from 'react'
import { ChatIllustration } from '@/components/ChatIllustration'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { toApiError } from '@/api/errors'

/** 목록을 불러오는 동안 보여 줍니다. */
export function Loading({ rows = 3 }: { rows?: number }) {
  return (
    <div className="flex flex-col gap-3 py-6" aria-busy="true" aria-label="불러오는 중">
      {Array.from({ length: rows }, (_, index) => (
        <Skeleton key={index} className="h-12 w-full" />
      ))}
    </div>
  )
}

interface EmptyProps {
  illustrated?: boolean
  title: string
  description?: string
  action?: ReactNode
}

/** 보여 줄 데이터가 없을 때. 다음에 할 일을 버튼으로 둡니다. */
export function Empty({ title, description, action, illustrated }: EmptyProps) {
  return (
    <div className="page-content flex flex-col items-center gap-2 card-surface px-5 py-10 text-center">
      {illustrated && <ChatIllustration className="mb-5 w-60 max-w-full" />}
      <p className="text-xl font-extrabold">{title}</p>
      {description && <p className="text-sm text-muted-foreground">{description}</p>}
      {action && <div className="mt-3">{action}</div>}
    </div>
  )
}

interface ErrorStateProps {
  error: unknown
  onRetry?: () => void
}

/** 요청이 실패했을 때. 서버의 `message`를 그대로 보여 줍니다 (docs/CONVENTIONS.md "프론트엔드"). */
export function ErrorState({ error, onRetry }: ErrorStateProps) {
  return (
    <div role="alert" className="page-content flex flex-col items-center gap-3 card-surface px-5 py-10 text-center">
      <p className="font-bold text-wrong">{toApiError(error).message}</p>
      {onRetry && (
        <Button variant="outline" onClick={onRetry}>
          다시 시도
        </Button>
      )}
    </div>
  )
}
