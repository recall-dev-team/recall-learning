import { api } from './client'

/** 토론 후보 사유 (docs/DOMAIN_RULES.md "토론과 모임 완료"). */
export type CandidateReason = 'CONFIDENT_WRONG' | 'SPLIT' | 'LOW_CORRECT_RATE'

/** 범위 문제 하나의 첫 풀이 통계 (docs/API_SPEC.md "GET /api/meetings/{meetingId}/question-stats"). */
export interface QuestionStat {
  questionId: number
  question: string
  firstAttempts: number
  oCount: number
  xCount: number
  /** `oCount ÷ firstAttempts`. 첫 풀이가 없으면 0입니다. */
  correctRate: number
  confidentWrong: number
}

export interface Candidate extends QuestionStat {
  reasons: CandidateReason[]
}

/** 안건 하나. 문제 내용은 없으니 통계의 `question`과 `questionId`로 잇습니다. */
export interface AgendaItem {
  questionId: number
  /** 안건을 확정할 때 저장한 통계. */
  snapshot: { firstAttempts: number; correctRate: number; confidentWrong: number; reasons: CandidateReason[] }
  /** 토론 결과. O 기준 자체는 오지 않고 바꿨는지만 옵니다. */
  result: { conclusion: string; criterionChanged: boolean } | null
}

export interface AgendaResultInput {
  conclusion: string
  /** 보내지 않으면 기준을 바꾸지 않고, 이 안건에서 바꿨던 기준이 있으면 처음 기준으로 되돌립니다. */
  newCriterion?: string
}

export interface AgendaResult {
  questionId: number
  conclusion: string
  criterionChanged: boolean
  criterion: string
}

export interface MeetingCompletion {
  meetingId: number
  status: 'COMPLETED'
  completedAt: string
  /** 안건 문제마다 공동 복습일이 당겨진 인원. */
  rescheduled: { questionId: number; affectedMembers: number }[]
}

export async function fetchQuestionStats(meetingId: number): Promise<QuestionStat[]> {
  const response = await api.get<QuestionStat[]>(`/api/meetings/${meetingId}/question-stats`)
  return response.data
}

export async function fetchCandidates(meetingId: number): Promise<Candidate[]> {
  const response = await api.get<Candidate[]>(`/api/meetings/${meetingId}/candidates`)
  return response.data
}

export async function fetchAgenda(meetingId: number): Promise<AgendaItem[]> {
  const response = await api.get<AgendaItem[]>(`/api/meetings/${meetingId}/agenda`)
  return response.data
}

/** 안건 전체를 이 목록으로 바꿉니다. */
export async function confirmAgenda(meetingId: number, questionIds: number[]): Promise<AgendaItem[]> {
  const response = await api.put<AgendaItem[]>(`/api/meetings/${meetingId}/agenda`, { questionIds })
  return response.data
}

/** 토론 결과를 통째로 바꿉니다. */
export async function saveAgendaResult(
  meetingId: number,
  questionId: number,
  input: AgendaResultInput,
): Promise<AgendaResult> {
  const response = await api.put<AgendaResult>(`/api/meetings/${meetingId}/agenda/${questionId}/result`, input)
  return response.data
}

export async function completeMeeting(meetingId: number): Promise<MeetingCompletion> {
  const response = await api.post<MeetingCompletion>(`/api/meetings/${meetingId}/complete`)
  return response.data
}
