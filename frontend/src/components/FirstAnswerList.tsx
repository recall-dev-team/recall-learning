import type { ReactNode } from 'react'
import type { FirstAnswers } from '@/api/learning'
import { StatusText } from '@/components/StatusText'
import { Empty } from '@/components/StatusView'
import { TextBlock } from '@/components/TextBlock'

type Answer = FirstAnswers['answers'][number]

/**
 * 비교할 문제와 기준은 한 카드에, 내 첫 답과 다른 구성원의 첫 답은 각각 다음 카드에 모읍니다.
 * 내 답을 찾지 않고 바로 견줄 수 있게 위에 따로 둡니다. 다른 구성원의 답은 응답 순서 그대로입니다.
 */
export function FirstAnswerList({ question, firstAnswers }: { question: ReactNode; firstAnswers: FirstAnswers }) {
  const { currentCriterion, answers } = firstAnswers
  const mine = answers.filter((item) => item.mine)
  const others = answers.filter((item) => !item.mine)

  return (
    <div className="space-y-5">
      <div className="card-surface min-w-0 p-4 sm:p-6 flex flex-col gap-4 sm:gap-5">
        {question}
        <TextBlock label="지금의 O 기준" mint>{currentCriterion}</TextBlock>
      </div>
      {answers.length === 0 ? (
        <Empty title="아직 비교할 답이 없어요" />
      ) : (
        <>
          <p className="text-sm text-muted-foreground">정답을 보기 전에 처음 낸 답이에요. 이름은 보여 주지 않아요.</p>
          {mine.length > 0 && <AnswerSection title="내 첫 답" answers={mine} currentCriterion={currentCriterion} />}
          {others.length > 0 ? (
            <AnswerSection
              title={`다른 사람 첫 답 ${others.length}개`}
              answers={others}
              currentCriterion={currentCriterion}
            />
          ) : (
            <Empty title="아직 다른 사람의 답이 없어요" />
          )}
        </>
      )}
    </div>
  )
}

function AnswerSection({ title, answers, currentCriterion }: { title: string; answers: Answer[]; currentCriterion: string }) {
  return (
    <section className="space-y-2">
      <h3 className="text-sm font-bold text-primary">{title}</h3>
      <ul className="divide-y card-surface px-4 sm:px-6">
        {answers.map((item, index) => (
          // 응답에 id가 없고 순서가 화면에서 바뀌지 않으므로 위치를 key로 씁니다.
          <li key={index} className="flex flex-col gap-2 py-4 sm:py-6">
            <div className="flex items-center gap-3">
              <StatusText tone={item.result === 'O' ? 'correct' : 'wrong'}>{item.result}</StatusText>
              <StatusText tone="muted">{item.confidence === 'CONFIDENT' ? '확신' : '애매'}</StatusText>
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
    </section>
  )
}
