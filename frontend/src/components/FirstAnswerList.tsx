import type { ReactNode } from 'react'
import type { FirstAnswers } from '@/api/learning'
import { StatusText } from '@/components/StatusText'
import { Empty } from '@/components/StatusView'
import { TextBlock } from '@/components/TextBlock'
import { Badge } from '@/components/ui/badge'

/** 비교할 문제와 기준은 한 카드에, 구성원의 첫 답변은 다음 카드에 모읍니다. */
export function FirstAnswerList({ question, firstAnswers }: { question: ReactNode; firstAnswers: FirstAnswers }) {
  const { currentCriterion, answers } = firstAnswers

  return (
    <div className="space-y-5">
      <div className="card-surface min-w-0 p-4 sm:p-6 flex flex-col gap-4 sm:gap-5">
        {question}
        <TextBlock label="지금의 O 기준" mint>{currentCriterion}</TextBlock>
      </div>
      {answers.length === 0 ? (
        <Empty title="아직 비교할 답이 없어요" />
      ) : (
        <ul className="divide-y card-surface px-4 sm:px-6">
          {answers.map((item, index) => (
            // 응답에 id가 없고 순서가 화면에서 바뀌지 않으므로 위치를 key로 씁니다.
            <li key={index} className="flex flex-col gap-2 py-4 sm:py-6">
              <div className="flex items-center gap-3">
                <StatusText tone={item.result === 'O' ? 'correct' : 'wrong'}>{item.result}</StatusText>
                <StatusText tone="muted">{item.confidence === 'CONFIDENT' ? '확신' : '애매'}</StatusText>
                {item.mine && <Badge variant="secondary">내 답</Badge>}
              </div>
              <p className="break-words whitespace-pre-wrap">{item.answer}</p>
              {item.criterionAtThatTime !== currentCriterion && (
                <p className="text-sm break-words whitespace-pre-wrap text-muted-foreground">
                  풀 때의 O 기준: {item.criterionAtThatTime}
                </p>
              )}
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
