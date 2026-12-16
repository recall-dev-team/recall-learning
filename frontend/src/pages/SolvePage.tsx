import { useParams } from 'react-router'
import { PageHeader } from '@/components/PageHeader'
import { SolveCard } from '@/components/SolveCard'

export function SolvePage() {
  const { questionId } = useParams()

  return (
    <section>
      <PageHeader title="문제 풀기" />
      <div className="page-content mx-auto max-w-2xl">
        <SolveCard key={questionId} questionId={Number(questionId)} />
      </div>
    </section>
  )
}
