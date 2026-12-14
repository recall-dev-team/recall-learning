import { api } from './client'

export type StudyRole = 'LEADER' | 'MEMBER'

/** 스터디 정보 (docs/API_SPEC.md "GET /api/studies/{studyId}"). */
export interface StudyDetail {
  id: number
  name: string
  /** 스터디장이 아니면 null입니다. */
  inviteCode: string | null
  members: { nickname: string; role: StudyRole }[]
}

export async function fetchStudy(studyId: number): Promise<StudyDetail> {
  const response = await api.get<StudyDetail>(`/api/studies/${studyId}`)
  return response.data
}

export async function createStudy(name: string): Promise<{ id: number; name: string; inviteCode: string; role: StudyRole }> {
  const response = await api.post('/api/studies', { name })
  return response.data
}

/** 초대 코드의 공백과 대소문자는 서버가 정리하므로 입력한 그대로 보냅니다(docs/DOMAIN_RULES.md "스터디"). */
export async function joinStudy(inviteCode: string): Promise<StudyDetail> {
  const response = await api.post<StudyDetail>('/api/studies/join', { inviteCode })
  return response.data
}
