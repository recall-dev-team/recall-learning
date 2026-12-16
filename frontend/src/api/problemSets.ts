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

/** 문제집 상세. 정답과 O 기준은 오지 않습니다. */
export interface ProblemSetDetail {
  id: number
  title: string
  uploaderNickname: string
  questions: { id: number; order: number; question: string }[]
}

/** 문제집 만들기 안내. `example`은 그대로 올릴 수 있는 업로드 본문입니다. */
export interface ProblemSetGuide {
  prompt: string
  format: string
  example: unknown
}

/** 업로드가 400 `INVALID_PROBLEM_SET`일 때 `details`의 한 줄. `index`는 1부터 센 문제 번호이고, 문제집 전체에 대한 것이면 없습니다. */
export interface UploadViolation {
  index: number | null
  field: string
  reason: string
}

export async function fetchProblemSets(studyId: number): Promise<ProblemSetSummary[]> {
  const response = await api.get<ProblemSetSummary[]>(`/api/studies/${studyId}/problem-sets`)
  return response.data
}

export async function fetchProblemSet(setId: number): Promise<ProblemSetDetail> {
  const response = await api.get<ProblemSetDetail>(`/api/problem-sets/${setId}`)
  return response.data
}

/** 문제 id로 찾는 질문과 문제집 안 번호. */
export interface QuestionInfo {
  question: string
  problemSetTitle: string
  order: number
}

/**
 * 스터디에서 모임 범위에 쓰인 문제집의 질문을 문제 id로 찾을 수 있게 모읍니다.
 * 오늘의 학습 응답에는 질문이 없어서, 목록이 어떤 문제인지 보이도록 문제집 상세를 함께 받습니다.
 * 오늘의 학습에 나오는 문제는 모두 범위에 든 문제라 `inUse`인 문제집만 받습니다.
 */
export async function fetchQuestionIndex(studyId: number): Promise<Map<number, QuestionInfo>> {
  const summaries = await fetchProblemSets(studyId)
  const details = await Promise.all(summaries.filter((set) => set.inUse).map((set) => fetchProblemSet(set.id)))
  const index = new Map<number, QuestionInfo>()
  for (const set of details) {
    for (const item of set.questions) {
      index.set(item.id, { question: item.question, problemSetTitle: set.title, order: item.order })
    }
  }
  return index
}

export async function fetchProblemSetGuide(): Promise<ProblemSetGuide> {
  const response = await api.get<ProblemSetGuide>('/api/guides/problem-set')
  return response.data
}

/**
 * 고른 JSON 파일의 내용을 그대로 본문으로 보냅니다. 형식 검사(JSON 문법, 필수 항목, 개수, 크기)는 서버가 한 곳에서 하고,
 * 화면은 실패 응답의 `details`를 보여 줍니다.
 */
export async function uploadProblemSet(studyId: number, json: string): Promise<{ id: number; title: string; questionCount: number }> {
  const response = await api.post(`/api/studies/${studyId}/problem-sets`, json, {
    // axios가 문자열을 다시 JSON으로 감싸지 않도록 그대로 보냅니다.
    transformRequest: [(data: string) => data],
  })
  return response.data
}

export async function deleteProblemSet(setId: number): Promise<void> {
  await api.delete(`/api/problem-sets/${setId}`)
}
