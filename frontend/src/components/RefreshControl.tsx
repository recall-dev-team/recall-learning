import { Button } from '@/components/ui/button'

// 하루의 기준이 한국 시간이므로 불러온 시각도 한국 시간으로 보여 줍니다.
const timeFormat = new Intl.DateTimeFormat('ko-KR', {
  hour: '2-digit',
  minute: '2-digit',
  second: '2-digit',
  hourCycle: 'h23',
  timeZone: 'Asia/Seoul',
})

interface RefreshControlProps {
  loadedAt: Date
  refreshing: boolean
  onRefresh: () => void
}

/** 마지막으로 불러온 시각과 새로고침 버튼. 다른 사람이 바꾼 내용을 다시 불러오는 화면에서 씁니다. */
export function RefreshControl({ loadedAt, refreshing, onRefresh }: RefreshControlProps) {
  return (
    <div className="flex items-center gap-3">
      <span className="text-sm text-muted-foreground tabular-nums">{timeFormat.format(loadedAt)} 기준</span>
      <Button variant="outline" size="sm" onClick={onRefresh} disabled={refreshing}>
        {refreshing ? '불러오는 중...' : '새로고침'}
      </Button>
    </div>
  )
}
