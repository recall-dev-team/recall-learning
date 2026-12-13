# ERD


```mermaid
erDiagram
    users ||--o{ refresh_token : "가짐"
    users ||--o{ study_member : "참여"
    study ||--o{ study_member : "구성원"
    study ||--o{ problem_set : "보관함"
    users ||--o{ problem_set : "올림"
    problem_set ||--|{ question : "포함"
    study ||--o{ meeting : "진행"
    meeting ||--|{ meeting_question : "학습 범위"
    question ||--o| meeting_question : "범위에 쓰임"
    meeting ||--o{ agenda_item : "안건"
    question ||--o{ agenda_item : "토론 대상"
    users ||--o{ attempt : "풀이"
    question ||--o{ attempt : "풀이 대상"
    users ||--o{ review_state : "복습 상태"
    question ||--o{ review_state : "복습 대상"

    users {
        bigint id PK
        varchar provider "GOOGLE, NAVER, KAKAO, DEV"
        varchar provider_id
        varchar email "NULL 허용"
        varchar nickname
        datetime last_login_at
        datetime created_at
        datetime updated_at
    }
    refresh_token {
        bigint id PK
        bigint user_id FK
        char token_hash UK "SHA-256"
        datetime expires_at
        datetime created_at
        datetime updated_at
    }
    study {
        bigint id PK
        varchar name
        char invite_code UK
        datetime created_at
        datetime updated_at
    }
    study_member {
        bigint id PK
        bigint study_id FK
        bigint user_id FK
        varchar role "LEADER, MEMBER"
        varchar status "ACTIVE, LEFT"
        tinyint active_flag "ACTIVE면 1, LEFT면 NULL"
        datetime created_at
        datetime updated_at
    }
    problem_set {
        bigint id PK
        bigint study_id FK
        bigint uploader_id FK
        varchar title
        boolean in_use "문제가 하나라도 모임 범위에 들어감"
        datetime created_at
        datetime updated_at
    }
    question {
        bigint id PK
        bigint problem_set_id FK
        int order_no
        text content
        text model_answer
        text criterion "현재 O 기준"
        datetime created_at
        datetime updated_at
    }
    meeting {
        bigint id PK
        bigint study_id FK
        varchar title
        date meeting_date
        varchar status "IN_PROGRESS, COMPLETED"
        tinyint in_progress_flag "진행 중이면 1, 완료면 NULL"
        datetime completed_at "NULL 허용"
        bigint version
        datetime created_at
        datetime updated_at
    }
    meeting_question {
        bigint id PK
        bigint meeting_id FK
        bigint question_id FK
        int order_no
        datetime created_at
        datetime updated_at
    }
    agenda_item {
        bigint id PK
        bigint meeting_id FK
        bigint question_id FK
        int snapshot_first_attempts
        decimal snapshot_correct_rate
        int snapshot_confident_wrong
        varchar snapshot_reasons "CONFIDENT_WRONG,SPLIT 처럼 쉼표로"
        text conclusion "NULL 허용"
        text criterion_before "NULL 허용"
        text criterion_after "NULL 허용"
        datetime created_at
        datetime updated_at
    }
    attempt {
        bigint id PK
        bigint user_id FK
        bigint question_id FK
        text answer
        varchar confidence "CONFIDENT, UNSURE"
        text criterion_snapshot "제출 당시 O 기준"
        varchar status "SUBMITTED, GRADED"
        char result "O, X, 채점 전 NULL"
        datetime graded_at "NULL 허용"
        tinyint first_flag "첫 풀이만 1"
        tinyint open_flag "채점 전만 1"
        datetime created_at "제출 시각"
        datetime updated_at
    }
    review_state {
        bigint id PK
        bigint user_id FK
        bigint question_id FK
        int step "0이면 초기화 상태"
        date next_review_date
        boolean last_confident_wrong
        bigint version
        datetime created_at
        datetime updated_at
    }
```

| 패키지 | 엔티티 (테이블) |
| --- | --- |
| user | User (`users`), RefreshToken |
| study | Study, StudyMember |
| problemset | ProblemSet, Question |
| meeting | Meeting, MeetingQuestion, AgendaItem |
| learning | Attempt, ReviewState |

## 고유 제약

동시 요청에도 지켜야 하는 규칙을 막는 제약이다. 단순 중복 방지 제약은 마이그레이션에 있다.

| 테이블 | 고유 제약 | 막는 것 | 위반하면 |
| --- | --- | --- | --- |
| users | (provider, provider_id) | 같은 계정의 사용자가 두 번 생김 | 먼저 만든 사용자로 로그인 |
| study_member | (user_id, active_flag) | 한 사람이 두 스터디에 속함 | 규칙 위반 코드 |
| meeting | (study_id, in_progress_flag) | 스터디에 진행 중인 모임이 둘 | 규칙 위반 코드 |
| meeting_question | (question_id) | 같은 문제가 두 모임의 범위에 듦 | 규칙 위반 코드 |
| attempt | (user_id, question_id, first_flag) | 한 사람의 첫 풀이가 둘 | 규칙 위반 코드 |
| attempt | (user_id, question_id, open_flag) | 한 사람의 채점 전 풀이가 둘 | 규칙 위반 코드 |
| review_state | (user_id, question_id) | 같은 문제의 복습 상태가 두 행 | 일반 코드 `CONCURRENT_MODIFICATION` |

- `~_flag` 열은 조건에 맞는 행만 1, 나머지는 NULL이다. 고유 제약에서 NULL끼리는 겹치지 않으므로 1인 행만 하나로 제한된다.
