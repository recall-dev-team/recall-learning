import { Link } from 'react-router'
import { Button } from '@/components/ui/button'

export function NotFoundPage() {
  return (
    <main className="flex min-h-svh flex-col items-center justify-center gap-4">
      <p className="text-xl font-extrabold">페이지를 찾을 수 없어요.</p>
      <Button asChild variant="outline">
        <Link to="/">처음으로</Link>
      </Button>
    </main>
  )
}
