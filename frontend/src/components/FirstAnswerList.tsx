import type { FirstAnswers } from '@/api/learning'
import { StatusText } from '@/components/StatusText'
import { Empty } from '@/components/StatusView'
import { TextBlock } from '@/components/TextBlock'
import { Badge } from '@/components/ui/badge'

/** 지금의 O 기준과 구성원의 첫 답변 목록. 첫 답변 비교 화면과 토론 화면의 팝업이 함께 씁니다. */
export function FirstAnswerList({ firstAnswers }: { firstAnswers: FirstAnswers }) {
  const { currentCriterion, answers } = firstAnswers

  return (
    <>
      <TextBlock label="지금의 O 기준">{currentCriterion}</TextBlock>
      {answers.length === 0 ? (
        <Empty title="아직 비교할 답이 없어요" />
      ) : (
        <ul className="divide-y border-y">
          {answers.map((item, index) => (
            // 응답에 id가 없고 순서가 화면에서 바뀌지 않으므로 위치를 key로 씁니다.
            <li key={index} className="flex flex-col gap-2 py-4">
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
    </>
  )
}
