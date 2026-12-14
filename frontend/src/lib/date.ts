// 하루의 기준이 한국 시간이므로 브라우저 시간대와 상관없이 한국 날짜로 보여 줍니다.
const dayFormat = new Intl.DateTimeFormat('ko-KR', {
  month: 'long',
  day: 'numeric',
  weekday: 'short',
  timeZone: 'Asia/Seoul',
})

/** `2026-12-16` → `12월 16일 (수)` */
export function formatDay(date: string): string {
  return dayFormat.format(new Date(`${date}T00:00:00+09:00`))
}
