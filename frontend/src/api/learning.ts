import { api } from './client'

/** 개인 학습 API (docs/API_SPEC.md "개인 학습"). 날짜는 `2026-12-16` 형식의 한국 날짜입니다. */
export type Confidence = 'CONFIDENT' | 'UNSURE'
export type GradeResult = 'O' | 'X'

export interface TodayLearning {
  date: string
  /** 진행 중인 모임이 없으면 meeting, newLearning이 null입니다. */
  meeting: { id: number; title: string; meetingDate: string; daysLeft: number } | null
  newLearning: {
    remaining: number
    /** 모임 당일이거나 지났으면 null. */
    recommendedToday: number | null
    doneToday: number
    items: { questionId: number; problemSetTitle: string; order: number }[]
  } | null
  carryOver: {
    remaining: number
    items: { questionId: number; problemSetTitle: string; meetingTitle: string }[]
  }
  review: {
    dueCount: number
    limit: number
    items: { questionId: number; reason: 'CONFIDENT_WRONG' | 'OVERDUE' | 'DUE_TODAY'; dueDate: string }[]
  }
  unfinishedAttempts: { attemptId: number; questionId: number }[]
}

export interface QuestionToSolve {
  questionId: number
  question: string
  type: 'NEW' | 'REVIEW'
  unfinishedAttemptId: number | null
}

export interface SubmittedAttempt {
  attemptId: number
  status: 'SUBMITTED'
  isFirst: boolean
  modelAnswer: string
  criterion: string
}

export interface Attempt {
  attemptId: number
  questionId: number
  answer: string
  confidence: Confidence
  modelAnswer: string
  /** 제출 당시 저장한 O 기준. */
  criterion: string
  status: 'SUBMITTED' | 'GRADED'
  result: GradeResult | null
}

export interface Grade {
  attemptId: number
  result: GradeResult
  step: number
  nextReviewDate: string
}

export interface FirstAnswers {
  questionId: number
  currentCriterion: string
  answers: {
    answer: string
    confidence: Confidence
    result: GradeResult
    criterionAtThatTime: string
    mine: boolean
  }[]
}

export async function fetchTodayLearning(newLimit?: number): Promise<TodayLearning> {
  const response = await api.get<TodayLearning>('/api/learning/today', { params: { newLimit } })
  return response.data
}

export async function fetchQuestion(questionId: number): Promise<QuestionToSolve> {
  const response = await api.get<QuestionToSolve>(`/api/learning/questions/${questionId}`)
  return response.data
}

export async function submitAttempt(
  questionId: number,
  answer: string,
  confidence: Confidence,
): Promise<SubmittedAttempt> {
  const response = await api.post<SubmittedAttempt>(`/api/learning/questions/${questionId}/attempts`, {
    answer,
    confidence,
  })
  return response.data
}

export async function fetchAttempt(attemptId: number): Promise<Attempt> {
  const response = await api.get<Attempt>(`/api/attempts/${attemptId}`)
  return response.data
}

export async function gradeAttempt(attemptId: number, result: GradeResult): Promise<Grade> {
  const response = await api.post<Grade>(`/api/attempts/${attemptId}/grade`, { result })
  return response.data
}

export async function fetchFirstAnswers(questionId: number): Promise<FirstAnswers> {
  const response = await api.get<FirstAnswers>(`/api/learning/questions/${questionId}/first-answers`)
  return response.data
}
