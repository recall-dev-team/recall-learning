/** 작은 제목과 긴 글(답, 정답, O 기준). 줄바꿈을 그대로 보여 줍니다. */
export function TextBlock({ label, children }: { label: string; children: string }) {
  return (
    <div>
      <p className="mb-1 text-sm font-bold text-muted-foreground">{label}</p>
      <p className="break-words whitespace-pre-wrap">{children}</p>
    </div>
  )
}
