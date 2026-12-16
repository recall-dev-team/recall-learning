import * as React from "react"
import { cn } from "cn"
import { Progress as ProgressPrimitive } from "radix-ui"

function Progress({
  className,
  value,
  tone = "default",
  ...props
}: React.ComponentProps<typeof ProgressPrimitive.Root> & { tone?: "default" | "personal" }) {
  return (
    <ProgressPrimitive.Root
      data-slot="progress"
      className={cn(
        "h-2.5 w-full rounded-full bg-progress-track",
        tone === "personal" && "personal-progress",
        className
      )}
      value={value}
      {...props}
    >
      <ProgressPrimitive.Indicator
        data-slot="progress-indicator"
        className="relative h-full rounded-[inherit] bg-progress motion-safe:animate-fill motion-safe:transition-[width] motion-safe:duration-300"
        style={{ width: `${value ?? 0}%` }}
      />
    </ProgressPrimitive.Root>
  )
}

export { Progress }
