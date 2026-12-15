import type { ReactNode } from 'react'

interface PageHeaderProps {
  title: string
  /** 제목 위 작은 글씨(날짜, 모임 이름 등). */
  eyebrow?: ReactNode
  /** 오른쪽 주요 버튼. 화면마다 하나만 둡니다. */
  action?: ReactNode
}

/** 화면 제목 줄. 제목 아래 굵은 선으로 본문과 나눕니다. */
export function PageHeader({ title, eyebrow, action }: PageHeaderProps) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-x-6 gap-y-3 border-b-2 border-foreground pb-6">
      <div>
        {eyebrow && <p className="mb-2 text-sm font-bold text-primary">{eyebrow}</p>}
        <h1 className="text-3xl font-extrabold tracking-tight sm:text-4xl">{title}</h1>
      </div>
      {/* 좁아서 한 줄에 안 들어가면 제목 아래로 내려갑니다. */}
      {action && <div className="ml-auto">{action}</div>}
    </div>
  )
}
