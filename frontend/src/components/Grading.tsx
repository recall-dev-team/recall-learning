import type { Attempt, Grade, GradeResult } from '@/api/learning'
import { TextBlock } from '@/components/TextBlock'
import { Button } from '@/components/ui/button'
import { Separator } from '@/components/ui/separator'
import { formatDay } from '@/lib/date'
import { cn } from '@/lib/utils'

export function AnswerReview({ attempt }: { attempt: Attempt }) {
  return (
    <div className="flex flex-col gap-3 sm:gap-4">
      <TextBlock label={`내 답 · ${attempt.confidence === 'CONFIDENT' ? '확신' : '애매'}`}>{attempt.answer}</TextBlock>
      <Separator />
      <TextBlock label="정답" mint>{attempt.modelAnswer}</TextBlock>
      <Separator />
      <TextBlock label="O 기준" mint>{attempt.criterion}</TextBlock>
    </div>
  )
}

interface GradeButtonsProps {
  disabled: boolean
  onGrade: (result: GradeResult) => void
}

export function GradeButtons({ disabled, onGrade }: GradeButtonsProps) {
  return (
    <div className="flex flex-col gap-3 border-t pt-4">
      <p className="font-bold">O 기준을 만족했나요? 채점은 한 번만 할 수 있어요.</p>
      <div className="grid grid-cols-2 gap-3">
        <Button
          variant="choice"
          size="lg"
          className="h-14 border-wrong-border bg-wrong-soft text-wrong hover:bg-wrong-hover active:bg-wrong-hover"
          disabled={disabled}
          onClick={() => onGrade('X')}
        >
          X 틀렸어요
        </Button>
        <Button
          variant="choice"
          size="lg"
          className="h-14 border-correct-border bg-correct-soft text-correct hover:bg-correct-hover active:bg-correct-hover"
          disabled={disabled}
          onClick={() => onGrade('O')}
        >
          O 맞았어요
        </Button>
      </div>
    </div>
  )
}

export function GradeSummary({ result, grade }: { result: GradeResult; grade: Grade | null }) {
  return (
    <div role="status" className="flex flex-wrap items-center gap-x-3 gap-y-1">
      <span
        className={cn(
          'text-xl font-extrabold whitespace-nowrap motion-safe:animate-verdict sm:text-2xl',
          result === 'O' ? 'text-correct' : 'text-wrong',
        )}
      >
        {result === 'O' ? 'O 맞았어요' : 'X 틀렸어요'}
      </span>
      {grade && (
        <p className="ml-auto text-right text-sm font-bold text-review sm:text-base">
          다음 복습: {formatDay(grade.nextReviewDate)}
        </p>
      )}
    </div>
  )
}
