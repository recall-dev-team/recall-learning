import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

/** 작은 제목과 긴 글(답, 정답, O 기준). 줄바꿈을 그대로 보여 줍니다. */
export function TextBlock({ label, children, mint }: { label: ReactNode; children: string; mint?: boolean }) {
  return (
    <div>
      <p className={cn('mb-1 text-sm font-bold', mint ? 'text-correct' : 'text-primary')}>{label}</p>
      <p className="break-words whitespace-pre-wrap">{children}</p>
    </div>
  )
}
