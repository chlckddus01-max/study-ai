# study-ai

AI 기반 스터디/학습 관리 플랫폼입니다.
스터디 그룹이 PDF·강의자료를 올리면 AI가 요약, 출처를 표시하는 질의응답(RAG), 퀴즈 생성을 해주고, 그룹원별 학습 현황을 공유합니다.

## 진행 상황

- [x] 백엔드 기본 세팅 (Spring Boot 4.2.0, Java 21): `GET /api/hello`, Actuator health
- [x] 프론트엔드 기본 세팅 (Vite + React + TypeScript): 첫 화면에서 `/api/hello` 호출해 메시지 표시
- [x] 프론트-백 연동: Vite 개발 서버 프록시 사용
- [x] Docker로 PostgreSQL(pgvector), Redis 실행
- [x] 백엔드에 JPA, PostgreSQL, Redis, Spring AI 2.1.0(OpenAI, PGvector) 의존성 추가 → `/actuator/health`에서 db·redis UP
- [x] AI 연결 확인용 `GET /api/ai/test?q=질문` (**개발은 Gemini(OpenAI 호환), 이후 OpenAI 전환 예정**)
- [x] 문서 채팅 SSE 스트리밍 (`POST /api/documents/{id}/chat`, RAG 전 일반 답변)
- [x] PDF 업로드 → 페이지별 텍스트 추출 → DB 저장 (`uploads/`에 파일 저장, git 제외)
- [x] 문서 요약 (긴 문서는 나눠 요약 후 합치기, 결과 DB 저장) + SCR-002 "요약 보기"
- [ ] PDF 업로드 → 질문 → 답변까지 처음부터 끝까지 이어지는 최소 기능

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
| POST | `/api/documents/{id}/chat` | SSE (`token` 여러 번 → `done {"sources":[]}`, 실패 시 `error`) | 문서 채팅 (지금은 RAG 없이 일반 답변) |
| POST | `/api/documents` | `201 {id, fileName, status, pageCount, uploadedAt, userId, groupId, errorMessage}` | PDF 업로드 (multipart `file`, PDF만, 20MB 이하 → 400/413). 페이지별 텍스트 추출까지 동기 처리 후 DONE/FAILED |
| GET | `/api/documents` | 문서 목록 (최신순) | 지금은 그룹 구분 없이 전체 |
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

## AI 공급자: 개발은 Gemini(OpenAI 호환), 이후 OpenAI 전환 예정

- 코드는 **Spring AI OpenAI 스타터**만 사용하고, 지금은 Gemini API의 [OpenAI 호환 엔드포인트](https://ai.google.dev/gemini-api/docs/openai)에 연결합니다.
- 이유: 개발 중에는 무료 등급으로 비용 없이 쓰고, 나중에 **코드 수정 없이 설정만 바꿔** OpenAI로 전환하기 위해서입니다.
- 컨트롤러·서비스는 `ChatClient`, `VectorStore` 같은 Spring AI 인터페이스에만 의존합니다.

| 항목 | 현재 (Gemini) | 설정 키 |
| --- | --- | --- |
| Base URL | `https://generativelanguage.googleapis.com/v1beta/openai` | `spring.ai.openai.base-url` (`AI_BASE_URL`) |
| API 키 | 환경변수 `GEMINI_API_KEY` | `spring.ai.openai.api-key` |
| 채팅 모델 | `gemini-3.5-flash-lite` | `spring.ai.openai.chat.options.model` (`AI_CHAT_MODEL`) |
| 임베딩 모델 | `gemini-embedding-001` | `spring.ai.openai.embedding.options.model` (`AI_EMBEDDING_MODEL`) |
| 임베딩 차원 | 1536 (기본 3072를 줄여서 받음) | `spring.ai.openai.embedding.options.dimensions`, `spring.ai.vectorstore.pgvector.dimensions` (`AI_EMBEDDING_DIMENSIONS`) |

**채팅 모델로 `gemini-3.5-flash-lite`를 고른 이유:** 2026-12-03에 직접 확인해 보니 `gemini-3.8-flash`, `3.6-flash`, `3.5-flash`는 Google 쪽 수요 폭주로 503 응답이 이어졌고(첫 요청은 SDK 재시도까지 포함해 138초 대기 후 실패), `gemini-3.5-flash-lite`만 약 1초 안에 안정적으로 응답했습니다. 더 좋은 모델을 쓰려면 `.env`에 `AI_CHAT_MODEL=gemini-3.8-flash`를 넣으면 됩니다. (`gemini-2.5-flash`는 서비스 종료되어 404)

**임베딩 1536차원으로 정한 이유:** pgvector의 HNSW 인덱스는 2000차원까지만 지원합니다. 그래서 gemini-embedding-001의 기본 3072차원 대신 1536차원으로 받습니다. OpenAI `text-embedding-3-small`도 1536차원이라, 전환할 때 `vector_store` 테이블 구조를 바꿀 필요가 없습니다.

> 무료 등급은 분당·일일 요청 수 제한이 있고, 입력 데이터가 Google 서비스 개선에 쓰일 수 있습니다. 민감한 문서는 올리지 마세요.

### 문서 요약: 나눠서 요약하고 합치기 (map-reduce)

- 페이지 텍스트를 `app.summary.chunk-chars`(기본 15,000자) 단위로 묶는다. 페이지 경계와 번호(`[3쪽]`)는 유지
- 묶음이 1개면 바로 최종 요약, 여러 개면 **묶음별 부분 요약(map) → 부분 요약들을 합쳐 최종 요약(reduce)**. 합친 것도 길면 한 번 더 줄인다(최대 3단계)
- 최종 결과는 Spring AI structured output(`.entity(SummaryResult.class)`)으로 `{summary, concepts}` JSON을 받아 `document_summaries`(jsonb)에 저장
- 측정(대중영화의이해 PDF 6쪽, 9,989자, gemini-3.5-flash-lite): 한 번에 요약 2.7초 / 4,000자 묶음 4개로 나눠 요약 11초(AI 호출 5회) / 저장된 요약 재요청 0.006초

### OpenAI로 전환하기

`application.yml`의 `spring.ai.openai` 아래 3가지(+ 키 이름)만 바꾸면 됩니다.

```yaml
spring:
  ai:
    openai:
      base-url: https://api.openai.com/v1        # ① Gemini 주소 → OpenAI 주소 (또는 이 줄 삭제 시 기본값)
      api-key: ${OPENAI_API_KEY}                 # ② 환경변수 이름 변경
      chat:
        options:
          model: gpt-4o-mini                     # ③ 채팅 모델 (사용할 OpenAI 모델로)
      embedding:
        options:
          model: text-embedding-3-small          # ③ 임베딩 모델
          dimensions: 1536                       # 그대로
```

1. `.env`(또는 OS 환경변수)에 `OPENAI_API_KEY` 추가
2. 위처럼 `base-url`, `api-key`, 모델 이름 변경 (yml을 고치지 않고 `AI_BASE_URL`, `AI_CHAT_MODEL`, `AI_EMBEDDING_MODEL` 환경변수로만 바꿔도 됨. 이때는 `api-key`에 OpenAI 키를 넣어야 함)
3. **기존 벡터 데이터 재임베딩**: 차원은 같아도 모델이 다르면 벡터 공간이 달라서 기존 벡터와 비교할 수 없습니다. `vector_store` 테이블을 비우고(`TRUNCATE vector_store;`) 문서를 다시 임베딩해야 합니다.
4. 차원이 다른 모델(예: `text-embedding-3-large` 3072)을 쓰려면 `dimensions`를 2000 이하로 지정하거나, 테이블을 다시 만들어야 합니다(`remove-existing-vector-store-table` 또는 수동 DROP).
5. 확인: `GET /api/ai/test?q=안녕`
