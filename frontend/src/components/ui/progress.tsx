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
      {/*
        채워진 막대는 폭을 바꾸지 않고 transform으로 늘립니다. 레이아웃을 다시 계산하지 않습니다.
        막대를 scaleX로 줄이면 둥근 모서리도 함께 눌려 왼쪽 끝이 납작해집니다. 그래서 막대 폭만 한 둥근 창을
        translateX로 밀어 채운 길이만큼만 보이게 하고, 창 안의 색 띠는 반대로 밀고 줄여 그라데이션이 채운 길이에 맞게 담기게 합니다.
      */}
      <span aria-hidden="true" className="absolute inset-0 overflow-hidden rounded-[inherit]">
        <span
          className="block h-full w-full overflow-hidden rounded-[inherit] motion-safe:animate-knob motion-safe:transition-transform motion-safe:duration-300"
          style={{ transform: `translateX(-${100 - percent}%)` }}
        >
          <ProgressPrimitive.Indicator
            data-slot="progress-indicator"
            className="h-full w-full origin-left bg-progress motion-safe:transition-transform motion-safe:duration-300"
            style={{ transform: `translateX(${100 - percent}%) scaleX(${percent / 100})` }}
          />
        </span>
      </span>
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
