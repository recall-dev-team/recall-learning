# recall

복습과 스터디 모임을 연결하는 인출 학습 서비스입니다.

인출 학습은 책을 다시 읽는 대신, 질문만 보고 답을 직접 떠올려 적는 공부 방법입니다. recall에서는 각자 문제를 풀고 채점한 기록으로 모임에서 토론할 문제를 고르고, 토론한 문제는 다시 각자의 복습으로 돌아옵니다.

1. **범위 정하기**: 스터디장이 모임 날짜와 그때까지 풀 문제를 정합니다.
2. **풀고 채점하기**: 주관식으로 답하고 확신도를 고른 뒤 스스로 O/X로 채점합니다.
3. **토론할 문제 고르기**: 첫 풀이 기록에서 뽑은 후보를 보고 안건을 정합니다.
4. **토론하기**: 결론을 적고, 필요하면 채점 기준(O 기준)을 고칩니다.
5. **다시 복습하기**: 모임을 완료하면 토론한 문제의 복습일이 당겨집니다.

## 개발 기간

2026.12.09 ~ 2026.12.18

## 기술 스택

| 구분 | 기술 |
| --- | --- |
| 백엔드 | ![Java 21](https://img.shields.io/badge/Java%2021-437291?style=flat-square&logo=openjdk&logoColor=white) ![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot%204-6DB33F?style=flat-square&logo=springboot&logoColor=white) ![Spring Data JPA](https://img.shields.io/badge/Spring%20Data%20JPA-6DB33F?style=flat-square&logo=spring&logoColor=white) ![Spring Security](https://img.shields.io/badge/Spring%20Security-6DB33F?style=flat-square&logo=springsecurity&logoColor=white) ![OAuth 2.0](https://img.shields.io/badge/OAuth%202.0-4285F4?style=flat-square&logo=google&logoColor=white) ![JWT](https://img.shields.io/badge/JWT-000000?style=flat-square&logo=jsonwebtokens&logoColor=white) |
| 데이터베이스 | ![MySQL 8.4](https://img.shields.io/badge/MySQL%208.4-4479A1?style=flat-square&logo=mysql&logoColor=white) ![Flyway](https://img.shields.io/badge/Flyway-CC0200?style=flat-square&logo=flyway&logoColor=white) |
| 프론트엔드 | ![React](https://img.shields.io/badge/React-61DAFB?style=flat-square&logo=react&logoColor=black) ![TypeScript](https://img.shields.io/badge/TypeScript-3178C6?style=flat-square&logo=typescript&logoColor=white) ![Vite](https://img.shields.io/badge/Vite-646CFF?style=flat-square&logo=vite&logoColor=white) ![React Router](https://img.shields.io/badge/React%20Router-CA4245?style=flat-square&logo=reactrouter&logoColor=white) ![axios](https://img.shields.io/badge/axios-5A29E4?style=flat-square&logo=axios&logoColor=white) ![Tailwind CSS](https://img.shields.io/badge/Tailwind%20CSS-06B6D4?style=flat-square&logo=tailwindcss&logoColor=white) ![shadcn/ui](https://img.shields.io/badge/shadcn%2Fui-000000?style=flat-square&logo=shadcnui&logoColor=white) |
| 테스트 | ![JUnit](https://img.shields.io/badge/JUnit-25A162?style=flat-square&logo=junit5&logoColor=white) ![Mockito](https://img.shields.io/badge/Mockito-78A641?style=flat-square) ![Testcontainers](https://img.shields.io/badge/Testcontainers-291A3F?style=flat-square&logo=testcontainers&logoColor=white) |
| 인프라 | ![Docker Compose](https://img.shields.io/badge/Docker%20Compose-2496ED?style=flat-square&logo=docker&logoColor=white) ![Nginx](https://img.shields.io/badge/Nginx-009639?style=flat-square&logo=nginx&logoColor=white) ![AWS EC2](https://img.shields.io/badge/AWS%20EC2-FF9900?style=flat-square) ![GitHub Actions](https://img.shields.io/badge/GitHub%20Actions-2088FF?style=flat-square&logo=githubactions&logoColor=white) |

## 주요 기능

### 오늘의 학습

<img src="docs/images/today.png" alt="오늘의 학습 화면: 지금 풀 문제와 답안 입력, 오늘 새 학습 진행률" width="720">

- 모임까지 남은 날에 맞춰 나눈 오늘 분량과 복습할 문제를 한 화면에서 풉니다.
- 답을 적고 `애매해요`나 `확신해요`를 고르면 제출되고, 그때 정답과 O 기준이 열립니다.
- 채점 결과로 다음 복습일이 정해집니다. 맞으면 3 → 7 → 14 → 30 → 60일로 늘고, 틀리면 다음 날 다시 나옵니다.

### 첫 답변 비교

<img src="docs/images/first-answers.png" alt="첫 답변 비교 화면: 문제와 O 기준, 내 첫 답, 이름 없이 보이는 다른 사람의 첫 답" width="720">

- 자기 첫 풀이를 채점하면 다른 구성원의 첫 답을 이름 없이 비교할 수 있습니다.

### 토론과 모임 완료

<img src="docs/images/discussion-candidates.png" alt="안건 고르기 화면: 문제별 첫 풀이 인원, 정답률, 확신 오답, 후보 사유" width="720">

- 확신했는데 틀린 문제, 정답이 갈린 문제, 정답률이 낮은 문제를 사유와 함께 위에 보여 줍니다.
- 안건마다 결론을 남기고 O 기준을 고칩니다. 고친 기준은 그 뒤에 제출하는 풀이부터 적용됩니다.
- 모임을 완료하면 이미 채점한 구성원의 다음 복습일이 늦어도 완료 3일 뒤로 당겨집니다.

### 스터디와 모임

<img src="docs/images/study.png" alt="초대 코드 창: 구성원에게 알려 줄 코드와 복사 버튼" width="720">

- 스터디를 만들고 초대 코드로 구성원을 모읍니다.
- 스터디장이 모임 날짜를 정하고 문제 단위로 학습 범위를 고릅니다.
- 구성원별 진행률을 봅니다. 누가 무엇을 틀렸는지는 보여 주지 않습니다.

### 문제집

<img src="docs/images/problem-set-upload.png" alt="문제집 올리기 화면: 프롬프트 복사, JSON 형식 안내, 파일 올리기" width="720">

- 화면에서 안내하는 프롬프트와 학습 자료를 쓰던 AI에 넣어 문제집 JSON 파일을 만들고 올립니다.
- 문제마다 모범 답안과 O 기준이 들어 있습니다.

## 담당

| 담당 | GitHub |
| --- | --- |
| **회원·문제집**, 공통 예외·보안 설정, 프론트엔드 공통 환경 | [seoyeon-jung](https://github.com/seoyeon-jung) |
| **개인 학습·복습**, 프로젝트 초기 설정, GitHub 협업 환경, CI/CD, Docker, 배포 | [LeahKim-dev](https://github.com/LeahKim-dev) |
| **스터디·모임**, ERD와 DB 마이그레이션, `BaseEntity`·`JpaAuditingConfig`, 테스트 환경, 시연 데이터 | [tkdgh816](https://github.com/tkdgh816) |

## 로컬 실행

JDK 21과 Docker가 필요합니다. 백엔드는 `backend/` 폴더에 있습니다. `.env`와 `compose.yaml`은 저장소 루트에 둡니다.

```bash
cp .env.example .env
docker compose up -d --wait   # MySQL
cd backend
./gradlew bootRun             # local 프로필, http://localhost:8080
./gradlew build               # 테스트 포함 (Testcontainers)
```

- `JWT_SECRET`은 32바이트 이상이어야 합니다(`openssl rand -base64 48`). 없으면 애플리케이션이 뜨지 않습니다. `GOOGLE_CLIENT_ID`·`GOOGLE_CLIENT_SECRET`도 비어 있으면 뜨지 않습니다(값은 팀에서 공유).
- 로컬 MySQL 없이 실행: `backend/`에서 `./gradlew bootTestRun`
- 마이그레이션을 고쳐 Flyway 체크섬 오류가 나면 `docker compose down -v`로 DB를 새로 만듭니다.
- IntelliJ: `backend/build.gradle.kts`를 Gradle 프로젝트로 열고, Active profiles `local`
- 개발용 로그인: `local` 프로필은 시작할 때 DEV 사용자 4명을 만들고 id를 로그에 남깁니다. `POST /dev/login`에 `{ "userId": 1 }`을 보내 토큰을 받습니다.

### 프론트엔드

Node.js 24가 필요합니다. 백엔드를 먼저 띄우고 `frontend/`에서 실행합니다.

```bash
npm install
npm run dev                   # http://localhost:5173 (/api, /oauth2, /login/oauth2, /dev는 8080으로 넘김)
npm run build                 # 타입 검사 포함
npm run lint
```

- 화면은 5173으로 엽니다. Google 로그인의 돌아오는 주소가 5173 기준이라 8080으로 열면 로그인할 수 없습니다.
- 개발 서버에서는 로그인 화면에 개발용 로그인 버튼(`/dev/login`)이 보입니다.
- 화면 부품은 shadcn/ui, 스타일은 Tailwind CSS입니다. 화면 작성 규칙은 `docs/CONVENTIONS.md` "프론트엔드"에 있습니다.

## 문서

| 문서 | 내용 |
| --- | --- |
| [docs/API_SPEC.md](docs/API_SPEC.md) | API 요청·응답, 인증, 오류 응답 |
| [docs/DOMAIN_RULES.md](docs/DOMAIN_RULES.md) | 비즈니스 규칙 |
| [docs/CONVENTIONS.md](docs/CONVENTIONS.md) | 협업 규칙, 코드 규칙(패키지 구조와 계층, 도메인 간 계약, 이름, 테스트) |
| [docs/ERD.md](docs/ERD.md) | 엔티티 관계, 고유 제약 |
| [AGENTS.md](AGENTS.md) | AI 작업 지침 (`CLAUDE.md`는 이 파일을 불러옵니다) |
