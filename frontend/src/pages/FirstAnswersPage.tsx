import { useNavigate, useParams } from 'react-router'
import { FirstAnswersDialogContent } from '@/components/FirstAnswersDialog'
import { Dialog } from '@/components/ui/dialog'

/** 기존 비교 주소로 직접 들어온 경우에는 팝업을 닫으면 오늘의 학습으로 돌아갑니다. */
export function FirstAnswersPage() {
  const { questionId } = useParams()
  const navigate = useNavigate()

  return (
    <Dialog
      key={questionId}
      defaultOpen
      onOpenChange={(open) => {
        if (!open) void navigate('/', { replace: true })
      }}
    >
      <FirstAnswersDialogContent questionId={Number(questionId)} />
    </Dialog>
  )
}
