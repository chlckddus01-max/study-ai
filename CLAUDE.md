# Study AI — AI 기반 스터디/학습 관리 플랫폼

포트폴리오용 프로젝트. 백엔드·프론트엔드·인프라·AI 역량을 한 서비스에서 보여주는 것이 목표.

## 서비스 개요
- 스터디 그룹이 PDF/강의자료를 올리면 AI가 요약, 질의응답(RAG, 출처 표시), 퀴즈 생성을 해준다.
- 그룹원별 퀴즈 점수, 오답 기록 등 학습 현황을 공유한다.

## 기술 스택
- Backend: Java 21, Spring Boot 4.x, Spring AI 2.x (OpenAI 스타터), Spring Data JPA, Spring Data Redis, Gradle(Groovy)
- DB: PostgreSQL + pgvector (관계형 데이터 + 임베딩 벡터를 한 DB에서 관리), Redis (캐시, 작업 큐)
- Frontend: React + TypeScript + Vite, TanStack Query, Zustand, React Router
- Infra: Docker Compose (로컬) → AWS(EC2/RDS/S3), GitHub Actions CI/CD, Terraform, Prometheus/Grafana
- Spring Security(JWT)는 인증 기능 구현 단계에서 추가 예정
- AI 공급자: **개발은 Gemini(OpenAI 호환 엔드포인트), 이후 OpenAI 전환 예정.** Spring AI OpenAI 스타터를 그대로 쓰고 `base-url`/`api-key`/모델 이름만 Gemini로 지정한다. 전환 방법은 README의 "OpenAI로 전환하기"를 참고한다.
  - 임베딩은 1536차원으로 고정했다(gemini-embedding-001 → `dimensions: 1536`, OpenAI text-embedding-3-small도 1536). pgvector HNSW 인덱스는 2000차원까지만 지원한다.

## 폴더 구조
```
study-ai/
├── backend/            # Spring Boot
├── frontend/           # React + TS (Vite)
├── docker-compose.yml  # postgres(pgvector), redis
└── CLAUDE.md
```

## 로컬 실행
- Backend: IntelliJ에서 BackendApplication 실행 (또는 `cd backend && ./gradlew bootRun`), 확인: http://localhost:8080/api/hello, /actuator/health
- Frontend: `cd frontend && npm run dev` → http://localhost:5173 (Vite proxy로 `/api` → 8080)
- DB/Redis: `docker compose up -d` (Postgres는 5433, Redis는 6379). Docker CLI 경로는 `~/.docker/bin`
- 설정값은 루트 `.env`에서 읽는다(`spring.config.import`). AI 키는 `GEMINI_API_KEY`(`.env` 또는 OS 환경변수)
- AI 연결 확인: `GET /api/ai/test?q=질문`

## 현재 진행 상황 (2026-12-03 기준)
- 완료: backend 기본 세팅 (Boot 4.2.0, Java 21 / Web, Actuator, Validation, Lombok, DevTools만), `GET /api/hello` + MockMvc 테스트
- 완료: frontend 기본 세팅 (Vite 8 + React 19 + TS), 첫 화면에서 `/api/hello` 호출해 메시지 표시
- 프론트-백 연동은 CORS 대신 Vite 개발 서버 프록시 사용 (`frontend/vite.config.ts`, `BACKEND_URL` 환경변수로 대상 변경 가능)
- 완료: Docker로 postgres(pgvector)/redis 실행, JPA·PostgreSQL·Redis·Spring AI 2.1.0(OpenAI, PGvector) 의존성과 yml 설정 추가, `/actuator/health`에서 db·redis UP 확인, `GET /api/ai/test` 추가
- 완료: 문서 채팅 SSE(`POST /api/documents/{id}/chat`, RAG 전), PDF 업로드(`POST /api/documents`, 10MB, PDF만) → Spring AI PDF 리더로 페이지별 텍스트 추출 → `document_pages` 저장(페이지 번호 유지), 목록/상세 API. 원본 PDF는 `StorageService`(구현체 `DbStorageService`) → DB `document_files`(bytea)에 저장(로컬 `uploads/` 폴더는 더 이상 안 씀). userId/groupId는 1 고정
- 완료: 문서 요약 `POST /api/documents/{id}/summary` (페이지를 15,000자 묶음으로 나눠 부분 요약 → 합쳐 최종 요약, `document_summaries`에 jsonb로 저장해 재사용), SCR-002 "요약 보기" 패널. PDF 원본 `GET /api/documents/{id}/file`
- 완료: 무료 배포 준비 (프론트 Vercel / 백엔드 Render Docker 512MB / DB Neon). `application-prod.yml`(값은 전부 환경변수), `backend/Dockerfile`(JVM 메모리 옵션 실측 튜닝), CORS(`CORS_ALLOWED_ORIGINS`), 프론트 `VITE_API_BASE_URL`(`src/api/config.ts`의 `apiUrl()`로만 API 주소를 만든다), `frontend/vercel.json`(SPA 라우팅). 환경변수 목록은 README "배포"
- 배포 완료 (2026-12-03): 프론트 https://study-ai-tawny-gamma.vercel.app (Vercel 팀 petitel), 백엔드 https://study-ai-backend-nul0.onrender.com (Render Oregon, Blueprint `render.yaml`), DB Neon `study-ai-us` (aws-us-west-2). Gemini가 싱가포르 서버 요청을 거부해 미국 지역 사용
- 다음: 청킹·임베딩(pgvector) → RAG 답변 + 출처 페이지
- git 저장소 초기화 완료 (main 브랜치, 2026-12-03 첫 커밋)

## 로컬 환경 주의사항
- 다른 프로젝트(petitel)가 8080/5173/5174 포트를 쓰고 있을 수 있음. 실행 전 `lsof -nP -iTCP:<port> -sTCP:LISTEN`으로 확인하고, 다른 프로젝트 프로세스는 종료하지 말 것
  - 대체 실행: `./gradlew bootRun --args='--server.port=8081'`, `BACKEND_URL=http://localhost:8081 npx vite --port 5180 --strictPort`
- Homebrew PostgreSQL이 5432를 사용 중 → Docker Postgres는 `.env`의 `POSTGRES_PORT=5433`으로 띄운다
- 기본 java가 26이지만 Gradle toolchain이 설치된 JDK 21을 사용함

## MVP 기능
1. 회원/스터디 그룹 (가입, 로그인, 그룹 생성, 초대, 역할)
2. 문서 업로드 → 텍스트 추출, 청킹, 임베딩 → pgvector 저장 (비동기 처리, 상태 표시)
3. AI Q&A: 벡터 검색 + LLM 답변 SSE 스트리밍, 출처 페이지 표시
4. 문서 요약, 객관식 퀴즈 자동 생성, 풀이 기록
5. 학습 현황 (그룹원별 점수, 오답)

## 진행 원칙
- 가장 먼저 "PDF 하나 업로드 → 질문 → 답변"까지 최소 기능을 관통시킨다.
- 처음부터 과한 기술(Kafka, K8s, MSA)을 넣지 않고, 필요가 생기면 도입하고 이유를 기록한다.
- 개선 작업은 "문제 → 해결 → 수치"로 README에 기록한다.

## 디자인
- 디자인은 DESIGN.md를 따른다. (색·글꼴 등 토큰은 `frontend/src/styles/tokens.css`의 CSS 변수를 쓰고, 값을 직접 쓰지 않는다)

## 개발자 참고
- 개발자는 Java/JS/DB/인프라 경험이 있으나 React와 TypeScript는 처음 배우는 중이다.
  프론트 코드는 개념 설명을 곁들여 작성하고, 너무 복잡한 패턴은 피한다.
- API 키 등 비밀값은 코드나 yml에 직접 쓰지 않고 환경변수로 관리한다.
