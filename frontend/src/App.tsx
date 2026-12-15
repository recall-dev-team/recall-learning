import { BrowserRouter, Route, Routes } from 'react-router'
import { AuthProvider } from './auth/AuthProvider'
import { RequireAuth } from './auth/RequireAuth'
import { Layout } from './components/Layout'
import { AccountPage } from './pages/AccountPage'
import { AttemptPage } from './pages/AttemptPage'
import { DiscussionPage } from './pages/DiscussionPage'
import { FirstAnswersPage } from './pages/FirstAnswersPage'
import { LoginPage } from './pages/LoginPage'
import { LoginSuccessPage } from './pages/LoginSuccessPage'
import { MeetingFormPage } from './pages/MeetingFormPage'
import { MeetingPage } from './pages/MeetingPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { ProblemSetDetailPage } from './pages/ProblemSetDetailPage'
import { ProblemSetUploadPage } from './pages/ProblemSetUploadPage'
import { ProblemSetsPage } from './pages/ProblemSetsPage'
import { SolvePage } from './pages/SolvePage'
import { StudyPage } from './pages/StudyPage'
import { TodayPage } from './pages/TodayPage'

/**
 * 화면 주소 목록. 로그인이 필요한 화면은 RequireAuth 아래에 둡니다.
 * `/login`, `/login/success`는 백엔드가 소셜 로그인 뒤 돌려보내는 주소라 바꾸지 않습니다 (docs/API_SPEC.md "인증").
 */
export default function App() {
  return (
    <BrowserRouter>
      <AuthProvider>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/login/success" element={<LoginSuccessPage />} />
          <Route element={<RequireAuth />}>
            <Route element={<Layout />}>
              <Route index element={<TodayPage />} />
              <Route path="questions/:questionId" element={<SolvePage />} />
              <Route path="questions/:questionId/first-answers" element={<FirstAnswersPage />} />
              <Route path="attempts/:attemptId" element={<AttemptPage />} />
              <Route path="problem-sets" element={<ProblemSetsPage />} />
              <Route path="problem-sets/new" element={<ProblemSetUploadPage />} />
              <Route path="problem-sets/:setId" element={<ProblemSetDetailPage />} />
              <Route path="study" element={<StudyPage />} />
              <Route path="account" element={<AccountPage />} />
              <Route path="meeting" element={<MeetingPage />} />
              <Route path="meeting/new" element={<MeetingFormPage mode="create" />} />
              <Route path="meeting/edit" element={<MeetingFormPage mode="edit" />} />
              <Route path="meeting/discussion" element={<DiscussionPage />} />
            </Route>
          </Route>
          <Route path="*" element={<NotFoundPage />} />
        </Routes>
      </AuthProvider>
    </BrowserRouter>
  )
}
