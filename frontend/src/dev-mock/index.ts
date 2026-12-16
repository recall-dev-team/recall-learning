/**
 * 화면 비교용 임시 가짜 데이터 모드(#141). 비교가 끝나면 이 폴더와 main.tsx의 import 한 줄을 지웁니다.
 *
 * - 주소에 `?mock=1`을 붙이면 켜지고(탭 안에서 유지), `?mock=0`이면 꺼집니다.
 * - 켜면 axios가 서버 대신 이 파일의 가짜 응답을 씁니다. 서버와 DB에는 아무것도 보내지 않고 기록이 남지 않습니다.
 * - 새로고침하면 처음 상태로 돌아갑니다.
 * - 켜지 않으면 아무 일도 하지 않습니다.
 */
import axios, { AxiosError, type AxiosAdapter, type InternalAxiosRequestConfig } from 'axios'
import { api } from '@/api/client'

const FLAG_KEY = 'recall-dev-mock'

function isEnabled(): boolean {
  const fromUrl = new URLSearchParams(window.location.search).get('mock')
  if (fromUrl === '1') window.sessionStorage.setItem(FLAG_KEY, '1')
  if (fromUrl === '0') window.sessionStorage.removeItem(FLAG_KEY)
  return window.sessionStorage.getItem(FLAG_KEY) === '1'
}

interface Question {
  text: string
  set: string
  order: number
  model: string
  criterion: string
}

const QUESTIONS: Record<number, Question> = {
  11: {
    text: 'TCP와 UDP의 차이를 설명하세요.',
    set: '네트워크',
    order: 2,
    model: 'TCP는 연결 지향이고 순서와 재전송을 보장한다. UDP는 비연결이고 보장하지 않는 대신 빠르다.',
    criterion: '신뢰성 보장 여부와 연결 방식의 차이를 모두 설명하면 O.',
  },
  12: {
    text: 'TCP 3-way handshake 과정을 설명하세요.',
    set: '네트워크',
    order: 3,
    model: 'SYN, SYN+ACK, ACK 세 번의 교환으로 양쪽의 순서 번호를 동기화하고 연결을 만든다.',
    criterion: '세 단계의 이름과 목적을 말하면 O.',
  },
  13: {
    text: '프로세스와 스레드의 차이는 무엇인가요?',
    set: '운영체제',
    order: 1,
    model: '프로세스는 독립된 메모리 공간을 가진 실행 단위이고, 스레드는 프로세스 안에서 메모리를 공유하는 실행 흐름이다.',
    criterion: '메모리 공유 여부를 포함해 설명하면 O.',
  },
  14: {
    text: '교착 상태(deadlock)가 생기는 네 가지 조건을 말해 보세요.',
    set: '운영체제',
    order: 2,
    model: '상호 배제, 점유와 대기, 비선점, 순환 대기가 모두 성립할 때 생긴다.',
    criterion: '네 조건 중 세 가지 이상을 맞게 말하면 O.',
  },
  21: {
    text: 'HTTP와 HTTPS의 차이는 무엇인가요?',
    set: '네트워크',
    order: 1,
    model: 'HTTPS는 TLS로 통신을 암호화하고 서버를 인증한다. HTTP는 평문으로 주고받는다.',
    criterion: '암호화와 서버 인증을 모두 말하면 O.',
  },
  22: {
    text: '인덱스가 조회를 빠르게 하는 이유를 설명하세요.',
    set: '데이터베이스',
    order: 4,
    model: '정렬된 자료구조(B-Tree 등)로 전체를 훑지 않고 원하는 위치를 바로 찾기 때문이다.',
    criterion: '전체 탐색을 피한다는 점을 설명하면 O.',
  },
  31: {
    text: '시스템 콜이 필요한 이유는 무엇인가요?',
    set: '운영체제',
    order: 5,
    model: '사용자 프로그램이 커널이 보호하는 자원(파일, 장치)에 안전하게 접근하기 위해서다.',
    criterion: '보호된 자원 접근을 이유로 들면 O.',
  },
  32: {
    text: '정규화를 하는 이유를 설명하세요.',
    set: '데이터베이스',
    order: 1,
    model: '중복을 줄여 갱신 이상을 막고 데이터 일관성을 지키기 위해서다.',
    criterion: '중복 제거와 이상 방지를 말하면 O.',
  },
  33: {
    text: '캐시 일관성 문제는 언제 생기나요?',
    set: '운영체제',
    order: 3,
    model: '여러 코어가 같은 데이터를 각자 캐시에 두고 한쪽이 바꿨을 때 다른 쪽이 옛 값을 볼 때 생긴다.',
    criterion: '여러 캐시가 같은 데이터를 가진 상황을 설명하면 O.',
  },
}

const REVIEW_REASONS: Record<number, 'CONFIDENT_WRONG' | 'OVERDUE' | 'DUE_TODAY'> = {
  31: 'CONFIDENT_WRONG',
  32: 'OVERDUE',
  33: 'DUE_TODAY',
}

interface MockState {
  newIds: number[]
  carryIds: number[]
  reviewIds: number[]
  doneToday: number
  attempts: Map<number, { questionId: number; answer: string; confidence: string; result: 'O' | 'X' | null }>
  openAttemptByQuestion: Map<number, number>
  nextAttemptId: number
}

function freshState(): MockState {
  return {
    newIds: [11, 12, 13, 14],
    carryIds: [21, 22],
    reviewIds: [31, 32, 33],
    doneToday: 1,
    attempts: new Map(),
    openAttemptByQuestion: new Map(),
    nextAttemptId: 100,
  }
}

const state = freshState()

function today() {
  const unfinished = [...state.attempts.entries()]
    .filter(([, a]) => a.result === null)
    .map(([attemptId, a]) => ({ attemptId, questionId: a.questionId }))
  return {
    date: '2026-12-16',
    meeting: { id: 1, title: '2회차 모임', meetingDate: '2026-12-19', daysLeft: 3 },
    newLearning: {
      remaining: state.newIds.length + 8,
      recommendedToday: 3,
      doneToday: state.doneToday,
      items: state.newIds.map((id) => ({ questionId: id, problemSetTitle: QUESTIONS[id].set, order: QUESTIONS[id].order })),
    },
    carryOver: {
      remaining: state.carryIds.length,
      items: state.carryIds.map((id) => ({ questionId: id, problemSetTitle: QUESTIONS[id].set, meetingTitle: '1회차 모임' })),
    },
    review: {
      dueCount: state.reviewIds.length,
      limit: 20,
      items: state.reviewIds.map((id) => ({ questionId: id, reason: REVIEW_REASONS[id], dueDate: '2026-12-16' })),
    },
    unfinishedAttempts: unfinished,
  }
}

const STATS = [
  { questionId: 11, question: 'TCP와 UDP의 차이를 설명하세요', firstAttempts: 3, oCount: 1, xCount: 2, correctRate: 0.33, confidentWrong: 2 },
  { questionId: 12, question: 'HTTP와 HTTPS의 차이를 설명하세요', firstAttempts: 3, oCount: 2, xCount: 1, correctRate: 0.67, confidentWrong: 0 },
  { questionId: 13, question: '프로세스와 스레드의 차이를 설명하세요', firstAttempts: 3, oCount: 1, xCount: 2, correctRate: 0.33, confidentWrong: 1 },
  { questionId: 14, question: '교착 상태가 생기는 조건을 설명하세요', firstAttempts: 3, oCount: 3, xCount: 0, correctRate: 1, confidentWrong: 0 },
]

const AGENDA = [
  { questionId: 11, snapshot: { firstAttempts: 3, correctRate: 0.33, confidentWrong: 2, reasons: ['CONFIDENT_WRONG', 'LOW_CORRECT_RATE'] }, result: { conclusion: '연결 지향과 비연결 지향으로 나눠 설명하기로 했어요.', criterionChanged: true } },
  { questionId: 13, snapshot: { firstAttempts: 3, correctRate: 0.33, confidentWrong: 1, reasons: ['LOW_CORRECT_RATE'] }, result: null },
]

function questionType(id: number): 'NEW' | 'REVIEW' {
  return state.reviewIds.includes(id) ? 'REVIEW' : 'NEW'
}

function body(config: InternalAxiosRequestConfig): Record<string, unknown> {
  if (typeof config.data === 'string' && config.data) return JSON.parse(config.data) as Record<string, unknown>
  return {}
}

/** [상태 코드, 본문]. 없는 경로는 404. */
function route(config: InternalAxiosRequestConfig): [number, unknown] {
  const method = (config.method ?? 'get').toLowerCase()
  const path = (config.url ?? '').split('?')[0]
  const seg = path.split('/')

  if (path === '/api/auth/refresh') return [200, { accessToken: 'mock', expiresIn: 900 }]
  if (path === '/api/users/me') {
    return [200, { id: 1, nickname: '테스트', provider: 'GOOGLE', study: { id: 1, name: 'CS 면접 스터디', role: 'LEADER' } }]
  }
  if (path === '/api/learning/today') return [200, today()]
  if (path === '/api/studies/1') {
    return [
      200,
      {
        id: 1,
        name: 'CS 면접 스터디',
        inviteCode: 'AB12CD34',
        members: [
          { nickname: '하은', role: 'LEADER' },
          { nickname: '준호', role: 'MEMBER' },
          { nickname: '도윤', role: 'MEMBER' },
        ],
      },
    ]
  }
  if (path === '/api/studies/1/meetings/current') {
    return [
      200,
      {
        id: 1,
        title: '2회차 모임',
        meetingDate: '2026-12-19',
        status: 'IN_PROGRESS',
        problemSets: [{ id: 1, title: '네트워크', questionCount: 12 }],
        totalQuestions: 12,
      },
    ]
  }
  if (path === '/api/meetings/1/progress') {
    return [
      200,
      {
        meetingId: 1,
        meetingDate: '2026-12-19',
        daysLeft: 3,
        totalQuestions: 12,
        me: { completed: state.doneToday + 4, remainingNew: state.newIds.length + 8 },
        members: [
          { nickname: '하은', completed: 8, rate: 0.67 },
          { nickname: '준호', completed: 5, rate: 0.42 },
          { nickname: '도윤', completed: 3, rate: 0.25 },
        ],
      },
    ]
  }
  if (path === '/api/meetings/1/question-stats') return [200, STATS]
  if (path === '/api/meetings/1/agenda') {
    if (method === 'put') return [200, AGENDA]
    return [200, AGENDA]
  }
  if (path === '/api/meetings/1/candidates') return [200, STATS.slice(0, 3).map((x, i) => ({ ...x, reasons: i === 0 ? ['CONFIDENT_WRONG', 'LOW_CORRECT_RATE'] : i === 1 ? ['SPLIT'] : ['LOW_CORRECT_RATE'] }))]
  if (path === '/api/studies/1/meetings/range-options') {
    return [200, [{ problemSetId: 2, title: '운영체제', questionCount: 10, remainingQuestionIds: [1, 2, 3, 4, 5, 6, 7, 8, 9, 10] }]]
  }
  if (path === '/api/guides/problem-set') {
    return [200, { prompt: '아래 형식으로 문제를 만들어 주세요.', format: '{ "title": "...", "questions": [{ "question": "...", "modelAnswer": "...", "criterion": "..." }] }', example: { title: '예시', questions: [] } }]
  }
  if (seg[1] === 'api' && seg[2] === 'problem-sets' && seg[3]) {
    return [200, { id: Number(seg[3]), title: Number(seg[3]) === 1 ? '네트워크' : '운영체제', uploaderNickname: '하은', questions: [1, 2, 3, 4, 5].map((n) => ({ id: n, order: n, question: STATS[(n - 1) % STATS.length].question })) }]
  }

  // 문제 불러오기, 답 제출
  if (seg[1] === 'api' && seg[2] === 'learning' && seg[3] === 'questions' && seg[4]) {
    const id = Number(seg[4])
    const q = QUESTIONS[id]
    if (!q) return [404, {}]
    if (seg[5] === 'attempts' && method === 'post') {
      const data = body(config)
      const attemptId = state.nextAttemptId++
      state.attempts.set(attemptId, {
        questionId: id,
        answer: String(data.answer ?? ''),
        confidence: String(data.confidence ?? 'UNSURE'),
        result: null,
      })
      state.openAttemptByQuestion.set(id, attemptId)
      return [201, { attemptId, status: 'SUBMITTED', isFirst: true, modelAnswer: q.model, criterion: q.criterion }]
    }
    if (seg[5] === 'first-answers') {
      return [
        200,
        {
          questionId: id,
          currentCriterion: q.criterion,
          answers: [
            { answer: q.model, confidence: 'CONFIDENT', result: 'O', criterionAtThatTime: q.criterion, mine: false },
            { answer: '잘 모르겠지만 비슷하게 기억나요.', confidence: 'UNSURE', result: 'X', criterionAtThatTime: q.criterion, mine: false },
          ],
        },
      ]
    }
    return [200, { questionId: id, question: q.text, type: questionType(id), unfinishedAttemptId: state.openAttemptByQuestion.get(id) ?? null }]
  }

  // 풀이 조회, 채점
  if (seg[1] === 'api' && seg[2] === 'attempts' && seg[3]) {
    const attemptId = Number(seg[3])
    const attempt = state.attempts.get(attemptId)
    if (!attempt) return [404, {}]
    const q = QUESTIONS[attempt.questionId]
    if (seg[4] === 'grade' && method === 'post') {
      const result = body(config).result === 'X' ? 'X' : 'O'
      attempt.result = result
      state.openAttemptByQuestion.delete(attempt.questionId)
      if (state.newIds.includes(attempt.questionId)) state.doneToday += 1
      state.newIds = state.newIds.filter((id) => id !== attempt.questionId)
      state.carryIds = state.carryIds.filter((id) => id !== attempt.questionId)
      state.reviewIds = state.reviewIds.filter((id) => id !== attempt.questionId)
      return [200, { attemptId, result, step: 1, nextReviewDate: '2026-12-17' }]
    }
    return [
      200,
      {
        attemptId,
        questionId: attempt.questionId,
        answer: attempt.answer,
        confidence: attempt.confidence,
        modelAnswer: q.model,
        criterion: q.criterion,
        status: attempt.result === null ? 'SUBMITTED' : 'GRADED',
        result: attempt.result,
      },
    ]
  }

  if (path === '/api/studies/1/problem-sets') {
    return [200, [
      { id: 1, title: '네트워크', uploaderNickname: '하은', questionCount: 12, inUse: true, createdAt: '2026-12-10T09:00:00' },
      { id: 2, title: '운영체제', uploaderNickname: '준호', questionCount: 10, inUse: false, createdAt: '2026-12-12T09:00:00' },
    ]]
  }
  return [404, {}]
}

const adapter: AxiosAdapter = (config) => {
  const [status, data] = route(config)
  const response = { data, status, statusText: String(status), headers: {}, config, request: {} }
  if (status >= 400) {
    return Promise.reject(new AxiosError(`mock ${status}`, 'ERR_BAD_REQUEST', config, {}, response))
  }
  return Promise.resolve(response)
}

function showBadge() {
  const badge = document.createElement('div')
  badge.textContent = '가짜 데이터 (새로고침하면 처음으로)'
  badge.style.cssText =
    'position:fixed;top:6px;right:6px;z-index:9999;background:#202138;color:#fff;font:600 11px sans-serif;padding:4px 8px;border-radius:999px;opacity:.85;pointer-events:none'
  document.body.appendChild(badge)
}

if (isEnabled()) {
  axios.defaults.adapter = adapter
  api.defaults.adapter = adapter
  window.addEventListener('DOMContentLoaded', showBadge)
  if (document.readyState !== 'loading') showBadge()
}
