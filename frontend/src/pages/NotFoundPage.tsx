import { Link } from 'react-router'
import { Button } from '@/components/ui/button'

export function NotFoundPage() {
  return (
    <main className="flex min-h-svh flex-col items-center justify-center gap-4">
      <p className="text-lg font-bold">없는 화면입니다.</p>
      <Button asChild variant="outline">
        <Link to="/">처음으로</Link>
      </Button>
    </main>
  )
}
