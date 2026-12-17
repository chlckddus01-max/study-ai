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
- 인증: Spring Security + JWT(jjwt 0.13, Authorization 헤더, Access Token 24h). 비밀키 `JWT_SECRET`(32자 이상), 데모 계정 비밀번호 `DEMO_PASSWORD`는 환경변수
- 테스트 전용 설정은 `backend/src/test/resources/application.properties` (임베딩을 동기 실행, 시작 시 재개 끔)
- AI 공급자: **개발은 Gemini(OpenAI 호환 엔드포인트), 이후 OpenAI 전환 예정.** Spring AI OpenAI 스타터를 그대로 쓰고 `base-url`/`api-key`/모델 이름만 Gemini로 지정한다. 전환 방법은 README의 "OpenAI로 전환하기"를 참고한다.
  - 임베딩은 768차원으로 고정했다(`app.ai.embedding.dimensions`, `schema.sql`의 `vector(768)`, `EmbeddingClient.DIMENSIONS` 셋이 같아야 함). OpenAI text-embedding-3-small도 `dimensions: 768` 지원
  - 임베딩은 Spring AI `OpenAiEmbeddingModel`이 아니라 직접 만든 `OpenAiCompatibleEmbeddingModel`(RestClient)을 쓴다. Gemini 응답에 `usage`가 없어 Spring AI 2.1이 실패하기 때문 (`spring.ai.model.embedding=none`)

## 폴더 구조
```
study-ai/
├── backend/            # Spring Boot
├── frontend/           # React + TS (Vite)
├── docker-compose.yml  # postgres(pgvector), redis
└── CLAUDE.md
```

## 로컬 실행
- Backend: IntelliJ에서 BackendApplication 실행 (또는 `cd backend && ./gradlew bootRun`), 확인: http://localhost:8080/actuator/health
- Frontend: `cd frontend && npm run dev` → http://localhost:5173 (Vite proxy로 `/api` → 8080)
- DB/Redis: `docker compose up -d` (Postgres는 5433, Redis는 6379). Docker CLI 경로는 `~/.docker/bin`
- 설정값은 루트 `.env`에서 읽는다(`spring.config.import`). AI 키는 `GEMINI_API_KEY`(`.env` 또는 OS 환경변수)

## 현재 진행 상황 (2026-12-16 기준)
- 완료: backend 기본 세팅 (Boot 4.2.0, Java 21 / Web, Actuator, Validation, Lombok, DevTools만), `GET /api/hello` + MockMvc 테스트
- 완료: frontend 기본 세팅 (Vite 8 + React 19 + TS), 첫 화면에서 `/api/hello` 호출해 메시지 표시
- 프론트-백 연동은 CORS 대신 Vite 개발 서버 프록시 사용 (`frontend/vite.config.ts`, `BACKEND_URL` 환경변수로 대상 변경 가능)
- 완료: Docker로 postgres(pgvector)/redis 실행, JPA·PostgreSQL·Redis·Spring AI 2.1.0(OpenAI, PGvector) 의존성과 yml 설정 추가, `/actuator/health`에서 db·redis UP 확인, `GET /api/ai/test` 추가
- 완료: 문서 채팅 SSE(`POST /api/documents/{id}/chat`, RAG 전), PDF 업로드(`POST /api/documents`, 10MB, PDF만) → Spring AI PDF 리더로 페이지별 텍스트 추출 → `document_pages` 저장(페이지 번호 유지), 목록/상세 API. 원본 PDF는 `StorageService`(구현체 `DbStorageService`) → DB `document_files`(bytea)에 저장(로컬 `uploads/` 폴더는 더 이상 안 씀). userId/groupId는 1 고정
- 완료: 문서 요약 `POST /api/documents/{id}/summary` (페이지를 15,000자 묶음으로 나눠 부분 요약 → 합쳐 최종 요약, `document_summaries`에 jsonb로 저장해 재사용), SCR-002 "요약 보기" 패널. PDF 원본 `GET /api/documents/{id}/file`
- 완료: 무료 배포 준비 (프론트 Vercel / 백엔드 Render Docker 512MB / DB Neon). `application-prod.yml`(값은 전부 환경변수), `backend/Dockerfile`(JVM 메모리 옵션 실측 튜닝), CORS(`CORS_ALLOWED_ORIGINS`), 프론트 `VITE_API_BASE_URL`(`src/api/config.ts`의 `apiUrl()`로만 API 주소를 만든다), `frontend/vercel.json`(SPA 라우팅). 환경변수 목록은 README "배포"
- 배포 완료 (2026-12-03): 프론트 https://study-ai-tawny-gamma.vercel.app (Vercel 팀 petitel), 백엔드 https://study-ai-backend-nul0.onrender.com (Render Oregon, Blueprint `render.yaml`), DB Neon `study-ai-us` (aws-us-west-2). Gemini가 싱가포르 서버 요청을 거부해 미국 지역 사용
- 완료 (2026-12-09): RAG. 청킹(페이지 안 800/최대 1000자, 150자 겹침) → 임베딩(20개씩 묶음, 429면 재시도) → `document_chunks`(schema.sql, JdbcTemplate) → 같은 문서 안에서 상위 5개 검색(벡터 인덱스 없음) → 근거로만 답변(temperature 0.2), `sources`는 답변 속 "(N쪽)" 인용. 임베딩 전 `PageTextCleaner`(슬라이드 머리말 제거, "데 이 터"→"데이터"), 검색 후 50자 미만 조각은 뒤로(`preferSubstantialChunks`). 임베딩은 백그라운드(`EmbeddingJobQueue`, 스레드 1개) + `documents.progress`, 화면은 처리 중이면 2초 폴링. 기존 문서는 `POST /api/admin/embeddings/backfill`. 설명은 docs/rag.md
- 완료 (2026-12-10, ROADMAP Phase 1): 회원/그룹. `users`·`study_groups`·`group_members` 테이블, 가입·로그인(BCrypt, JWT), `JwtAuthenticationFilter`(401/403 JSON), 그룹 만들기·초대 코드 참여·내 그룹 목록, 문서 API는 그룹 멤버만(`DocumentAccess`/`GroupAccess`), 문서 목록·업로드는 `/api/groups/{groupId}/documents`. `/api/admin/**`은 관리자(`ADMIN_EMAILS`만, 데모 계정 제외). 시작 시 `DemoDataInitializer`가 데모 계정·"데모 그룹"을 만들고 그룹 없는 문서를 옮긴다. 프론트는 로그인·가입 화면, `authStore`/`groupStore`(Zustand), `apiFetch`(토큰 헤더, 401이면 로그아웃), `ProtectedRoute`, 새 그룹·초대 코드 창. 설명은 README "인증과 그룹"
- 배포 (2026-12-10): Phase 1 반영. Vercel은 Root Directory를 `frontend`로 지정해야 git push 자동 배포가 된다 (이전 7일간 git 배포 실패 원인)
- 완료 (2026-12-10, ROADMAP Phase 2): `chat_messages` 채팅 기록(사용자별, done까지 온 답변만 저장) + `GET /api/documents/{id}/chat/history`, 메인 화면 `/api/me/recent-documents`·`recent-questions`·`continue`(없으면 204). 프론트 목업(`mocks/`)은 모두 삭제
- 배포 (2026-12-10): Phase 2 반영, 운영 DB에 `chat_messages` 생성
- 완료 (2026-12-10, ROADMAP Phase 3): 퀴즈. `quizzes`·`quiz_questions`(보기 jsonb)·`quiz_attempts`·`quiz_answers`. 생성은 조각을 고르게 골라 AI JSON 요청 → `QuizDraftValidator` 검사 → 틀리면 이유를 붙여 1번 재시도 → 그래도 틀리면 503. `GET /api/quizzes/{id}`에는 정답이 없고 채점은 서버(`POST .../attempts`). 프론트 `/quizzes/:quizId`(풀기·결과), 문서 상세 `?page=N`, 그룹 "퀴즈" 탭. 설명은 README "퀴즈"
- 테스트는 컨텍스트마다 DB 연결 풀이 생기므로 테스트 설정에서 풀 크기를 3으로 제한했다 (Postgres "too many clients" 방지)
- 배포 (2026-12-10): Phase 3 반영, 운영 DB에 퀴즈 테이블 4개 생성
- 완료 (2026-12-10, ROADMAP Phase 4): 학습 현황. 새 테이블 없이 `StatsQueryRepository`(NamedParameterJdbcTemplate, FILTER/DISTINCT ON)로 집계. `GET /api/groups/{groupId}/stats`(멤버별 전체/최근 7일), `/api/me/wrong-answers`(같은 문제는 최근 오답 하나), `/api/me/weekly`(한국 시간 월요일부터). 프론트는 그룹 "학습 현황" 탭(표 + 내 오답 노트), 메인 "이번 주 학습". 설명은 README "학습 현황"
- 배포 (2026-12-10): Phase 4 반영 (DB 변경 없음)
- 완료 (2026-12-10, ROADMAP Phase 5): 포트폴리오 마무리. `/api/hello`·`/api/ai/test` 삭제, 데모 계정은 관리자 아님(`ADMIN_EMAILS`만), 데모 비밀번호는 README에 공개(`studyai-demo-2026`, Render `DEMO_PASSWORD`). 샘플 PDF `docs/samples/`(직접 작성) + `scripts/seed-demo.sh`(업로드·요약·퀴즈, 중복 건너뜀). 단위 테스트 보강(JWT, 채점 `QuizService.grade`, 출처 "(3~5쪽)"), GitHub Actions CI(`.github/workflows/ci.yml`, pgvector·Redis 서비스 컨테이너), README 앞부분 포트폴리오 구성(GIF `docs/images/`, 기술 선택 이유, 구조도, 트러블슈팅)
- 배포 (2026-12-10): Phase 5 반영. CI 첫 실행 통과(gh 토큰에 `workflow` 권한 추가 필요했음). 운영 데모 그룹의 기존 문서 4개(id 1,3,4,5)를 group 4(test)로 이동, seed-demo로 샘플 2개(문서 12·13, 퀴즈 3·4) 추가
- 완료 (2026-12-14, ROADMAP Phase 6): 검색 정확도 평가셋(`./gradlew evalRetrieval`, 질문 54개, `docs/eval/`), 청킹 6가지 비교(설정 유지), 하이브리드 검색(BM25 한글 두 글자 단위 + 벡터, RRF, 기본값 켬, Hit@1 93% → 96%). 캐싱 효과: 요약·퀴즈 생성 비용(AI 호출·토큰·시간)을 `document_summaries`·`quizzes`에 저장(`AiUsage` ThreadLocal 집계 → `AiCost` @Embeddable), 요약 `reuse_count`, `GET /api/admin/ai-usage`로 아낀 호출·토큰 집계. 54쪽 요약 = AI 5번·37,566토큰·15.6초 → 재사용 9ms. 결과는 README "개선 실험"
- 배포 (2026-12-15): Phase 6 반영 (push `4392d07`, CI 통과). 운영 DB에는 ddl-auto가 `document_summaries` 컬럼 5개·`quizzes` 컬럼 4개를 추가. 데모 계정으로 로그인·요약·퀴즈 동작 확인. 응답에 버전 정보가 없어 새 버전 반영 여부는 Render Events로 확인한다
- Render 무료 서버는 15분 동안 요청이 없으면 잠들고, 첫 요청에 약 65초가 걸린다. 이때 로그인이 실패한 것처럼 보일 수 있다 (2026-12-16 확인, DB·로그인 자체는 정상)
- 완료 (2026-12-16): 그룹 나가기·관리. `DELETE /api/groups/{id}/members/me`(방장은 409), `POST .../owner`(방장 넘기기, `study_groups.owner_id`도 바꿈), `DELETE .../members/{userId}`(내보내기, 초대 코드도 재발급), `POST .../invite-code`, `DELETE /api/groups/{id}`(이름 확인, `GroupDeletionRepository`가 한 트랜잭션으로 표마다 DELETE). 데모 계정은 데모 그룹에서 나가기·삭제·양도 403(`DemoGroupPolicy`). 프론트 그룹 화면 "그룹 설정" 창(`GroupSettingsDialog`). DB 변경 없음. 설명은 README "나가기와 그룹 관리"
- 배포 (2026-12-16): 그룹 관리 반영 (push `df1ef91`, CI 통과, DB 변경 없음). 새 버전 확인: 데모 계정으로 `DELETE /api/groups/1/members/me` → 403 "데모 계정은…"(이전 버전은 404)
- 완료 (2026-12-16): 반응형. 폰 768px 미만·태블릿 768~1023px(`@media (max-width: 767.98px / 1023.98px)`, 변수 `--content-pad-*`·`--tap-min`·`--input-font-size`). 폰은 AppShell 상단 바 ☰ + Sidebar 서랍, 문서 상세 PDF/채팅/요약 탭(출처 칩 → PDF 탭), PDF 폭은 ResizeObserver, `100dvh`. Modal은 `createPortal`로 body에. 규칙은 DESIGN.md 7절, 설명은 README "반응형"
- 배포 (2026-12-16): 반응형 반영 (push `602af10`, CI 통과, 프론트만 변경이라 Vercel만 새로 배포). 새 버전 확인: 배포된 JS 번들에 "메뉴 열기", index.html에 `interactive-widget=resizes-content`
- 완료 (2026-12-17): 퀴즈 힌트 (처음 50:50 버전 배포 후 같은 날 두 단계 힌트로 교체). `quiz_questions.hint`(생성 때 한 문장, 정답 보기 문장 포함 시 검사 실패), `POST .../questions/{id}/hint`(1단계)·`.../source-hint`(2단계 근거 페이지), 기록 `quiz_hint_requests`(level 1/2, attempt_id null → 제출 때 묶음) → `quiz_answers.hint_level`(integer 0~2), 학습 현황 `hintRate`. 힌트 없는 예전 문제는 2단계만. 근거 페이지는 768px 이상이면 문제 오른쪽 칸, 폰은 `PdfSheet`(바텀 시트), 페이지 한 장만(`SourcePagePanel`, 확대·축소·닫기). PDF는 힌트 첫 클릭 때 `useLoadedPdf`로 한 번만 받아 재사용, `/file`은 HTTP Range 지원(`Resource` 반환, CORS에 Range 헤더). 새 탭은 Ctrl/⌘ 클릭만. 설명은 README "두 단계 힌트"
- 주의: enum 칸은 Hibernate가 CHECK 제약을 만들고 ddl-auto가 고치지 않는다 → 값이 늘 수 있는 칸은 숫자나 문자열(비 enum)로. 운영 DB에 안 쓰는 것: `quiz_help_usages` 표, `quiz_answers.hint_used`·`fifty_fifty_used` (50:50 버전 잔재, 기본값 false라 무해)
- 배포 (2026-12-17): 퀴즈 힌트 반영 (push `a4cb164`, CI 통과). 운영 DB에 ddl-auto가 `quiz_questions.hint`·`quiz_answers.hint_used/fifty_fifty_used`·`quiz_help_usages` 추가. 새 버전 확인: `GET /api/groups/1/stats` 응답에 `hintRate`, 기존 퀴즈 3·4는 `hasHint: false`(50:50만)
- 배포 (2026-12-17): 두 단계 힌트 반영 (push `bdc43d0`, CI 통과). 운영 DB에 ddl-auto가 `quiz_answers.hint_level`·`quiz_hint_requests` 추가. 새 버전 확인: `GET /api/quizzes/3` 문제에 `hintPage`(이전 버전은 `removedOptions`), 프론트 번들에 "source-hint"
- 배포 (2026-12-17): 근거 PDF를 퀴즈 화면 왼쪽 칸/바텀 시트로 (push `9068522`, CI 통과, 프론트만). 새 버전 확인: 번들에 "PDF 닫기"
- 완료 (2026-12-17): 알림 (폴링). `notifications`(type은 문자열, `(user_id, is_read)` 인덱스), 서비스는 `NotificationEvents` 이벤트만 보내고 `NotificationEventListener`가 `@TransactionalEventListener(fallbackExecution = true)`로 커밋 후 저장(REQUIRES_NEW, 실패는 로그만). API `/api/notifications`(커서 20개)·`unread-count`·`{id}/read`·`read-all`, 30일 지난 알림 매일 4시 + 서버 시작 때 삭제(`@EnableScheduling`). 프론트 `NotificationBell`(데스크톱은 왼쪽 메뉴 로고 옆, 폰은 상단 바, 폰 목록은 전체 화면), `useUnreadPolling`(60초, visibilitychange), `notificationStore`. 알림 테스트는 롤백하지 않는다(커밋 후 동작이라). 설명은 README "알림"
- 배포 (2026-12-17): 알림 반영 (push `bad07be`, CI 통과). 운영 DB에 ddl-auto가 `notifications` 표 추가. 새 버전 확인: `GET /api/notifications/unread-count` 200, 번들에 "unread-count". 로컬 .env의 `DEMO_PASSWORD`는 운영과 다르다 (운영 확인은 README의 공개 비밀번호로)
- 완료 (2026-12-17): 채팅 답변 마크다운(`AnswerText`, react-markdown + remark-breaks, 허용 요소만, skipHtml), "(N쪽)" 정리(`citations.ts`: 한 종류면 본문에서 지움, 섞이면 문장 끝 작은 칩, 서버 sources는 그대로), PDF 출처 강조를 페이지 테두리 형광펜 2초로, 첫 로딩 스켈레톤 + 5초 넘으면 "서버를 깨우는 중" 안내(`components/Loading`, `useIsSlow`). react-pdf 11은 기본 `suspense=true`라 PDF 다 받을 때까지 화면이 멈춰서 `suspense={false}`로 끔. 설명은 README "채팅 답변 표시와 로딩"
- 배포 (2026-12-17): 채팅 마크다운·로딩 안내(`51ec5ec`) + 근거 페이지 한 장·HTTP Range(`9a59280`) 반영, CI 통과, DB 변경 없음. 새 버전 확인: 운영 `/file`에 Range 요청 → 206, CORS 사전 요청이 `range` 허용, 운영 화면에서 PDF가 "200 full → 206 부분" 요청으로 그려짐
- 다음: 추가 기능 검토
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
