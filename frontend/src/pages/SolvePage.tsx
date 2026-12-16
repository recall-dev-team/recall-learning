import { useNavigate, useParams } from 'react-router'
import { PageHeader } from '@/components/PageHeader'
import { SolveCard } from '@/components/SolveCard'

export function SolvePage() {
  const { questionId } = useParams()
  const navigate = useNavigate()

  return (
    <section>
      <PageHeader title="문제 풀기" />
      <div className="page-content mx-auto max-w-2xl">
        {/* 제출하면 주소를 그 풀이로 바꿉니다. 그대로 두면 채점 뒤 새로고침하거나 돌아왔을 때 빈 답 칸이 다시 나와,
            예정일 전에 다시 풀게 됩니다. */}
        <SolveCard
          key={questionId}
          questionId={Number(questionId)}
          onAttemptSaved={(attemptId) => navigate(`/attempts/${attemptId}`, { replace: true })}
        />
      </div>
    </section>
  )
}
