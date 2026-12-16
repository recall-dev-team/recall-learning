import * as React from "react"
import { cn } from "cn"
import { Progress as ProgressPrimitive } from "radix-ui"

function Progress({
  className,
  value,
  tone = "default",
  ...props
}: React.ComponentProps<typeof ProgressPrimitive.Root> & { tone?: "default" | "personal" }) {
  const percent = Math.min(100, Math.max(0, value ?? 0))
  return (
    <ProgressPrimitive.Root
      data-slot="progress"
      className={cn(
        "relative h-2.5 w-full rounded-full bg-progress-track",
        tone === "personal" && "personal-progress",
        className
      )}
      value={value}
      {...props}
    >
      {/* 채워진 막대는 폭을 바꾸지 않고 transform(scaleX)으로 늘립니다. 레이아웃을 다시 계산하지 않습니다. */}
      <ProgressPrimitive.Indicator
        data-slot="progress-indicator"
        className="h-full w-full origin-left rounded-[inherit] bg-progress motion-safe:animate-fill motion-safe:transition-transform motion-safe:duration-300"
        style={{ transform: `scaleX(${percent / 100})` }}
      />
      {/* 끝의 동그란 손잡이는 막대 폭만 한 띠를 translateX로 밀어, 오른쪽 끝에 놓인 손잡이가 막대 끝을 따라가게 합니다. */}
      {tone === "personal" && (
        <span
          aria-hidden="true"
          data-slot="progress-knob"
          data-state={percent >= 100 ? "complete" : "loading"}
          className="pointer-events-none absolute inset-y-0 left-0 w-full motion-safe:animate-knob motion-safe:transition-transform motion-safe:duration-300"
          style={{ transform: `translateX(-${100 - percent}%)` }}
        />
      )}
    </ProgressPrimitive.Root>
  )
}

export { Progress }
