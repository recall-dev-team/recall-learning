import { useParams } from 'react-router'
import { PageHeader } from '@/components/PageHeader'
import { SolveCard } from '@/components/SolveCard'

export function AttemptPage() {
  const { attemptId } = useParams()

  return (
    <section>
      <PageHeader title="채점" />
      <div className="page-content mx-auto max-w-2xl">
        <SolveCard key={attemptId} attemptId={Number(attemptId)} />
      </div>
    </section>
  )
}
