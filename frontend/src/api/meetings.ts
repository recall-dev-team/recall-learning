import { api } from './client'

/** 모임 (docs/API_SPEC.md "POST /api/studies/{studyId}/meetings"의 201, "GET .../meetings/current"). */
export interface Meeting {
  id: number
  title: string
  meetingDate: string
  status: 'IN_PROGRESS' | 'COMPLETED'
  /** 범위에 든 문제집과 그 문제집에서 범위에 든 문제 수. */
  problemSets: { id: number; title: string; questionCount: number }[]
  totalQuestions: number
}

/** 범위 고르기용 문제집 정보. `remainingQuestionIds`는 아직 어느 모임 범위에도 들지 않은 문제(문제집 안 순서)입니다. */
export interface RangeOption {
  problemSetId: number
  title: string
  questionCount: number
  remainingQuestionIds: number[]
}

/** 모임 진행 현황 (docs/API_SPEC.md "GET /api/meetings/{meetingId}/progress"). */
export interface MeetingProgress {
  meetingId: number
  meetingDate: string
  daysLeft: number
  totalQuestions: number
  me: { completed: number; remainingNew: number }
  members: { nickname: string; completed: number; rate: number }[]
}

export interface MeetingInput {
  title: string
  meetingDate: string
  /** 배열 순서가 범위 안 순서입니다. */
  questionIds: number[]
}

/** 진행 중인 모임. 없으면 null입니다. */
export async function fetchCurrentMeeting(studyId: number): Promise<Meeting | null> {
  const response = await api.get<Meeting | null>(`/api/studies/${studyId}/meetings/current`)
  // 본문이 비어 오면 axios가 빈 문자열을 주므로 null로 맞춥니다.
  return response.data || null
}

export async function fetchRangeOptions(studyId: number, problemSetIds: number[]): Promise<RangeOption[]> {
  if (problemSetIds.length === 0) {
    return []
  }
  const response = await api.get<RangeOption[]>(`/api/studies/${studyId}/meetings/range-options`, {
    params: { problemSetIds: problemSetIds.join(',') },
  })
  return response.data
}

/**
 * 모임의 지금 범위 문제 id(범위 순서). 모임 응답에는 문제집별 개수만 있어서 토론용 `question-stats`에서 id만 꺼냅니다.
 * 범위를 바꿀 때 지금 범위를 다시 고를 수 있게 하려는 것입니다. `range-options`는 지금 모임의 문제도 빼고 줍니다.
 */
export async function fetchRangeQuestionIds(meetingId: number): Promise<number[]> {
  const response = await api.get<{ questionId: number }[]>(`/api/meetings/${meetingId}/question-stats`)
  return response.data.map((stat) => stat.questionId)
}

/**
 * 진행 중인 모임의 범위 문제 id. 문제집 화면에서 이번 범위 문제를 강조하려는 것입니다. 모임이 없으면 빈 집합입니다.
 * 강조는 덧붙이는 정보라 불러오지 못해도 던지지 않고 null을 줍니다. 모임이 없는 것(빈 집합)과 구분하려는 것입니다.
 */
export async function fetchCurrentRangeQuestionIds(studyId: number): Promise<Set<number> | null> {
  try {
    const meeting = await fetchCurrentMeeting(studyId)
    return new Set(meeting ? await fetchRangeQuestionIds(meeting.id) : [])
  } catch {
    return null
  }
}

export async function createMeeting(studyId: number, input: MeetingInput): Promise<Meeting> {
  const response = await api.post<Meeting>(`/api/studies/${studyId}/meetings`, input)
  return response.data
}

/** 바꿀 항목만 보냅니다. `questionIds`를 보내면 범위 전체를 그 목록으로 바꿉니다. */
export async function updateMeeting(meetingId: number, input: Partial<MeetingInput>): Promise<Meeting> {
  const response = await api.patch<Meeting>(`/api/meetings/${meetingId}`, input)
  return response.data
}

export async function fetchMeetingProgress(meetingId: number): Promise<MeetingProgress> {
  const response = await api.get<MeetingProgress>(`/api/meetings/${meetingId}/progress`)
  return response.data
}
