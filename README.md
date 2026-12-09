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

## 기술 스택

| 영역 | 현재 적용 | 추가 예정 |
| --- | --- | --- |
| Backend | Java 21, Spring Boot 4.2.0, Gradle(Groovy), Web(MVC), Actuator, Validation, Lombok, DevTools, Spring Data JPA, Spring Data Redis, Spring AI 2.1.0 (OpenAI 스타터, PGvector) | Spring Security(JWT) |
| AI | Gemini API (OpenAI 호환 엔드포인트) — 채팅 `gemini-3.5-flash-lite`, 임베딩 `gemini-embedding-001`(1536차원) | OpenAI로 전환 |
| Frontend | React 19, TypeScript, Vite 8 | TanStack Query, Zustand, React Router |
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

- http://localhost:5173 → "백엔드 응답: hello" 표시 (백엔드가 먼저 떠 있어야 함)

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

| Method | Path | 응답 | 설명 |
| --- | --- | --- | --- |
| GET | `/api/hello` | `{"message":"hello"}` | 연동 확인용 |
| GET | `/actuator/health` | `{"status":"UP", ...}` | 서버 상태 (db, redis 포함) |
| GET | `/api/ai/test?q=질문` | `{"question":"...","answer":"..."}` | LLM 연결 확인용 |
| POST | `/api/documents/{id}/chat` | SSE (`token` 여러 번 → `done {"sources":[3,5]}`, 실패 시 `error {"message"}`) | 문서 채팅 (RAG). 질문 최대 2000자. 근거가 없으면 "문서에서 찾지 못했어요" + `sources: []` |
| POST | `/api/documents` | `201 {id, fileName, status, pageCount, uploadedAt, userId, groupId, errorMessage, progress}` | PDF 업로드 (multipart `file`, PDF만, 10MB 이하 → 400/413). 텍스트 추출까지 하고 바로 응답(PROCESSING, progress 10). 임베딩은 백그라운드 → 끝나면 DONE |
| GET | `/api/documents` | 문서 목록 (최신순) | 지금은 그룹 구분 없이 전체. 처리 중인 문서는 `progress`(0~100) |
| POST | `/api/documents/{id}/embeddings` | 문서 (PROCESSING) | 임베딩 다시 하기 ("다시 시도" 버튼). 처리 중이거나 글자 없는 문서는 400 |
| POST | `/api/admin/embeddings/backfill` | `{"queued":[16,54]}` | RAG 이전에 올린 문서(조각 없음)를 한꺼번에 임베딩. 배포 후 한 번 실행 |
| GET | `/api/documents/{id}` | 문서 정보 + `pages: [{pageNumber, text}]` | 상세 + 페이지별 추출 텍스트 |
| GET | `/api/documents/{id}/file` | 원본 PDF (`application/pdf`, inline) | PDF 뷰어용 |
| POST | `/api/documents/{id}/summary` | `{summary: [3~5줄], concepts: [{name, description}], chunkCount, createdAt, cached}` | 문서 요약. 처음엔 AI로 생성 후 저장, 이후엔 저장본 반환(`cached: true`). AI 실패 시 503 |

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
