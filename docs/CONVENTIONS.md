# 컨벤션

팀 협업 규칙과 코드 작성 규칙입니다. 바꾸려면 팀 협의 후 PR로 이 문서를 고칩니다.

## 협업

### 작업 흐름

Issue → 브랜치 → PR → 리뷰 → Squash merge. 모든 작업은 Issue에서 시작한다.

- Issue는 템플릿(기능, 버그, 작업)으로 만들고 제목에 접두사를 붙이지 않는다. 작업 종류는 Issue Type(`Feature`, `Bug`, `Task`)으로 구분한다.
- 공개 저장소이므로 Issue에 회의록 원문이나 개인정보를 붙이지 않는다.

### 브랜치, 커밋, PR

| 대상 | 형식 | 예 |
| --- | --- | --- |
| 브랜치 | `<type>/<이슈번호>-<짧은-설명>` | `feat/12-login-api` |
| 커밋 | `<type>: <요약> (#<이슈번호>)` | `feat: 로그인 API 추가 (#12)` |
| PR 제목 | 커밋과 같음 | `feat: 로그인 API 추가 (#12)` |

- type: `feat`, `fix`, `refactor`(동작 변화 없음), `test`, `docs`, `chore`(빌드, 설정, CI)
- 브랜치 설명은 영어 소문자와 `-`만 쓴다.
- Issue의 완료 조건을 모두 충족하면 `Closes #12`, 일부면 `Refs #12`를 쓴다.
- Issue의 **Development → Create a branch**는 한 PR에서 완료 조건을 모두 충족할 때만 쓴다. 부분 구현 브랜치는 `git switch -c`로 만든다. 부분 구현 PR은 병합 전에 본문과 Squash 커밋 메시지에 종료 키워드가 없는지, Development에 종료 대상으로 연결된 Issue가 없는지 확인한다. 본문을 `Refs`로 바꿔도 따로 만든 연결은 남는다.

### PR과 리뷰

- PR 템플릿의 모든 항목을 유지한다. 작성자는 "왜 이렇게 했나요 / 고민한 점"이 자기 판단과 맞는지 확인하고, 본문이 실제 diff와 실행 결과와 맞는지 확인한 뒤 체크리스트를 직접 체크한다.
- 실행한 검증 명령과 결과를 적는다. 실행하지 않은 검증은 이유와 함께 적고 통과로 표시하지 않는다. 필요한 테스트가 실패하면 병합을 보류한다.
- 선택지, 결정, 이유는 Issue 댓글과 PR의 "고민한 점"에 남긴다. AI의 제안과 사람의 결정은 구분해 적는다.

### 병합

`main`에는 Ruleset **Protect main**이 적용되어 있다. PR로만 병합할 수 있고, 작성자 외 1명의 승인(새 커밋을 Push하면 승인 무효), 리뷰 대화 해결, CI `빌드와 테스트` 통과가 필요하다. Squash merge와 선형 이력만 허용하며, 강제 Push와 삭제는 막혀 있다. 병합된 브랜치는 자동으로 삭제된다. 우회 권한(Organization 관리자)은 긴급할 때만 쓴다.

직접 지켜야 하는 규칙:

- **공통 변경은 리뷰 요청 전과 병합 직전에 최신 `main`을 반영한다.** `git merge origin/main` 또는 PR의 **Update branch**를 쓰고, rebase와 강제 Push는 하지 않는다. 반영한 커밋에서 CI가 다시 통과했는지 확인해 PR에 적는다. 공통 변경은 다음 파일을 바꾸는 PR이다.
  - `global/`, `backend/build.gradle.kts`, `backend/src/main/resources/application*.yml`
  - 다른 도메인이 부르는 계약(`*Reader`, `*Writer`), [API_SPEC.md](API_SPEC.md)의 요청·응답·오류
  - `backend/src/main/resources/db/migration/`
- **`main`의 CI가 실패하면 고치는 것이 먼저다.** 원인 PR 작성자가 수정 PR이나 되돌리는 PR을 올리고, `main` CI가 다시 통과할 때까지 다른 PR은 병합하지 않는다.
- 병합은 사람이 한다.

### 라벨과 Projects

| 라벨 | 붙이는 주체 | 언제 |
| --- | --- | --- |
| `backend` `frontend` `test` `docs` `infra` | labeler | PR이 해당 경로를 바꿀 때 |
| `needs-discussion` | 사람, AI | 팀 논의가 필요할 때 |
| `blocked` | 사람, AI | 다른 작업 때문에 막혔을 때 |

- 라벨 정의는 `scripts/setup-labels.sh`, 영역 경로는 `.github/labeler.yml`이 정본이다.
- [Recall Learning 보드](https://github.com/orgs/recall-dev-team/projects/1)에서 상태, 담당자, 우선순위, 일정을 관리한다. Status는 `Backlog` → `Ready` → `In progress` → `In review` → `Done`이다.
- 우선순위는 Organization Issue field `Priority`로 관리한다. 사람이 정한 값이 우선이다.

| Priority | 기준 | 예 |
| --- | --- | --- |
| P0 | MVP 필수 기능, 다른 작업이 기다리는 선행 작업 | `API_SPEC.md`에 있는 API, 공통 오류 응답, 마이그레이션, 도메인 간 계약 |
| P1 | 중요하지만 핵심 개발 흐름을 막지 않는 작업 | MVP 밖 기능, 문서 보완 |
| P2 | 추가 기능, 개선 작업 | 리팩터링, 편의 기능, 협업 도구 개선 |

### 민감정보

공개 저장소이므로 커밋, 커밋 메시지, Issue, PR 어디에도 다음을 남기지 않는다.

- 비밀번호, 토큰, API 키, DB 접속 정보. 환경 변수로 주입하고 `.env`는 커밋하지 않는다.
- 개인 연락처, Notion 문서 원문, 회의에서 누가 무슨 말을 했는지, 개인 일정·사정, 사람에 대한 평가
- 로그는 토큰과 개인정보를 지우고 붙인다.

## 코드

### 패키지와 담당

```
com.recall
├─ global       공통 설정, 보안, 오류 응답, BaseEntity (계층을 나누지 않음)
├─ user         A  회원, 인증, JWT
├─ problemset   A  문제집, 문제
├─ study        C  스터디, 구성원, 권한 확인
├─ learning     B  풀이 기록, 복습 상태, 오늘의 학습, 첫 답변 비교
└─ meeting      C  모임, 학습 범위, 진행 현황, 토론
```

- 도메인 패키지는 `presentation`, `application`(`dto/` 포함), `domain`, `infrastructure` 네 계층으로 나눈다.
- `global`: 공통 예외, `SecurityConfig`, JWT 필터는 A, `BaseEntity`, `JpaAuditingConfig`는 C 담당이다. DB 마이그레이션은 C 담당이다.
- 다른 담당자의 패키지는 고치지 않고, 필요한 기능은 그 도메인의 계약으로 요청한다.

### 계층

| 계층 | 두는 것 | 부를 수 있는 것 |
| --- | --- | --- |
| presentation | Controller. 요청 검증, 로그인 사용자 id 꺼내기, Service 호출만 한다 | 같은 도메인의 application |
| application | Service(트랜잭션 경계), 다른 도메인에 제공하는 계약, `dto/` | 같은 도메인의 domain, 다른 도메인의 application |
| domain | Entity, enum, VO, 도메인 서비스(계산 규칙), Repository 인터페이스, 외부 연동 인터페이스, ErrorCode | 같은 도메인의 domain |
| infrastructure | Spring Data 인터페이스, 외부 연동 구현(OAuth, JWT) | 같은 도메인의 domain |

- `global`은 모든 계층에서 쓸 수 있다. `SecurityConfig`만 필터 체인을 조립하려고 `user/infrastructure`와 `user/presentation`(소셜 로그인 성공·실패 처리기)의 클래스를 직접 가져온다.
- 다른 도메인의 Entity와 Repository를 직접 쓰지 않는다.
- 다른 도메인의 Entity는 id(Long)로만 가리킨다. `@ManyToOne`은 같은 도메인 안에서만 쓴다. 패키지 사이에 JPA 연관관계가 생기면 한 도메인의 Entity를 바꿀 때 다른 담당자의 코드가 깨지기 때문이다. 외래 키는 DB에 모두 건다.
- UseCase 인터페이스는 구현이 둘 이상일 때만 둔다.

### 도메인 간 계약

```
user ◀── study ◀── problemset ◀── learning ◀── meeting
```

- 계약은 제공하는 쪽의 application에 둔다. 조회는 `~Reader`, 변경은 `~Writer`이고, 넘기는 값은 그 `dto/`에 `~Info` record로 둔다.
- `~Writer`는 위 그림의 방향을 따른다. 오른쪽이 왼쪽을 부르고 반대로는 부르지 않는다. `~Reader`는 방향 제한이 없다.
- 계약 구현은 자기 도메인의 Repository만 주입받는다. Service는 주입받지 않는다. 다른 도메인의 계약은 그 구현이 자기 Repository만 쓰는 것만 주입받는다. 계약 호출이 한 단계를 넘지 않아 서로 읽는 도메인 사이에서도 빈 순환이 생기지 않는다.
- 권한은 부르는 쪽 Service가 먼저 확인한다. 계약은 다시 확인하지 않는다.
- 결과가 없으면 예외 대신 `Optional.empty()`나 빈 목록을 돌려준다. 예외를 던지는 것은 `StudyAccessReader.require~`뿐이다.
- 계약은 새 트랜잭션을 열지 않고 부르는 쪽 트랜잭션에 참여한다(`REQUIRED`).
- 다른 도메인에 자기 enum을 노출하지 않는다. 예: `MembershipInfo.role`은 문자열이다.

| 계약 | 제공 | 사용 |
| --- | --- | --- |
| `StudyAccessReader` (권한 확인, 활동 중인 구성원) | study | 모든 도메인 |
| `UserProfileReader` (닉네임) | user | study, problemset, meeting |
| `QuestionReader` | problemset | learning, meeting |
| `QuestionWriter` (O 기준 변경) | problemset | meeting |
| `ProblemSetWriter` (문제집 사용 표시) | problemset | meeting |
| `OpenRangeReader` (학습 범위) | meeting | learning |
| `LearningStatReader` (첫 풀이 통계, 진행 현황, 학습 시작 여부) | learning | meeting |
| `ReviewScheduleWriter` (공동 복습 반영) | learning | meeting |

메서드와 동작은 각 계약 클래스의 Javadoc이 정본이다.

### 트랜잭션과 동시성

- 트랜잭션 경계는 application의 Service다. 다음은 각각 한 트랜잭션이다: 채점과 복습 일정 갱신, 모임 완료와 공동 복습 반영, 모임 만들기와 `markInUse`, 모임 범위 변경과 `unmarkInUse`.
- 동시 요청에도 지켜야 하는 규칙(중복 제출, 중복 완료 등)은 서비스의 확인만으로 막지 않고 DB(고유 제약이나 락)로 막는다.
- 고유 제약 위반은 `ERD.md`의 "고유 제약"에 적은 대로 응답한다. 거기 없는 DB 오류(외래 키, NOT NULL 등)는 코드 버그이므로 500으로 둔다.
- `@Version`이 있는 Entity의 값은 `@Modifying` 벌크 UPDATE로 바꾸지 않는다. 벌크 UPDATE는 `version`과 `updatedAt`을 갱신하지 않아 충돌을 잡지 못한다.

### Entity와 DB

- Entity는 domain에 두고 JPA 어노테이션을 바로 붙인다. infrastructure에는 `{Entity}JpaRepository`만 두고 `JpaEntity`, `Mapper`, `RepositoryImpl`은 만들지 않는다.
- Entity에 setter를 두지 않는다. 기본 생성자는 `protected`이고, 상태는 의도가 드러나는 메서드(예: `meeting.complete(...)`)로만 바꾼다.
- 병합된 마이그레이션은 고치지 않고 새 파일을 추가한다. V1 이후 파일 이름은 `V{yyyyMMdd}_{순번}__{설명}.sql`이다(한국 시간 날짜, 그날 1부터, 설명은 영어 소문자와 `_`). 번호가 겹치거나 내 파일보다 늦은 번호가 먼저 병합되면, 늦게 병합하는 쪽이 병합 전에 번호를 병합하는 날짜와 순번으로 바꾼다. Flyway는 이른 번호를 나중에 실행하지 않는다.

### 이름

어떤 파일을 둘지는 담당자가 정하고, 이름은 아래 패턴을 따른다.

- Controller `{대상}Controller`, Service `{대상}Service`
- 요청 본문 `~Request`, 응답 본문 `~Response`, 같은 도메인 안의 Service 결과 `~Result`. `DTO` 접미사는 붙이지 않는다.
- Repository `{Entity}Repository`(domain), Spring Data `{Entity}JpaRepository`(infrastructure)
- 오류 코드 `{도메인}ErrorCode`. 오류 응답의 `code` 문자열은 enum 상수 이름과 같고, 공통 코드는 `GlobalErrorCode`에 둔다.
- 테스트 클래스는 대상(클래스나 기능) 이름으로 시작하고 `Test`로 끝난다. 테스트 도우미는 제외한다.

### 공통 규칙

- 오늘 날짜와 현재 시각은 주입받은 `Clock`(Asia/Seoul)으로 구한다. `LocalDate.now()`, `LocalDateTime.now()`를 인자 없이 부르지 않는다. 시각은 한국 시간 `LocalDateTime`으로 저장한다.
- 컨트롤러는 로그인 사용자를 `@AuthenticationPrincipal Long userId`로 받는다.

### 프론트엔드

- API는 `frontend/src/api/client.ts`의 `api`로만 호출한다. 토큰 붙이기, 만료 시 재발급, 오류 형식 변환을 이곳에서 한 번에 한다.
- 오류는 기본으로 서버의 `message`를 보여 준다. 화면 동작이 달라질 때만 `code`로 분기하고, 코드를 프론트에 따로 목록으로 옮기지 않는다. 정본은 백엔드의 `GlobalErrorCode`와 도메인별 `*ErrorCode`다.
- Access Token은 메모리에만 둔다. `localStorage`에 두지 않는다.
- 화면은 `frontend/src/components/ui`(shadcn/ui)와 `frontend/src/components`의 공통 부품으로 만든다. 없는 부품은 `npx shadcn@latest add <이름>`으로 추가하고, 애니메이션 부품처럼 의존성이 따라오는 것은 따로 동의를 받는다.
- 색은 `frontend/src/index.css` 테마의 이름(`primary`, `review`, `correct`, `wrong`, `caution`, `muted-foreground` 등)으로만 쓰고 색 값을 화면에 직접 적지 않는다. 주색(인디고)은 누를 곳, 현재 위치, 복습에 쓰고, 정답(O)은 민트로 주색과 구분한다.
- 불러오는 중, 빈 목록, 오류는 `StatusView`의 `Loading`, `Empty`, `ErrorState`로 보여 준다. 한 화면에 여러 블록이 있으면 블록 안의 빈 목록은 짧은 문구로 보여 준다. 문제집 보관함(`ProblemSetsPage`)이 기준 화면이다.

### 테스트

- DB가 필요한 테스트는 `@Import(TestcontainersConfiguration.class)`로 MySQL 컨테이너를 쓴다.
- 날짜가 걸린 규칙은 고정된 `Clock`으로 자정 전후, 남은 일수 0 같은 경우를 확인한다.
- 동시성 규칙(중복 제출, 중복 완료, 1인 1스터디 등)은 DB 제약이 실제로 막는지 통합 테스트로 확인한다.
- 컨트롤러 테스트에서 로그인 사용자는 `.with(authentication(UsernamePasswordAuthenticationToken.authenticated(1L, null, List.of())))`로 넣는다. `@WithMockUser`는 principal이 `Long`이 아니라 userId가 `null`이 된다.
