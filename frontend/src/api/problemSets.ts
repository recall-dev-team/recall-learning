import { api } from './client'

/** 문제집 보관함 목록의 한 줄 (docs/API_SPEC.md "GET /api/studies/{studyId}/problem-sets"). */
export interface ProblemSetSummary {
  id: number
  title: string
  uploaderNickname: string
  questionCount: number
  /** 문제가 하나라도 모임 범위에 들어 있으면 true. true면 삭제할 수 없습니다. */
  inUse: boolean
  createdAt: string
}

export async function fetchProblemSets(studyId: number): Promise<ProblemSetSummary[]> {
  const response = await api.get<ProblemSetSummary[]>(`/api/studies/${studyId}/problem-sets`)
  return response.data
}
