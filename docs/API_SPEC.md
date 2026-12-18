# API 명세

외부 API 계약입니다. 각 API의 비즈니스 규칙은 [DOMAIN_RULES.md](DOMAIN_RULES.md)에 있습니다.

## 공통

- JSON(`Content-Type: application/json`), 경로는 `/api/...`, 식별자는 숫자 id
- 성공 응답은 데이터를 그대로 돌려준다(감싸는 객체 없음). 목록은 페이지를 나누지 않는다
- 날짜 `2026-12-16`, 시각 `2026-12-16T21:30:00+09:00`. 하루의 기준은 한국 시간 자정

## 인증

OAuth 2.0 소셜 로그인 + JWT. 서버는 세션을 쓰지 않는다. `/api/**`는 `/api/auth/refresh`를 빼고 모두 로그인이 필요하다.

| 토큰 | 전달 | 수명 | 쓰임 |
| --- | --- | --- | --- |
| Access Token (JWT, HS256) | 응답 본문. 프론트엔드는 메모리에 둔다 | 30분 | `Authorization: Bearer {accessToken}` |
| Refresh Token | HttpOnly 쿠키 (`Path=/api/auth`, `SameSite=Lax`, 배포 시 `Secure`) | 14일 | Access Token 재발급 |

- Access Token에는 `sub`(User id), `iat`, `exp`만 담는다. 스터디 역할은 바뀔 수 있어 요청마다 서버가 확인한다.
- Refresh Token은 DB에 SHA-256 해시로 저장한다. 로그아웃하면 지운다.
- 로그아웃 뒤에도 발급된 Access Token은 만료까지 유효하다. 블랙리스트는 두지 않는다.
- CSRF 보호는 끈다.

로그인 흐름 (Google):

1. 화면의 로그인 버튼이 `/oauth2/authorization/google`로 페이지를 이동한다(`fetch`로 부르지 않는다).
2. 제공자가 `/login/oauth2/code/google`로 돌려보내면 서버가 사용자를 찾거나 만들고 Refresh Token 쿠키를 심는다.
3. 성공하면 `/login/success`로, 실패하거나 동의를 취소하면 `/login?error`로 보낸다. 주소에는 토큰을 붙이지 않는다.
4. `/login/success` 화면이 `POST /api/auth/refresh`를 불러 Access Token을 받는다.

- 프론트엔드 개발 서버와 배포 서버는 `/api`와 함께 `/oauth2`, `/login/oauth2`도 Spring으로 넘긴다.
- 제공자 콘솔에 등록하는 돌아오는 주소는 브라우저가 보는 주소 기준이다(개발 `http://localhost:5173/login/oauth2/code/google`).

## 오류 응답

```json
{ "code": "NOT_STUDY_LEADER", "message": "스터디장만 할 수 있습니다.", "details": [] }
```

| HTTP | 뜻 |
| --- | --- |
| 400 | 요청 형식 오류, 비즈니스 규칙 위반, 저장된 상태와 맞지 않는 요청. 409는 쓰지 않는다 |
| 401 | 인증 실패 |
| 403 | 권한 없음 |
| 404 | 없는 대상. 다른 스터디의 자료처럼 존재를 숨기는 경우 포함 |
| 405 | 지원하지 않는 메서드 (`Allow` 헤더 포함) |
| 415 | 지원하지 않는 `Content-Type` |
| 429 | 요청이 너무 많음. `Retry-After` 헤더에 다시 시도할 수 있을 때까지 남은 초 |
| 500 | 처리하지 못한 오류. 예외 내용은 응답에 넣지 않는다 |

- 클라이언트는 HTTP 상태가 아니라 `code`로 구분한다. 코드 목록은 `global/error/GlobalErrorCode`와 도메인별 `*ErrorCode`가 정본이다.
- `CONCURRENT_MODIFICATION`(400)은 다른 요청이 먼저 처리된 경우다. 다시 시도하면 풀리거나 상태에 맞는 `code`가 나온다.

## 회원

### POST /api/auth/refresh

```json
// 요청 본문 없음. Refresh Token 쿠키가 붙는다
// 200
{ "accessToken": "eyJhbGciOiJIUzI1NiJ9...", "expiresIn": 1800 }
```

### POST /api/auth/logout

200. DB의 Refresh Token을 지우고 쿠키를 만료시킨다.

### GET /api/users/me

```json
{ "id": 3, "nickname": "지우", "provider": "google", "study": { "id": 1, "name": "CS 면접 스터디", "role": "MEMBER" } }
```

- `study`: 소속 스터디가 없으면 `null`
- `provider`: 소문자 (`google`, `naver`, `kakao`, `dev`)

### POST /dev/login

```json
// 요청
{ "userId": 2 }
// 200: Refresh Token 쿠키와 함께
{ "accessToken": "eyJhbGciOiJIUzI1NiJ9...", "expiresIn": 1800 }
```

## 스터디

### POST /api/studies

```json
// 요청
{ "name": "CS 면접 스터디" }
// 201
{ "id": 1, "name": "CS 면접 스터디", "inviteCode": "K7Q2MX", "role": "LEADER" }
```

### POST /api/studies/join

```json
{ "inviteCode": "K7Q2MX" }
```

200, 응답은 `GET /api/studies/{studyId}`와 같다.

- 같은 계정이 요청을 너무 많이 보내면 429와 `Retry-After`

### GET /api/studies/{studyId}

```json
{
  "id": 1,
  "name": "CS 면접 스터디",
  "inviteCode": "K7Q2MX",
  "members": [
    { "nickname": "하은", "role": "LEADER" },
    { "nickname": "지우", "role": "MEMBER" }
  ]
}
```

- `inviteCode`: 스터디장이 아니면 `null`

## 문제집

### GET /api/guides/problem-set

```json
{
  "prompt": "아래 학습 자료로 인출 학습용 문제집을 만들어 주세요. ...",
  "format": "JSON 객체 하나를 올립니다. ...",
  "example": { "title": "운영체제 3장: 프로세스와 스레드", "questions": [ { "question": "...", "answer": "...", "criterion": "..." } ] }
}
```

- `prompt`: LLM에 붙여 넣을 문제 생성 프롬프트
- `format`: 업로드 형식과 제한
- `example`: 업로드 요청 본문과 같은 모양의 예시

### POST /api/studies/{studyId}/problem-sets

```json
// 요청 (화면이 JSON 파일을 읽어 본문으로 보낸다)
{
  "title": "운영체제 3장: 프로세스와 스레드",
  "questions": [
    {
      "question": "프로세스와 스레드의 차이는 무엇인가?",
      "answer": "프로세스는 독립된 메모리 공간을 가진 실행 단위이며, 스레드는 프로세스 내부의 자원을 공유하는 실행 흐름이다.",
      "criterion": "실행 단위와 메모리 공유 여부의 차이를 모두 설명하면 O"
    }
  ]
}
// 201
{ "id": 10, "title": "운영체제 3장: 프로세스와 스레드", "questionCount": 1 }
// 400
{
  "code": "INVALID_PROBLEM_SET",
  "message": "문제집 형식이 올바르지 않습니다.",
  "details": [
    { "index": 3, "field": "criterion", "reason": "비어 있습니다." },
    { "index": 7, "field": "answer", "reason": "필수 항목입니다." }
  ]
}
```

### GET /api/studies/{studyId}/problem-sets

```json
[
  { "id": 10, "title": "운영체제 3장: 프로세스와 스레드", "uploaderNickname": "준호", "questionCount": 20, "inUse": true, "createdAt": "2026-12-10T20:00:00+09:00" }
]
```

- `inUse`: 문제가 하나라도 모임 범위에 들어 있으면 true. true면 삭제할 수 없다

### GET /api/problem-sets/{setId}

```json
{
  "id": 10,
  "title": "운영체제 3장: 프로세스와 스레드",
  "uploaderNickname": "준호",
  "questions": [ { "id": 101, "order": 1, "question": "프로세스와 스레드의 차이는 무엇인가?" } ]
}
```

정답과 O 기준은 내려주지 않는다.

### DELETE /api/problem-sets/{setId}

204.

## 모임

### POST /api/studies/{studyId}/meetings

```json
// 요청
{ "title": "12/16 운영체제 모임", "meetingDate": "2026-12-16", "questionIds": [101, 102, 103, 201, 202] }
// 201
{
  "id": 5,
  "title": "12/16 운영체제 모임",
  "meetingDate": "2026-12-16",
  "status": "IN_PROGRESS",
  "problemSets": [
    { "id": 10, "title": "운영체제 3장", "questionCount": 3 },
    { "id": 11, "title": "운영체제 4장", "questionCount": 2 }
  ],
  "totalQuestions": 5
}
```

- `questionIds`: 범위에 넣을 문제. 배열 순서가 범위 안 순서다
- `problemSets[].questionCount`: 그 문제집에서 범위에 든 문제 수

### GET /api/studies/{studyId}/meetings/range-options

```json
// GET /api/studies/3/meetings/range-options?problemSetIds=10,11
[
  { "problemSetId": 10, "title": "운영체제 3장", "questionCount": 100, "remainingQuestionIds": [111, 112, 113] },
  { "problemSetId": 11, "title": "운영체제 4장", "questionCount": 20, "remainingQuestionIds": [] }
]
```

- `remainingQuestionIds`: 아직 어느 모임의 범위에도 들지 않은 문제, 문제집 안 순서

### GET /api/studies/{studyId}/meetings/current

진행 중인 모임. 응답은 POST의 201과 같고, 없으면 `null`.

### PATCH /api/meetings/{meetingId}

```json
{ "title": "12/17 운영체제 모임", "meetingDate": "2026-12-17", "questionIds": [101, 102, 103, 104] }
```

바꿀 항목만 보낸다. `questionIds`를 보내면 범위 전체를 그 목록으로 바꾼다.

### GET /api/meetings/{meetingId}/progress

```json
{
  "meetingId": 5,
  "meetingDate": "2026-12-16",
  "daysLeft": 3,
  "totalQuestions": 40,
  "me": { "completed": 22, "remainingNew": 18 },
  "members": [
    { "nickname": "하은", "completed": 30, "rate": 0.75 },
    { "nickname": "지우", "completed": 22, "rate": 0.55 }
  ]
}
```

- `completed`: 범위 문제 중 첫 풀이 채점을 끝낸 수
- `me.remainingNew`: 범위 문제 수 − `me.completed`. 제출하고 채점하지 않은 문제도 남은 수에 들어간다

## 개인 학습

### GET /api/learning/today

쿼리: `newLimit`, `carryOverLimit` (선택, 1~100)

```json
{
  "date": "2026-12-13",
  "meeting": { "id": 5, "title": "12/16 운영체제 모임", "meetingDate": "2026-12-16", "daysLeft": 3 },
  "newLearning": {
    "remaining": 18,
    "recommendedToday": 6,
    "doneToday": 0,
    "items": [ { "questionId": 123, "problemSetTitle": "운영체제 4장", "order": 23 } ]
  },
  "carryOver": {
    "remaining": 3,
    "items": [ { "questionId": 88, "problemSetTitle": "운영체제 2장", "meetingTitle": "12/9 운영체제 모임" } ]
  },
  "review": {
    "dueCount": 4,
    "limit": 50,
    "items": [
      { "questionId": 101, "reason": "CONFIDENT_WRONG", "dueDate": "2026-12-13" },
      { "questionId": 105, "reason": "OVERDUE", "dueDate": "2026-12-11" }
    ]
  },
  "unfinishedAttempts": [ { "attemptId": 77, "questionId": 110 } ]
}
```

- `meeting`, `newLearning`: 진행 중인 모임이 없으면 `null`
- `newLearning.recommendedToday`: `daysLeft`가 0 이하이면 `null`
- `newLearning.items[].order`: 문제집 안 번호
- `review.items[].reason`: `CONFIDENT_WRONG`, `OVERDUE`, `DUE_TODAY`

### GET /api/learning/questions/{questionId}

```json
{ "questionId": 101, "question": "프로세스와 스레드의 차이는 무엇인가?", "type": "REVIEW", "unfinishedAttemptId": null }
```

- `type`: `NEW`(답을 낸 적 없음), `REVIEW`(낸 적 있음, 채점 전 포함)
- 정답과 O 기준은 내려주지 않는다

### POST /api/learning/questions/{questionId}/attempts

```json
// 요청
{ "answer": "프로세스는 메모리를 따로 쓰고 스레드는 공유한다", "confidence": "CONFIDENT" }
// 201
{
  "attemptId": 78,
  "status": "SUBMITTED",
  "isFirst": true,
  "modelAnswer": "프로세스는 독립된 메모리 공간을 가진 실행 단위이며 ...",
  "criterion": "실행 단위와 메모리 공유 여부의 차이를 모두 설명하면 O"
}
```

- `confidence`: `CONFIDENT`, `UNSURE`
- `ATTEMPT_IN_PROGRESS`의 `details`: `[{ "attemptId": 78 }]`

### GET /api/attempts/{attemptId}

제출한 답, 확신도, 정답, 저장된 O 기준, 상태(`SUBMITTED`, `GRADED`), 채점 결과.

### POST /api/attempts/{attemptId}/grade

```json
// 요청
{ "result": "O" }
// 200
{ "attemptId": 78, "result": "O", "step": 1, "nextReviewDate": "2026-12-16" }
```

### GET /api/learning/questions/{questionId}/first-answers

```json
{
  "questionId": 101,
  "currentCriterion": "실행 단위와 메모리 공유 여부의 차이를 모두 설명하면 O",
  "answers": [
    { "answer": "프로세스는 독립된 메모리, 스레드는 공유", "confidence": "CONFIDENT", "result": "O", "criterionAtThatTime": "...", "mine": true },
    { "answer": "스레드가 더 가볍다", "confidence": "UNSURE", "result": "X", "criterionAtThatTime": "...", "mine": false }
  ]
}
```

- `mine`은 모든 답에 들어가고, 요청한 사람의 답이면 `true`다.

## 토론

### GET /api/meetings/{meetingId}/question-stats

```json
[
  { "questionId": 101, "question": "프로세스와 스레드의 차이는?", "firstAttempts": 4, "oCount": 3, "xCount": 1, "correctRate": 0.75, "confidentWrong": 0 }
]
```

- `correctRate`: `oCount ÷ firstAttempts`. 첫 풀이가 없으면 0

### GET /api/meetings/{meetingId}/candidates

```json
[
  {
    "questionId": 102,
    "question": "교착 상태의 네 가지 조건은?",
    "firstAttempts": 4,
    "oCount": 2,
    "xCount": 2,
    "correctRate": 0.5,
    "confidentWrong": 2,
    "reasons": ["CONFIDENT_WRONG", "SPLIT"]
  }
]
```

- `reasons`: `CONFIDENT_WRONG`, `SPLIT`, `LOW_CORRECT_RATE`

### PUT /api/meetings/{meetingId}/agenda

```json
// 요청
{ "questionIds": [101, 102] }
// 200
[
  { "questionId": 101, "snapshot": { "firstAttempts": 4, "correctRate": 0.75, "confidentWrong": 0, "reasons": ["SPLIT"] }, "result": null }
]
```

### GET /api/meetings/{meetingId}/agenda

PUT의 200과 같은 모양. 결과를 저장한 안건은 `result`가 채워진다. `result`는 `conclusion`, `criterionChanged`이고 O 기준은 넣지 않는다.

### PUT /api/meetings/{meetingId}/agenda/{questionId}/result

```json
// 요청 (newCriterion은 선택)
{ "conclusion": "메모리 공유 범위를 언급하지 않으면 X로 본다.", "newCriterion": "실행 단위, 메모리 공유 범위를 모두 설명하면 O" }
// 200
{ "questionId": 101, "conclusion": "...", "criterionChanged": true, "criterion": "실행 단위, 메모리 공유 범위를 모두 설명하면 O" }
```

### POST /api/meetings/{meetingId}/complete

```json
// 200
{
  "meetingId": 5,
  "status": "COMPLETED",
  "completedAt": "2026-12-16T22:00:00+09:00",
  "rescheduled": [ { "questionId": 101, "affectedMembers": 3 } ]
}
```
