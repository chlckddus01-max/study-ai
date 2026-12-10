# study-ai

AI 기반 스터디/학습 관리 플랫폼입니다.
스터디 그룹이 PDF·강의자료를 올리면 AI가 요약, 출처를 표시하는 질의응답(RAG), 퀴즈 생성을 해주고, 그룹원별 학습 현황을 공유합니다.

## 진행 상황

- [x] 백엔드 기본 세팅 (Spring Boot 4.2.0, Java 21): `GET /api/hello`, Actuator health
- [x] 프론트엔드 기본 세팅 (Vite + React + TypeScript): 첫 화면에서 `/api/hello` 호출해 메시지 표시
- [x] 프론트-백 연동: Vite 개발 서버 프록시 사용
- [x] Docker로 PostgreSQL(pgvector), Redis 실행
- [x] 백엔드에 JPA, PostgreSQL(pgvector), Redis, Spring AI 2.1.0(OpenAI) 의존성 추가 → `/actuator/health`에서 db·redis UP
- [x] AI 연결 확인용 `GET /api/ai/test?q=질문` (**개발은 Gemini(OpenAI 호환), 이후 OpenAI 전환 예정**)
- [x] 문서 채팅 SSE 스트리밍 (`POST /api/documents/{id}/chat`)
- [x] PDF 업로드 → 페이지별 텍스트 추출 → DB 저장 (원본 PDF도 DB `document_files`에 저장)
- [x] 문서 요약 (긴 문서는 나눠 요약 후 합치기, 결과 DB 저장) + SCR-002 "요약 보기"
- [x] 무료 배포 준비: 프론트 Vercel, 백엔드 Render(Docker, 512MB), DB Neon (아래 "배포")
- [x] RAG: 청킹 → 임베딩 → pgvector 저장 → 같은 문서 안에서 검색 → 출처 페이지와 함께 답변
- [x] 임베딩 백그라운드 처리, 진행률 표시, 실패 시 다시 시도
- [x] 회원/그룹: 가입·로그인(JWT), 스터디 그룹 만들기, 초대 코드로 참여, 그룹 멤버만 문서 보기·질문 (아래 "인증과 그룹")
- [x] 채팅 기록 저장(사용자별, 새로고침해도 유지), 메인 화면 실제 데이터(이어서 공부하기, 최근 문서, 최근 질문)
- [x] 객관식 퀴즈: AI 생성(응답 검사·1회 재시도), 한 문제씩 풀기, 채점·해설·근거 페이지, 다시 풀기와 최고 점수 (아래 "퀴즈")
- [x] 학습 현황: 그룹 멤버별 퀴즈·점수·질문 수(전체/최근 7일), 내 오답 노트, 메인 화면 이번 주 요약 (아래 "학습 현황")

## 기술 스택

| 영역 | 현재 적용 | 추가 예정 |
| --- | --- | --- |
| Backend | Java 21, Spring Boot 4.2.0, Gradle(Groovy), Web(MVC), Actuator, Validation, Lombok, DevTools, Spring Data JPA, Spring Data Redis, Spring AI 2.1.0 (OpenAI 스타터, PGvector), Spring Security + JWT(jjwt 0.13) | |
| AI | Gemini API (OpenAI 호환 엔드포인트) — 채팅 `gemini-3.5-flash-lite`, 임베딩 `gemini-embedding-001`(1536차원) | OpenAI로 전환 |
| Frontend | React 19, TypeScript, Vite 8, React Router, Zustand | TanStack Query |
| Database | PostgreSQL 17 + pgvector, Redis 7 (Docker Compose) | |
| Infra | Docker Compose (로컬) | AWS(EC2/RDS/S3), GitHub Actions, Terraform, Prometheus/Grafana |

## 디렉터리 구조

```
study-ai/
├── backend/                         # Spring Boot
│   ├── build.gradle
│   └── src/
│       ├── main/java/com/studyai/backend/
│       │   ├── BackendApplication.java
│       │   ├── ai/
│       │   │   ├── AiConfig.java           # ChatClient 빈
│       │   │   └── AiTestController.java   # GET /api/ai/test?q=
│       │   └── hello/
│       │       ├── HelloController.java    # GET /api/hello
│       │       └── HelloResponse.java      # 응답 DTO (record)
│       ├── main/resources/application.yml
│       └── test/java/com/studyai/backend/
│           ├── BackendApplicationTests.java    # 스프링 컨텍스트가 뜨는지 확인
│           ├── hello/HelloControllerTest.java  # /api/hello 응답 검증 (MockMvc)
│           └── ai/AiTestControllerTest.java    # ChatClient를 목으로 바꿔 /api/ai/test 검증
├── frontend/                        # Vite + React + TS
│   ├── vite.config.ts               # 개발 서버 포트, /api 프록시 설정
│   └── src/App.tsx                  # 첫 화면: /api/hello 호출 후 메시지 표시
├── docker-compose.yml               # postgres(pgvector), redis
├── .env.example                     # 환경변수 예시 (.env는 git 제외)
└── CLAUDE.md
```

## 로컬 실행

### 필요 환경

- JDK 21 (Gradle toolchain이 21을 사용. 다른 버전이 기본이어도 21이 설치돼 있으면 됨)
- Node.js 24 / npm 11
- Docker Desktop (PostgreSQL, Redis)
- Gemini API 키 ([Google AI Studio](https://aistudio.google.com/apikey)에서 무료 발급) → `.env`의 `GEMINI_API_KEY`에 입력
- `.env`에 `JWT_SECRET`(32자 이상, `openssl rand -base64 48`)과 `DEMO_PASSWORD` 입력 (`.env.example` 참고)

### 백엔드 (포트 8080)

```bash
cd backend
./gradlew bootRun        # 또는 IntelliJ에서 BackendApplication 실행
```

- http://localhost:8080/api/hello → `{"message":"hello"}`
- http://localhost:8080/actuator/health → `{"status":"UP", ...}`, `components.db`, `components.redis`가 `UP`
- http://localhost:8080/api/ai/test?q=안녕 → `{"question":"안녕","answer":"..."}`

> 설정값(DB 계정·포트, API 키)은 루트 `.env`에서 읽습니다(`application.yml`의 `spring.config.import`). 같은 이름의 OS 환경변수가 있으면 그 값이 우선합니다.

### 프론트엔드 (포트 5173)

```bash
cd frontend
npm install              # 처음 한 번
npm run dev
```

- http://localhost:5173 → 로그인 화면. 가입하거나 데모 계정(`demo@study-ai.dev` / `.env`의 `DEMO_PASSWORD`)으로 로그인 (백엔드가 먼저 떠 있어야 함)

### 테스트

```bash
cd backend && ./gradlew test     # 백엔드 테스트 (컨텍스트 로딩 테스트는 Docker의 Postgres·Redis가 떠 있어야 함, LLM은 호출하지 않음)
cd frontend && npm run build     # 타입 체크(tsc) + 빌드
```

### 포트가 이미 사용 중일 때

다른 프로젝트가 8080/5173을 쓰고 있다면 포트를 바꿔서 실행할 수 있습니다.

```bash
# 백엔드를 8081로
./gradlew bootRun --args='--server.port=8081'

# 프론트를 5180으로 띄우고, 프록시 대상을 8081로
BACKEND_URL=http://localhost:8081 npx vite --port 5180 --strictPort
```

## 프론트-백 연동 방식: Vite 프록시

```
브라우저 → localhost:5173/api/hello → (Vite 개발 서버가 대신 전달) → localhost:8080/api/hello
```

- 브라우저는 페이지와 같은 출처(5173)로만 요청하므로 **CORS 설정이 필요 없음**
- 프론트 코드에서는 `fetch('/api/hello')`처럼 상대 경로만 사용
- 설정 위치: `frontend/vite.config.ts`의 `server.proxy` (`BACKEND_URL` 환경변수로 대상 변경 가능, 기본 `http://localhost:8080`)
- 운영 환경에서는 Nginx 같은 리버스 프록시로 `/api`를 백엔드로 넘기면 같은 구조가 됨

## API

`/api/auth/**`, `/api/hello`, `/actuator/health` 말고는 모두 `Authorization: Bearer <토큰>` 헤더가 필요하다. 토큰이 없거나 틀리면 401, 권한이 없으면(그룹 멤버가 아님) 403. 에러 응답은 모두 `{"message": "..."}` 형식이다.

| Method | Path | 응답 | 설명 |
| --- | --- | --- | --- |
| GET | `/api/hello` | `{"message":"hello"}` | 연동 확인용 |
| GET | `/actuator/health` | `{"status":"UP", ...}` | 서버 상태 (db, redis 포함) |
| POST | `/api/auth/signup` | `201 {id, email, nickname}` | 가입 `{email, password, nickname}`. 이메일 형식, 비밀번호 8자 이상 검사(400, `field` 포함). 이미 있는 이메일 409 |
| POST | `/api/auth/login` | `{accessToken, user}` | 로그인. 토큰 유효 시간 24시간. 실패 401 |
| GET | `/api/users/me` | `{id, email, nickname}` | 내 정보 |
| POST | `/api/groups` | `201` 그룹 상세 | 그룹 만들기 `{name, description}`. 만든 사람은 OWNER, 초대 코드(영문+숫자 8자리) 발급 |
| GET | `/api/groups/me` | `[{id, name, description, myRole, memberCount, documentCount}]` | 내가 속한 그룹 목록 |
| GET | `/api/groups/{groupId}` | `{..., inviteCode, members: [{userId, nickname, role, joinedAt}]}` | 그룹 상세. 멤버만 |
| POST | `/api/groups/join` | 그룹 상세 | 초대 코드로 참여 `{inviteCode}`. 이미 멤버여도 성공, 없는 코드 404 |
| GET | `/api/groups/{groupId}/documents` | 문서 목록 (최신순, `uploaderNickname` 포함) | 그룹 문서 목록. 멤버만. 처리 중인 문서는 `progress`(0~100) |
| POST | `/api/groups/{groupId}/documents` | `201 {id, fileName, status, pageCount, uploadedAt, userId, groupId, errorMessage, progress, uploaderNickname}` | 그룹에 PDF 업로드 (multipart `file`, PDF만, 10MB 이하 → 400/413). 멤버만. 텍스트 추출까지 하고 바로 응답(PROCESSING, progress 10). 임베딩은 백그라운드 → 끝나면 DONE |
| GET | `/api/ai/test?q=질문` | `{"question":"...","answer":"..."}` | LLM 연결 확인용 |
| POST | `/api/documents/{id}/chat` | SSE (`token` 여러 번 → `done {"sources":[3,5]}`, 실패 시 `error {"message"}`) | 문서 채팅 (RAG). 질문 최대 2000자. 근거가 없으면 "문서에서 찾지 못했어요" + `sources: []`. 권한은 스트림 시작 전에 검사(멤버가 아니면 일반 403 JSON) |
| GET | `/api/documents/{id}/chat/history` | `[{id, role: USER\|ASSISTANT, content, sources, createdAt}]` | 이 문서에서 **내** 대화 (오래된 순, 최근 50개). 같은 그룹의 다른 멤버 대화는 보이지 않는다 |
| GET | `/api/me/recent-documents` | `[{id, fileName, groupId, groupName, uploadedAt, status}]` | 내가 속한 모든 그룹의 최근 문서 5개 |
| GET | `/api/me/recent-questions` | `[{documentId, documentName, groupName, question, askedAt}]` | 내가 최근에 한 질문 5개 |
| GET | `/api/me/continue` | 위와 같은 모양 하나, 없으면 `204` | 이어서 공부하기: 마지막으로 질문한 문서와 질문 |
| POST | `/api/documents/{id}/quizzes` | `201 {id, documentId, documentName, questionCount, createdAt, createdByNickname, myBestScore, myAttemptCount}` | 퀴즈 만들기 `{count}` (기본 5, 1~10). AI 응답이 두 번 다 형식에 안 맞으면 503 |
| GET | `/api/documents/{id}/quizzes` | 위 모양의 목록 (최신순) | 이 문서의 퀴즈, 내 최고 점수(안 풀었으면 null)·푼 횟수 |
| GET | `/api/groups/{groupId}/quizzes` | 위 모양의 목록 | 그룹의 모든 문서 퀴즈 (그룹 화면 "퀴즈" 탭) |
| GET | `/api/quizzes/{quizId}` | `{id, documentId, documentName, questionCount, questions: [{id, orderNo, question, options}]}` | 문제와 보기. **정답·해설·근거 페이지는 없다** |
| POST | `/api/quizzes/{quizId}/attempts` | `201 {attemptId, score, total, results: [{questionId, selectedIndex, answerIndex, correct, explanation, sourcePage, ...}]}` | 제출 `{answers: [{questionId, selectedIndex}]}` (안 고른 문제는 null → 오답). 여러 번 제출 가능 |
| GET | `/api/groups/{groupId}/stats` | `{groupId, recentSince, members: [{userId, nickname, role, me, total, recent, lastActivityAt}]}` | 그룹 멤버별 학습 현황. `total`/`recent`(최근 7일) = `{quizCount, attemptCount, averageScore, questionCount}`. 멤버만 |
| GET | `/api/me/wrong-answers?groupId=` | `[{questionId, quizId, documentId, documentName, groupName, question, options, selectedIndex, answerIndex, explanation, sourcePage, answeredAt}]` | 내 오답 노트 (최근순 50개, 같은 문제는 가장 최근에 틀린 것 하나). `groupId`는 선택 |
| GET | `/api/me/weekly` | `{weekStart, quizCount, attemptCount, averageScore, wrongCount, questionCount}` | 메인 화면 이번 주 요약 (한국 시간 월요일 0시부터) |
| POST | `/api/documents/{id}/embeddings` | 문서 (PROCESSING) | 임베딩 다시 하기 ("다시 시도" 버튼). 처리 중이거나 글자 없는 문서는 400 |
| POST | `/api/admin/embeddings/backfill` | `{"queued":[16,54]}` | RAG 이전에 올린 문서(조각 없음)를 한꺼번에 임베딩. **관리자만**(데모 계정, `ADMIN_EMAILS`) |
| GET | `/api/documents/{id}` | 문서 정보(`groupName` 포함) + `pages: [{pageNumber, text}]` | 상세 + 페이지별 추출 텍스트 |
| GET | `/api/documents/{id}/file` | 원본 PDF (`application/pdf`, inline) | PDF 뷰어용 (react-pdf가 토큰 헤더를 붙여 받는다) |
| POST | `/api/documents/{id}/summary` | `{summary: [3~5줄], concepts: [{name, description}], chunkCount, createdAt, cached}` | 문서 요약. 처음엔 AI로 생성 후 저장, 이후엔 저장본 반환(`cached: true`). AI 실패 시 503 |

`/api/documents/{id}/...`는 모두 **그 문서가 속한 그룹의 멤버만** 쓸 수 있다 (아니면 403, 없는 문서는 404).

## Docker 세팅

```bash
cp .env.example .env     # 처음 한 번. GEMINI_API_KEY 입력
docker compose up -d
docker compose ps        # healthy 확인
docker compose down      # 종료 (-v: 데이터 볼륨까지 삭제)
```

| 서비스 | 주소 | 기본 계정 |
| --- | --- | --- |
| PostgreSQL | `localhost:5433` | `studyai` / `studyai` (DB: `studyai`) |
| Redis | `localhost:6379` | - |

> 이 PC는 Homebrew PostgreSQL이 5432 포트를 이미 사용 중이라 Docker Postgres는 `POSTGRES_PORT=5433`으로 띄웁니다.

## 배포 (무료 구성)

- 서비스: https://study-ai-tawny-gamma.vercel.app
- 백엔드: https://study-ai-backend-nul0.onrender.com (`/actuator/health`)

```
브라우저 ──▶ Vercel (프론트 정적 파일)
   │
   └─ /api 요청 (CORS) ──▶ Render (백엔드 Docker, 메모리 512MB) ──▶ Neon (PostgreSQL + pgvector, 1GB)
                                         └──────────────────────▶ Gemini API
```

| 서비스 | 무엇 | 설정 |
| --- | --- | --- |
| Neon | DB | 프로젝트 생성 → 연결 정보 확인. `vector` 확장은 백엔드가 처음 뜰 때 자동 생성(`initialize-schema: true`) |
| Render | 백엔드 | New → Web Service → GitHub 저장소, **Root Directory `backend`**, Runtime **Docker**(`backend/Dockerfile`), Instance Free, Health Check Path `/actuator/health` |
| Vercel | 프론트 | New Project → GitHub 저장소, **Root Directory `frontend`**, Framework Vite (빌드 `npm run build`, 출력 `dist`) |

**순서:** Neon 생성 → Render 배포(백엔드 주소 확인) → Vercel 배포(`VITE_API_BASE_URL`에 백엔드 주소) → Vercel 주소를 Render의 `CORS_ALLOWED_ORIGINS`에 넣고 재배포

### 배포 환경변수

**Render (백엔드)**

| 이름 | 필수 | 예시 / 설명 |
| --- | --- | --- |
| `DATABASE_URL` | ✅ | `jdbc:postgresql://ep-xxx-pooler.ap-southeast-1.aws.neon.tech/neondb?sslmode=require` — Neon 연결 문자열 `postgresql://user:pw@host/db?...`에서 **`user:pw@`를 빼고 앞에 `jdbc:`** 를 붙인 형태 |
| `DATABASE_USERNAME` | ✅ | Neon 역할 이름 (예: `neondb_owner`) |
| `DATABASE_PASSWORD` | ✅ | Neon 비밀번호 |
| `GEMINI_API_KEY` | ✅ | Gemini API 키 |
| `CORS_ALLOWED_ORIGINS` | ✅ | `https://study-ai.vercel.app` — 쉼표로 여러 개, `*` 패턴 가능 (예: 미리보기 배포까지 `https://study-ai-*.vercel.app`) |
| `JWT_SECRET` | ✅ | 로그인 토큰 서명 비밀키. **32자 이상** 무작위 문자열 (`openssl rand -base64 48`). 없거나 짧으면 서버가 시작하지 않는다. 바꾸면 기존 로그인이 모두 풀린다 |
| `DEMO_PASSWORD` | | 데모 계정 비밀번호. 없으면 데모 계정을 무작위 비밀번호로 만든다(로그인 불가). 나중에 넣고 재시작하면 반영 |
| `DEMO_EMAIL` | | 데모 계정 이메일, 기본 `demo@study-ai.dev` |
| `ADMIN_EMAILS` | | `/api/admin/**`을 쓸 수 있는 이메일 추가 (쉼표로 구분). 데모 계정은 항상 관리자 |
| `JWT_EXPIRATION` | | 토큰 유효 시간, 기본 `24h` |
| `SPRING_PROFILES_ACTIVE` | | Dockerfile 기본값 `prod`. 따로 넣지 않아도 됨 |
| `PORT` | | Render가 자동으로 넣어 준다. 넣지 않기 |
| `AI_CHAT_MODEL`, `AI_EMBEDDING_MODEL`, `AI_BASE_URL` | | 모델·공급자 바꿀 때만 ("OpenAI로 전환하기") |
| `DB_POOL_SIZE` | | DB 연결 수, 기본 5 |
| `JAVA_TOOL_OPTIONS` | | JVM 옵션을 바꿀 때만 (기본값은 Dockerfile) |

**Vercel (프론트)**

| 이름 | 필수 | 예시 / 설명 |
| --- | --- | --- |
| `VITE_API_BASE_URL` | ✅ | `https://study-ai-backend.onrender.com` (끝에 `/` 없어도 됨). **빌드할 때 코드에 박히는 값**이라 바꾼 뒤에는 Redeploy 필요. 비밀값을 `VITE_`로 만들지 말 것 (브라우저에 그대로 노출) |

**Neon:** 등록할 환경변수 없음 (Render에 연결 정보를 넣는다)

### 로컬과 배포의 차이

| | 로컬 | 배포 |
| --- | --- | --- |
| 설정 | `application.yml` + 루트 `.env` | `application-prod.yml` (`SPRING_PROFILES_ACTIVE=prod`), 값은 전부 환경변수. 필수 값은 기본값이 없어 빠뜨리면 시작할 때 바로 실패 |
| 프론트 → 백엔드 | `/api` → Vite 프록시 (같은 주소라 CORS 불필요) | `VITE_API_BASE_URL/api` → CORS |
| Redis | Docker로 실행, health에 포함 | 아직 안 씀(캐시·큐 도입 전) → `management.health.redis.enabled=false`. 켜 두면 health가 DOWN이 돼 Render가 서버를 비정상으로 판단 |

### PDF 저장: 로컬 폴더 → DB (`StorageService`)

- **문제:** Render 무료 서버는 재시작·재배포 때 디스크가 초기화된다 → `uploads/` 폴더에 둔 PDF가 사라져 뷰어가 404
- **해결:** 저장 방식을 `StorageService` 인터페이스로 분리하고, 구현체 `DbStorageService`가 PostgreSQL `document_files.content`(bytea)에 저장. 목록 조회 때 큰 바이트를 읽지 않도록 `documents`와 테이블을 나눔. 나중에 S3로 옮길 때는 구현체만 추가
- **대가:** DB 용량(Neon 1GB)을 쓴다 → 업로드 제한 20MB → **10MB**

### 메모리 512MB에 맞추기 (JVM 옵션)

- **문제:** 기본에 가까운 설정(힙 55%)으로 `--memory=512m` 컨테이너에서 9.5MB·1,250쪽 PDF를 올리자 **RSS 557MB → OOM Kill(exit 137)**
- **원인 측정(NMT):** 힙 257MB + 메타스페이스 93MB + 심볼 46MB + 코드·클래스 35MB ≈ 470MB, 그 밖에 glibc malloc arena ~90MB
- **해결:** 힙 35%(약 180MB), 메타스페이스 150MB·코드 캐시 48MB 상한, 스레드 스택 512KB, SerialGC, `MALLOC_ARENA_MAX=2`, Tomcat 스레드 50개
- **수치:** 대기 RSS 333MB, 9.5MB PDF 동시 업로드 2건 + 요약 + 채팅 후 **최대 447MB** (OOM 없음). 시작 2.5초

### 서버 지역: 싱가포르 → 미국(Oregon)

- **문제:** Render(싱가포르)에 배포하자 AI 기능만 500. 로그: `400 User location is not supported for the API use` — 같은 키가 로컬(한국)에서는 정상
- **원인:** Gemini API가 요청을 보낸 **서버의 위치**를 보고 거부. 코드·키 문제가 아님
- **해결:** Render를 `oregon`, Neon을 같은 지역 `aws-us-west-2`로 다시 만듦 (DB와 서버를 같은 지역에 둬야 쿼리 왕복이 짧다)

### 무료 구성의 한계

- Render 무료는 15분간 요청이 없으면 잠든다 → 첫 요청이 30초~1분 걸릴 수 있음
- Neon 무료는 5분간 쓰지 않으면 DB가 잠든다 → 깨어날 때 첫 쿼리가 몇 초 느림 (`connection-timeout: 30s`로 여유)
- 임베딩 작업 줄은 서버 메모리 안에 있다(스레드 1개) → 서버가 여러 대가 되면 Redis 작업 큐로 옮길 자리. 서버가 재시작되면 PROCESSING 문서를 찾아 다시 넣는다

## 인증과 그룹

### 흐름
1. 가입 `POST /api/auth/signup` → 비밀번호는 **BCrypt 해시**로만 저장
2. 로그인 `POST /api/auth/login` → 서버가 **JWT(Access Token, 24시간)** 를 발급
3. 프론트는 토큰을 Zustand 저장소 + localStorage에 두고, 모든 요청에 `Authorization: Bearer <토큰>`을 붙인다 (`frontend/src/api/client.ts`). SSE 채팅과 PDF 뷰어(react-pdf `httpHeaders`)도 같다
4. 백엔드는 `JwtAuthenticationFilter`가 토큰을 검증해 "누가 보낸 요청인지"를 정하고, 문서 API는 `DocumentAccess`가 "그 문서가 속한 그룹의 멤버인지" 확인한다
5. 서버가 401을 주면 프론트가 로그아웃하고 로그인 화면으로 보낸다. 로그인 후에는 원래 가려던 주소로 돌아간다

### 쿠키 대신 Authorization 헤더를 쓴 이유
- 프론트(Vercel `*.vercel.app`)와 백엔드(Render `*.onrender.com`)가 **서로 다른 사이트**다. 쿠키로 하려면 `SameSite=None; Secure`, CORS `allowCredentials`, CSRF 토큰까지 같이 맞춰야 하고, 브라우저의 서드파티 쿠키 차단에도 걸릴 수 있다
- 헤더 방식은 CORS에 `Authorization` 헤더만 허용하면 되고, 쿠키를 쓰지 않으니 CSRF 공격 대상도 아니다 (그래서 Spring Security의 CSRF 보호를 끔)
- 대신 토큰이 localStorage에 있어 XSS에 노출될 수 있다 → 사용자 입력을 HTML로 넣지 않는 React 기본 방식을 지키고, 토큰 유효 시간을 24시간으로 제한

### 그룹과 권한
- `study_groups`(초대 코드 unique) ↔ `group_members`(OWNER/MEMBER, unique(group_id, user_id)) ↔ `users`
- 문서는 그룹에 속한다(`documents.group_id`). 문서 상세·원본·채팅·요약·다시 시도는 그 그룹 멤버만 (아니면 403)
- 초대 코드: 대문자+숫자 8자리(헷갈리는 0/O, 1/I/L 제외), `SecureRandom`
- 내 그룹 목록의 멤버 수·문서 수는 그룹마다 COUNT를 부르지 않고 `GROUP BY` 한 번씩으로 구한다 (N+1 방지)

### 기존 데이터 이전
로그인 기능 전에는 모든 문서가 `user_id = 1, group_id = 1`로 저장돼 있었다. 서버가 시작할 때 `DemoDataInitializer`가
1. 데모 계정(`demo@study-ai.dev`, 비밀번호 `DEMO_PASSWORD`)과 데모 계정의 "데모 그룹"이 없으면 만들고
2. **존재하지 않는 그룹을 가리키는 문서**를 데모 그룹으로 옮긴다 (값만 바꾸고 지우지 않음)

"id가 1인 문서"가 아니라 "그룹이 없는 문서"를 찾기 때문에 여러 번 실행해도 안전하고, 나중에 생긴 진짜 그룹 1번과 섞이지 않는다.

### 채팅 기록
- `chat_messages`(document_id, user_id, role, content, sources jsonb). 질문은 받자마자 저장하고, 답변은 SSE가 `done`까지 와서 출처가 정해졌을 때 저장한다. 중간에 실패(`error`)하면 답변은 저장하지 않는다
- 답변 저장은 DB를 기다리는 작업이라 스트림 스레드를 막지 않게 `Schedulers.boundedElastic()`에서 하고, 저장이 끝난 뒤 `done`을 보낸다
- 메인 화면 쿼리는 엔티티 대신 `SELECT new ...`로 화면에 필요한 값만 받는다. "내가 멤버인 그룹" 서브쿼리로 다른 그룹 문서를 거른다

### 추후 개선
- **Refresh Token**: 지금은 Access Token(24시간)만 있어 만료되면 다시 로그인해야 한다. 짧은 Access Token + Refresh Token(재발급, 탈취 시 폐기)으로 바꿀 자리
- 그룹 나가기·멤버 내보내기, 초대 코드 다시 만들기, 비밀번호 변경

## 퀴즈

### 생성 흐름
1. 문서 조각(`document_chunks`) 중 50자 이상인 것의 **번호만** 먼저 읽고, 문서 전체에 고르게 퍼지도록 골라(문제 수 × 2 + 2개, 최대 22개 ≈ 17,600자) 그 조각만 원문을 읽는다 → 512MB 서버에서 큰 문서의 조각 전부를 메모리에 올리지 않는다
2. 조각을 `[N쪽]` 머리말과 함께 AI에게 보내고, 문제·보기 4개·정답 번호·해설·근거 페이지를 **JSON**으로 받는다 (Spring AI `entity()`)
3. **AI 응답을 그대로 믿지 않는다** (`QuizDraftValidator`): 문제 수, 보기가 정확히 4개이고 서로 다른지, 정답 번호 0~3, 해설 있음, 근거 페이지가 1~문서 쪽수 안인지
4. 틀리면 "무엇이 틀렸는지"를 문장으로 붙여 **한 번만** 다시 요청한다. 그래도 틀리면 503 (AI 호출은 퀴즈 하나당 최대 2번 → 무료 사용량 보호)
5. AI 호출(수 초~수십 초)은 트랜잭션 밖에서 하고, 퀴즈와 문제 저장만 한 트랜잭션으로 묶는다 (DB 연결을 오래 잡지 않게)

### 정답을 제출 전에 내려주지 않는 이유
- 처음엔 문제와 정답을 한 번에 받아 브라우저에서 채점하면 요청이 하나 줄어 간단해 보인다. 하지만 그러면 정답이 응답 JSON에 들어 있어서 **개발자 도구(Network 탭)만 열어도 정답이 보인다.** 화면에서 숨겨도 소용없다
- 그래서 `GET /api/quizzes/{id}`는 문제와 보기만 보내고(`QuizView`에 정답 필드 자체가 없음), 채점은 서버가 `POST .../attempts`에서 한다. 정답·해설·근거 페이지는 제출한 뒤에만 받는다
- 테스트(`QuizPlayApiTest.viewHasNoAnswersBeforeSubmitting`)로 응답에 `answerIndex`·`explanation`·`sourcePage`가 없음을 확인한다
- 점수도 서버가 계산해서 저장하므로, 요청을 조작해 점수를 바꿀 수 없다

### 기록
- `quiz_attempts`(제출 1번 = 1줄, 점수) + `quiz_answers`(문제별 내 답, 맞았는지) → 다시 풀 수 있고, 목록의 "내 최고 점수"는 `GROUP BY`로 한 번에 구한다. 오답(`correct = false`)은 Phase 4 오답 노트에서 쓴다

## 학습 현황

- **새 테이블 없이** 기존 기록(`quiz_attempts`, `quiz_answers`, `chat_messages`)을 조회할 때마다 집계한다. 데이터가 적은 지금은 통계 테이블을 따로 두고 맞춰 갱신하는 것보다 단순하고 틀릴 일이 없다. 느려지면 그때 요약 테이블이나 캐시(Redis)를 둘 자리
- 집계 쿼리는 `COUNT`, `AVG`, `FILTER (WHERE ...)`, `DISTINCT ON`처럼 SQL 기능을 많이 써서 JPQL 대신 `NamedParameterJdbcTemplate`으로 SQL을 그대로 썼다 (`StatsQueryRepository`)
  - `FILTER`: 같은 묶음에서 조건에 맞는 줄만 따로 센다 → 전체 값과 최근 7일 값을 쿼리 한 번에
  - `DISTINCT ON (문제 id)`: 같은 문제를 여러 번 틀렸으면 가장 최근 것 하나만 → 오답 노트가 중복으로 쌓이지 않는다
- 그룹 현황은 **그 그룹 문서로 한 활동만** 센다. 평균 점수는 제출할 때마다의 정답률(맞힌 수 / 문제 수)의 평균
- "이번 주"는 사용자 기준인 **한국 시간 월요일 0시**부터. 서버(Render)는 UTC로 돌기 때문에, 한국 시간 월요일 0시를 서버 시간대로 바꿔 DB 값과 비교한다

## AI 공급자: 개발은 Gemini(OpenAI 호환), 이후 OpenAI 전환 예정

- 코드는 **Spring AI OpenAI 스타터**만 사용하고, 지금은 Gemini API의 [OpenAI 호환 엔드포인트](https://ai.google.dev/gemini-api/docs/openai)에 연결합니다.
- 이유: 개발 중에는 무료 등급으로 비용 없이 쓰고, 나중에 **코드 수정 없이 설정만 바꿔** OpenAI로 전환하기 위해서입니다.
- 컨트롤러·서비스는 `ChatClient`, `EmbeddingModel` 같은 Spring AI 인터페이스에만 의존합니다.
- 임베딩만 직접 구현한 `OpenAiCompatibleEmbeddingModel`을 씁니다([docs/rag.md](docs/rag.md)). 요청 형식이 OpenAI와 같아서 전환 방법은 같습니다.

| 항목 | 현재 (Gemini) | 설정 키 |
| --- | --- | --- |
| Base URL | `https://generativelanguage.googleapis.com/v1beta/openai` | `spring.ai.openai.base-url` (`AI_BASE_URL`) |
| API 키 | 환경변수 `GEMINI_API_KEY` | `spring.ai.openai.api-key` |
| 채팅 모델 | `gemini-3.5-flash-lite` | `spring.ai.openai.chat.options.model` (`AI_CHAT_MODEL`) |
| 임베딩 모델 | `gemini-embedding-001` | `app.ai.embedding.model` (`AI_EMBEDDING_MODEL`) |
| 임베딩 차원 | 768 (기본 3072를 줄여서 받음) | `app.ai.embedding.dimensions` + `schema.sql`의 `vector(768)` + `EmbeddingClient.DIMENSIONS` (셋이 같아야 함) |

**채팅 모델로 `gemini-3.5-flash-lite`를 고른 이유:** 2026-12-03에 직접 확인해 보니 `gemini-3.8-flash`, `3.6-flash`, `3.5-flash`는 Google 쪽 수요 폭주로 503 응답이 이어졌고(첫 요청은 SDK 재시도까지 포함해 138초 대기 후 실패), `gemini-3.5-flash-lite`만 약 1초 안에 안정적으로 응답했습니다. 더 좋은 모델을 쓰려면 `.env`에 `AI_CHAT_MODEL=gemini-3.8-flash`를 넣으면 됩니다. (`gemini-2.5-flash`는 서비스 종료되어 404)

**임베딩 768차원으로 정한 이유:** gemini-embedding-001은 MRL(Matryoshka) 방식으로 학습돼 앞쪽 차원만 잘라 써도 의미가 유지되고, Google이 권장하는 크기(3072/1536/768) 중 하나입니다. 768이면 벡터 하나가 3KB(3072면 12KB)라 Neon 무료 1GB에서 4배 많은 조각을 저장할 수 있습니다. OpenAI `text-embedding-3-small`도 `dimensions: 768`을 지원해서 전환할 때 테이블 구조를 바꾸지 않아도 됩니다.

> 무료 등급은 분당·일일 요청 수 제한이 있고, 입력 데이터가 Google 서비스 개선에 쓰일 수 있습니다. 민감한 문서는 올리지 마세요.

## RAG

PDF를 페이지 안에서 800자 단위로 나눠 임베딩(gemini-embedding-001, 768차원)하고 pgvector에 저장한다. 질문하면 같은 문서 안에서 비슷한 조각 5개를 찾아 그 내용만 근거로 답하고, 근거 페이지를 출처로 표시한다. 임베딩은 백그라운드에서 처리하고 진행률을 보여 준다.

주요 결정과 트러블슈팅은 [docs/rag.md](docs/rag.md)에 정리했다.
- 같은 문서 안에서만 검색하고, 벡터 인덱스 없이 정확하게 비교한다
- Gemini 응답에 `usage`가 없어 Spring AI 임베딩 모델 대신 직접 구현했다
- 무료 등급 429 대응: 묶음 전송, 지수 백오프 재시도, 백그라운드 처리
- 슬라이드 PDF의 머리말 반복과 글자 띄어 추출 문제를 정리해 검색 품질을 높였다
- 512MB 컨테이너에서 60쪽 PDF를 처리할 때 최대 294MB, 조각당 저장 공간 약 3.9KB

### 문서 요약: 나눠서 요약하고 합치기 (map-reduce)

- 페이지 텍스트를 `app.summary.chunk-chars`(기본 15,000자) 단위로 묶는다. 페이지 경계와 번호(`[3쪽]`)는 유지
- 묶음이 1개면 바로 최종 요약, 여러 개면 **묶음별 부분 요약(map) → 부분 요약들을 합쳐 최종 요약(reduce)**. 합친 것도 길면 한 번 더 줄인다(최대 3단계)
- 최종 결과는 Spring AI structured output(`.entity(SummaryResult.class)`)으로 `{summary, concepts}` JSON을 받아 `document_summaries`(jsonb)에 저장
- 측정(대중영화의이해 PDF 6쪽, 9,989자, gemini-3.5-flash-lite): 한 번에 요약 2.7초 / 4,000자 묶음 4개로 나눠 요약 11초(AI 호출 5회) / 저장된 요약 재요청 0.006초

### OpenAI로 전환하기

`application.yml`의 `spring.ai.openai`(주소·키·채팅 모델)와 `app.ai.embedding.model`(임베딩 모델)만 바꾸면 됩니다.

```yaml
spring:
  ai:
    openai:
      base-url: https://api.openai.com/v1        # ① Gemini 주소 → OpenAI 주소 (또는 이 줄 삭제 시 기본값)
      api-key: ${OPENAI_API_KEY}                 # ② 환경변수 이름 변경
      chat:
        options:
          model: gpt-4o-mini                     # ③ 채팅 모델 (사용할 OpenAI 모델로)
app:
  ai:
    embedding:
      model: text-embedding-3-small              # ③ 임베딩 모델
      dimensions: 768                            # 그대로 (text-embedding-3-small은 dimensions로 줄여 받기 지원)
```

1. `.env`(또는 OS 환경변수)에 `OPENAI_API_KEY` 추가
2. 위처럼 `base-url`, `api-key`, 모델 이름 변경 (yml을 고치지 않고 `AI_BASE_URL`, `AI_CHAT_MODEL`, `AI_EMBEDDING_MODEL` 환경변수로만 바꿔도 됨. 이때는 `api-key`에 OpenAI 키를 넣어야 함)
3. **기존 벡터 데이터 재임베딩**: 차원은 같아도 모델이 다르면 벡터 공간이 달라서 기존 벡터와 비교할 수 없습니다. `TRUNCATE document_chunks;` 후 `POST /api/admin/embeddings/backfill`로 다시 임베딩합니다.
4. 차원을 바꾸려면 `app.ai.embedding.dimensions`, `schema.sql`의 `vector(768)`, `EmbeddingClient.DIMENSIONS`를 함께 바꾸고 `DROP TABLE document_chunks;` 후 재시작 → backfill.
5. 확인: `GET /api/ai/test?q=안녕`
