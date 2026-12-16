import type { ReactNode } from 'react'
import { ChatIllustration } from '@/components/ChatIllustration'
import { cn } from '@/lib/utils'

interface PageHeaderProps {
  title: string
  /** 제목 위 작은 글씨(날짜, 모임 이름 등). */
  eyebrow?: ReactNode
  /** 오른쪽 주요 버튼. 화면마다 하나만 둡니다. */
  action?: ReactNode
  illustrated?: boolean
}

/** 보조 문구가 없어도 한 줄을 확보해 제목과 본문 시작 위치를 맞춥니다. 긴 문구는 줄바꿈합니다. */
export function PageHeader({ title, eyebrow, action, illustrated }: PageHeaderProps) {
  return (
    <div className="grid grid-cols-[minmax(0,1fr)_auto] grid-rows-[minmax(1.25rem,auto)_auto] items-center gap-y-1 pb-4 sm:gap-y-2 sm:pb-6">
      {eyebrow && (
        <div className={cn(
          'text-[13px] leading-5 font-semibold wrap-anywhere break-keep text-primary sm:text-sm',
          !illustrated && 'col-span-full',
        )}>
          {eyebrow}
        </div>
      )}
      <h1 className="col-start-1 row-start-2 text-[27px] leading-9 font-extrabold wrap-anywhere break-keep sm:text-[32px] sm:leading-10">
        {title}
      </h1>
      {illustrated && <ChatIllustration className="col-start-2 row-span-2 row-start-1 ml-3 w-24 sm:mr-4 sm:w-[154px]" />}
      {action && <div className="col-start-2 row-start-2 -my-0.5 ml-3 sm:my-0">{action}</div>}
    </div>
  )
}
