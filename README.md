# recall-learning

복습과 스터디 모임을 연결하는 인출 학습 서비스입니다. (개발 기간 2026.12.09 ~ 2026.12.17)

## 기술 스택

Java 21, Spring Boot 4, Spring Data JPA, Spring Security(OAuth 2.0 + JWT), MySQL 8.4, Flyway, JUnit·Mockito·Testcontainers, GitHub Actions.
프론트엔드는 React, TypeScript, Vite, React Router, axios, Tailwind CSS, shadcn/ui입니다.

버전과 의존성은 `backend/build.gradle.kts`가 정본입니다.

## 담당

| 역할 | 담당 | GitHub |
| --- | --- | --- |
| A. 회원·문제집 | `user`, `problemset`, `global`의 공통 예외·보안 설정, 프론트엔드 공통 환경 | seoyeon-jung |
| B. 개인 학습·복습 | `learning`, 프로젝트 초기 설정, GitHub 협업 환경, CI/CD, Docker, 배포 | LeahKim-dev |
| C. 스터디·모임 | `study`, `meeting`, ERD와 DB 마이그레이션, `BaseEntity`·`JpaAuditingConfig`, 테스트 환경, 시연 데이터 | tkdgh816 |

## 로컬 실행

JDK 21과 Docker가 필요합니다. 백엔드는 `backend/` 폴더에 있습니다. `.env`와 `compose.yaml`은 저장소 루트에 둡니다.

```bash
cp .env.example .env          # DB_USERNAME(root 제외), DB_PASSWORD, MYSQL_ROOT_PASSWORD, JWT_SECRET, GOOGLE_CLIENT_ID, GOOGLE_CLIENT_SECRET 입력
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

서비스 기획, 회의록, 일정은 팀 Notion(비공개)에 있습니다.
