# study-ai

AI 기반 스터디/학습 관리 플랫폼입니다.
스터디 그룹이 PDF·강의자료를 올리면 AI가 요약, 출처를 표시하는 질의응답(RAG), 퀴즈 생성을 해주고, 그룹원별 학습 현황을 공유합니다.

## 진행 상황

- [x] 백엔드 기본 세팅 (Spring Boot 4.2.0, Java 21): `GET /api/hello`, Actuator health
- [x] 프론트엔드 기본 세팅 (Vite + React + TypeScript): 첫 화면에서 `/api/hello` 호출해 메시지 표시
- [x] 프론트-백 연동: Vite 개발 서버 프록시 사용
- [ ] Docker 설치 → PostgreSQL(pgvector), Redis 실행
- [ ] 백엔드에 JPA, PostgreSQL, Redis, Spring AI(OpenAI, PGvector) 의존성 추가
- [ ] PDF 업로드 → 질문 → 답변까지 처음부터 끝까지 이어지는 최소 기능

## 기술 스택

| 영역 | 현재 적용 | 추가 예정 |
| --- | --- | --- |
| Backend | Java 21, Spring Boot 4.2.0, Gradle(Groovy), Web(MVC), Actuator, Validation, Lombok, DevTools | Spring Data JPA, Spring Data Redis, Spring AI 2.x (OpenAI, PGvector), Spring Security(JWT) |
| Frontend | React 19, TypeScript, Vite 8 | TanStack Query, Zustand, React Router |
| Database | - | PostgreSQL 17 + pgvector, Redis 7 |
| Infra | - | Docker Compose, AWS(EC2/RDS/S3), GitHub Actions, Terraform, Prometheus/Grafana |

## 디렉터리 구조

```
study-ai/
├── backend/                         # Spring Boot
│   ├── build.gradle
│   └── src/
│       ├── main/java/com/studyai/backend/
│       │   ├── BackendApplication.java
│       │   └── hello/
│       │       ├── HelloController.java    # GET /api/hello
│       │       └── HelloResponse.java      # 응답 DTO (record)
│       ├── main/resources/application.yml
│       └── test/java/com/studyai/backend/
│           ├── BackendApplicationTests.java    # 스프링 컨텍스트가 뜨는지 확인
│           └── hello/HelloControllerTest.java  # /api/hello 응답 검증 (MockMvc)
├── frontend/                        # Vite + React + TS
│   ├── vite.config.ts               # 개발 서버 포트, /api 프록시 설정
│   └── src/App.tsx                  # 첫 화면: /api/hello 호출 후 메시지 표시
├── docker-compose.yml               # postgres(pgvector), redis (Docker 설치 후 사용)
├── .env.example                     # 환경변수 예시 (.env는 git 제외)
└── CLAUDE.md
```

## 로컬 실행

### 필요 환경

- JDK 21 (Gradle toolchain이 21을 사용. 다른 버전이 기본이어도 21이 설치돼 있으면 됨)
- Node.js 24 / npm 11

### 백엔드 (포트 8080)

```bash
cd backend
./gradlew bootRun        # 또는 IntelliJ에서 BackendApplication 실행
```

- http://localhost:8080/api/hello → `{"message":"hello"}`
- http://localhost:8080/actuator/health → `{"status":"UP", ...}` (`show-details: always`로 상세 표시)

### 프론트엔드 (포트 5173)

```bash
cd frontend
npm install              # 처음 한 번
npm run dev
```

- http://localhost:5173 → "백엔드 응답: hello" 표시 (백엔드가 먼저 떠 있어야 함)

### 테스트

```bash
cd backend && ./gradlew test     # 백엔드 테스트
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
| GET | `/actuator/health` | `{"status":"UP", ...}` | 서버 상태 |

## Docker 세팅 (예정)

Docker 설치 후 진행합니다.

```bash
cp .env.example .env     # 이미 생성되어 있음
docker compose up -d
docker compose ps        # healthy 확인
docker compose down      # 종료 (-v: 데이터 볼륨까지 삭제)
```

| 서비스 | 주소 | 기본 계정 |
| --- | --- | --- |
| PostgreSQL | `localhost:5432` | `studyai` / `studyai` (DB: `studyai`) |
| Redis | `localhost:6379` | - |

> ⚠️ 이 PC에서는 **Homebrew PostgreSQL이 5432 포트를 이미 사용 중**입니다.
> Docker Postgres를 띄우기 전에 `brew services stop postgresql@<버전>`으로 멈추거나, `.env`에서 `POSTGRES_PORT=5433`으로 바꿔야 합니다.

DB 연동 시 추가할 것:

- 의존성: `spring-boot-starter-data-jpa`, `postgresql`, `spring-boot-starter-data-redis`, `spring-ai-starter-model-openai`, `spring-ai-starter-vector-store-pgvector` (+ `spring-ai-bom`)
- `application.yml`: datasource / redis 설정 (`.env` 값 사용), pgvector 설정(`initialize-schema`, 1536차원)
- OpenAI 키는 환경변수 `OPENAI_API_KEY`로만 주입 (코드·yml에 직접 작성 금지)
