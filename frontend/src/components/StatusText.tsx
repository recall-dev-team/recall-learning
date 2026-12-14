import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

const TONES = {
  brand: 'text-primary',
  correct: 'text-correct',
  wrong: 'text-wrong',
  caution: 'text-caution',
  review: 'text-review',
  muted: 'text-muted-foreground',
} as const

interface StatusTextProps {
  tone: keyof typeof TONES
  children: ReactNode
}

/**
 * 목록 오른쪽의 짧은 상태 글씨(확신 오답, 기한 지남, 사용 중 등). 배경 있는 배지 대신 색 글씨로만 표시해
 * 한 화면에 강조가 몰리지 않게 합니다. 강하게 눈에 띄어야 할 때만 `Badge`를 씁니다.
 */
export function StatusText({ tone, children }: StatusTextProps) {
  return <span className={cn('text-sm font-bold whitespace-nowrap', TONES[tone])}>{children}</span>
}
