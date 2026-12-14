import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <main className="page-message">
      <p>없는 화면입니다.</p>
      <Link to="/">처음으로</Link>
    </main>
  )
}
