# study-ai

[![CI](https://github.com/chlckddus01-max/study-ai/actions/workflows/ci.yml/badge.svg)](https://github.com/chlckddus01-max/study-ai/actions/workflows/ci.yml)

**스터디 그룹이 PDF 강의자료를 올리면, AI가 출처 페이지와 함께 질문에 답하고 요약과 퀴즈를 만들어 주는 학습 플랫폼**입니다.
그룹원별 퀴즈 점수와 오답을 함께 보며 공부할 수 있습니다.

- 서비스: **https://study-ai-tawny-gamma.vercel.app**
- 데모 계정: `demo@study-ai.dev` / `studyai-demo-2026` (데모 그룹에 샘플 자료 2개와 요약·퀴즈가 미리 들어 있습니다)
- 무료 서버라 15분 동안 요청이 없으면 잠듭니다. **첫 접속 때 서버가 깨어나는 데 약 1분** 걸릴 수 있어요.

> 데모 그룹의 자료([운영체제 핵심 정리](docs/samples/os-basics.pdf), [데이터베이스 기초](docs/samples/db-basics.pdf))는 저작권 문제가 없도록 직접 작성했습니다.

## 동작 화면

**PDF 업로드 → 질문 → 답변의 출처 페이지로 이동**

![업로드, 질문, 출처 클릭](docs/images/demo-1-chat.gif)

**요약 보기** (긴 문서는 나눠 요약한 뒤 합친다)

![요약](docs/images/demo-2-summary.gif)

**퀴즈 만들기 → 풀기 → 채점·해설 → 그룹 학습 현황과 오답 노트**

![퀴즈와 학습 현황](docs/images/demo-3-quiz.gif)

## 주요 기능

| 기능 | 내용 |
| --- | --- |
| 회원·스터디 그룹 | 가입·로그인(JWT), 그룹 만들기, 초대 코드로 참여. 문서·퀴즈·기록은 그룹 멤버만 |
| 문서 업로드 | PDF(10MB) → 페이지별 텍스트 추출 → 청킹·임베딩은 백그라운드에서, 진행률 표시 |
| AI 질의응답 (RAG) | 같은 문서에서 비슷한 조각 5개를 찾아 그 내용만 근거로 답변, SSE 스트리밍, 답변 속 "(N쪽)"을 누르면 PDF가 그 쪽으로 이동 |
| 요약 | 핵심 요약 3~5줄 + 주요 개념. 한 번 만든 요약은 저장해 다시 AI를 부르지 않음 |
| 퀴즈 | 객관식 자동 생성(AI 응답 검사 후 1회 재시도), 한 문제씩 풀기, 두 단계 힌트(글 → 근거 페이지, 서버가 사용 기록), 서버 채점, 해설과 근거 페이지, 다시 풀기 |
| 학습 현황 | 그룹 멤버별 푼 퀴즈·평균 점수·힌트 사용률·질문 수(전체/최근 7일), 내 오답 노트, 메인 화면 이번 주 요약 |
| 알림 | 새 문서·새 퀴즈(그룹 멤버), 문서 준비 완료·실패(올린 사람), 새 멤버(방장), 방장 됨·내보내짐(당사자). 종 아이콘 배지는 60초 폴링(탭이 보일 때만), 30일 지나면 자동 삭제 |
| 반응형 | 폰(768px 미만)은 ☰ 서랍 메뉴, 문서 상세는 PDF/채팅/요약 탭(출처를 누르면 PDF 탭의 그 쪽으로). 누르는 영역 44px, 입력칸 16px |

## 기술 스택과 선택 이유

| 영역 | 사용 | 선택 이유 |
| --- | --- | --- |
| Backend | Java 21, Spring Boot 4.2, Spring Security + JWT, Spring Data JPA, JdbcTemplate | 가장 익숙한 스택으로 인증·권한·트랜잭션을 정석대로 구현. 벡터 검색과 통계 집계처럼 SQL 기능이 필요한 곳만 JdbcTemplate으로 SQL을 직접 쓴다 |
| AI | Spring AI 2.1 (OpenAI 스타터) + Gemini의 OpenAI 호환 엔드포인트 | 개발 중엔 Gemini 무료 등급으로 비용 없이, 나중엔 **코드 수정 없이 설정만 바꿔** OpenAI로 옮길 수 있게 ([전환 방법](#openai로-전환하기)) |
| Database | PostgreSQL 17 + pgvector | 관계형 데이터(회원·그룹·퀴즈)와 임베딩 벡터를 **DB 하나에서** 관리. 문서 권한 조건과 벡터 검색을 한 쿼리로 묶을 수 있고, 별도 벡터 DB를 운영하지 않아도 된다 |
| Frontend | React 19 + TypeScript, Vite, React Router, Zustand, react-pdf | 타입으로 API 응답 모양을 고정해 백엔드와 어긋나는 걸 빌드 때 잡는다. 전역 상태는 로그인·그룹 정도라 가벼운 Zustand |
| 배포 | Vercel(프론트) · Render(백엔드 Docker, 512MB) · Neon(PostgreSQL, 1GB) | 전부 무료 등급. git push만 하면 자동 배포. 512MB에 맞춰 JVM 메모리를 실측으로 조정 ([아래](#메모리-512mb에-맞추기-jvm-옵션)) |
| CI | GitHub Actions | push·PR마다 백엔드 테스트(실제 pgvector·Redis 컨테이너)와 프론트 lint·타입 검사·빌드 |

## 구조

```mermaid
flowchart LR
    B[브라우저<br/>React + TS] -->|정적 파일| V[Vercel]
    B -->|"/api 요청 (JWT 헤더)<br/>채팅은 SSE"| R[Render<br/>Spring Boot · Docker 512MB]
    R -->|JPA · JdbcTemplate| N[(Neon PostgreSQL<br/>+ pgvector)]
    R -->|채팅 · 임베딩<br/>OpenAI 호환 API| G[Gemini API]
```

| 백엔드 패키지 | 역할 |
| --- | --- |
| `auth`, `user`, `group` | 가입·로그인(JWT), 그룹과 멤버, 권한 검사(`GroupAccess`, `DocumentAccess`) |
| `document`, `storage` | PDF 업로드·텍스트 추출, 원본 저장(`StorageService` → 지금은 DB) |
| `rag` | 청킹, 임베딩(백그라운드 큐), pgvector 저장·검색 |
| `chat`, `summary`, `quiz` | RAG 답변(SSE)과 채팅 기록, 요약(map-reduce), 퀴즈 생성·채점 |
| `stats`, `home` | 학습 현황·오답 노트 집계, 메인 화면 |

## RAG 흐름

```
업로드 ─▶ 페이지별 텍스트 추출 ─▶ 정리(제어 문자·슬라이드 머리말 제거, "데 이 터"→"데이터")
      ─▶ 청킹: 페이지 안에서 800자(최대 1000자), 150자 겹침 (페이지 번호 유지)
      ─▶ 임베딩: gemini-embedding-001, 768차원, 20개씩 묶어 요청 ─▶ pgvector (document_chunks)

질문 ─▶ 질문 임베딩 ─▶ 같은 문서 안에서 코사인 거리로 상위 5개 (50자 미만 조각은 뒤로)
    ─▶ "[N쪽] 내용" 형태로 근거만 넣어 답변 요청 (temperature 0.2, 근거에 없으면 "찾지 못했어요")
    ─▶ SSE로 글자 단위 전송 ─▶ 답변 속 "(N쪽)" 중 실제로 검색된 페이지만 출처로 표시
```

- **같은 문서 안에서만 검색:** 사용자는 문서 화면에서 질문하므로, 범위를 좁혀야 다른 문서의 비슷한 문장이 끼어들지 않는다. 문서당 조각이 수백 개라 벡터 인덱스 없이 정확히 비교해도 빠르다
- **768차원:** 3072차원보다 벡터가 4배 작아 Neon 1GB에 더 많이 저장하고, OpenAI `text-embedding-3-small`도 768을 지원해 전환 때 테이블을 바꾸지 않는다
- **출처 검증:** AI가 자료에 없는 쪽 번호를 지어내도, 검색된 페이지가 아니면 출처에 넣지 않는다 (단위 테스트로 확인)
- 자세한 설계와 측정은 [docs/rag.md](docs/rag.md)

## 트러블슈팅

| 문제 | 원인 | 해결 |
| --- | --- | --- |
| 한글로 질문하고 Enter를 누르면 **질문이 두 번 전송**되고, 두 번째는 마지막 글자만 | 한글은 입력기(IME)가 글자를 조합하는 중이라, 조합을 확정하는 Enter와 전송 Enter가 각각 keydown으로 들어온다 | `e.nativeEvent.isComposing`이 true인 Enter는 무시 (`ChatPanel.tsx`) |
| 일부 PDF가 업로드 후 **"파일 손상"(FAILED)** | 암호화·특수 글꼴 PDF의 추출 텍스트에 NUL(`\u0000`) 같은 제어 문자가 섞여, PostgreSQL text 컬럼 저장이 실패 (`invalid byte sequence 0x00`) | 저장 전에 줄바꿈·탭을 뺀 제어 문자 제거 (`PdfTextExtractor`). 116쪽 PDF: FAILED → DONE |
| PDF 뷰어에서 **한글만 비어 보임** | 한글 PDF는 글꼴을 넣지 않고 이름만 적은 경우가 많아, pdf.js가 글자 코드를 유니코드로 바꿀 CMap이 없으면 한글을 못 그린다 | react-pdf 옵션에 `cMapUrl`, `standardFontDataUrl` 지정 (`PdfViewer.tsx`) |
| Spring AI 임베딩이 Gemini에서 **`usage is not set`** 오류 | Gemini의 OpenAI 호환 응답에는 `usage`가 없는데, Spring AI 2.1의 `OpenAiEmbeddingModel`은 필수로 읽는다 | 자동 구성을 끄고 RestClient로 `/embeddings`를 부르는 `OpenAiCompatibleEmbeddingModel`을 직접 구현. 요청 형식은 OpenAI와 같아 전환 방법은 그대로 |
| JPA로 **vector 컬럼**을 다룰 수 없음 | Hibernate에는 pgvector의 `vector` 타입과 거리 연산자(`<=>`) 매핑이 없다 | 조각 테이블만 `schema.sql` + `JdbcTemplate` 네이티브 SQL. 벡터는 `"[0.1,...]"` 문자열로 보내 `CAST(? AS vector)` |
| 큰 PDF 임베딩 중 **429(요청 제한)** 16번, 업로드가 몇 분씩 대기 | Gemini 무료 등급의 분당 요청 제한. 조각마다 요청했고, 업로드 요청이 임베딩 끝까지 기다렸다 | 20개씩 묶어 요청 수 600 → 30회, 429·5xx는 5초부터 2배씩 재시도(`Retry-After` 우선). 임베딩은 백그라운드 큐로 옮기고 진행률 표시 |
| Render 재배포 후 **PDF 원본이 사라짐**(뷰어 404) | Render 무료 서버는 재시작·재배포 때 디스크가 초기화된다 | 저장을 `StorageService` 인터페이스로 분리하고 DB(`document_files`, bytea)에 저장. 나중에 S3로 옮길 때는 구현체만 추가 |
| 퀴즈 **정답이 개발자 도구에 보일** 수 있음 | 문제와 정답을 한 번에 내려 브라우저에서 채점하면 응답 JSON에 정답이 들어 있다 | 문제 조회 응답에는 정답 필드 자체를 두지 않고, 채점·점수 저장은 서버에서. 정답·해설은 제출 후에만 (테스트로 확인) |
| 문서 화면이 **PDF를 다 받을 때까지 제목도 안 보임**, "PDF를 불러오는 중…" 문구도 한 번도 안 나옴 | react-pdf 11의 `<Document>`·`<Page>`는 기본값 `suspense = true`로, PDF를 다 받을 때까지 렌더링을 멈춘다(Suspense). 위에 Suspense 경계가 없으면 React가 이전 화면을 그대로 둬서 문서 정보가 와도 화면이 안 바뀐다 | `suspense={false}`로 끄고 `loading` 문구를 쓴다. 문서 정보가 3초, PDF가 11초 걸리게 늦춘 실험에서 제목이 11초 → 3초에 보임 |
| Render(싱가포르)에서 **AI 기능만 500** | Gemini가 요청을 보낸 서버 위치를 보고 거부(`User location is not supported`) | Render를 Oregon, Neon을 같은 지역(us-west-2)으로 옮김 |

## 개선 실험 (문제 → 해결 → 수치)

### 검색 정확도: 평가셋 → 청킹 비교 → 하이브리드 검색

질문 54개와 정답 페이지로 만든 평가셋(`./gradlew evalRetrieval`)으로 RAG 설정을 숫자로 비교했다. 자세한 내용은 [docs/eval/README.md](docs/eval/README.md).

| 실험 | 결과 |
| --- | --- |
| 기준선 (800자 / 겹침 150, 벡터 검색) | Hit@1 93%, MRR 0.960. 1위가 틀린 4개는 모두 "벨레이디의 모순", "lsof" 같은 용어 질문 |
| 청킹 6가지 (500/800/1200자 × 겹침 0/150) | 작을수록 1위가 정확(500자 98%, 1200자 91%). 겹침은 영향 거의 없음 → 차이가 2~3문제라 설정은 유지 |
| 하이브리드 검색 (BM25 키워드 + 벡터, RRF) | 운영 설정 Hit@1 **93% → 96%**, 용어 질문 89% → 96%. 기본값으로 켬 |

### 캐싱 효과: 요약·퀴즈 재사용

**문제**: 요약과 퀴즈는 AI 비용이 가장 큰 기능이다. 54쪽 자료 요약은 AI를 5번(나눠 요약 4번 + 합치기 1번) 부르고 15초 넘게 걸린다. 그룹원마다, 열 때마다 새로 만들면 비용과 대기 시간이 사람 수 × 열람 수만큼 는다.

**해결**: 처음부터 "한 번 만들어 저장하고 그룹이 함께 쓴다"로 설계했다. 요약은 문서당 하나(`document_summaries`, `document_id` UNIQUE)를 저장해 돌려주고, 퀴즈는 한 번 만들어 그룹원 모두가 여러 번 푼다. 이번 단계에서는 그 효과를 **측정할 수 있게** 했다.

- 만들 때 든 비용(AI 호출 수, 입력·출력 토큰, 걸린 시간)을 `document_summaries`·`quizzes`에 함께 저장 (`ai/AiUsage`, `ai/AiCost`). 토큰은 Gemini 응답의 `usage`에서 읽는다
- 저장된 요약을 돌려줄 때마다 `reuse_count + 1`. 퀴즈는 기존 풀이 기록(`quiz_attempts`)에서 첫 풀이를 뺀 나머지를 재사용으로 센다
- `GET /api/admin/ai-usage`: 재사용 횟수 × 만들 때 든 호출·토큰 = **아낀 AI 호출·토큰**. 메모리 카운터가 아니라 DB에 쌓으므로 Render 무료 서버가 재시작돼도 남는다

**수치** (로컬, Gemini `gemini-3.5-flash-lite`, 응답 시간은 5번 중 중앙값)

| 자료 | 요약 만들기 | 저장본 응답 | 퀴즈 5문제 만들기 | 저장된 퀴즈 열기 |
| --- | --- | --- | --- | --- |
| 샘플 5쪽 (3,710자) | AI 1번, 3,042 토큰, 3.0초 | 8ms | AI 1번, 3,514 토큰, 2.7초 | 11ms |
| 평가용 8쪽 (10,972자) | AI 1번, 7,069 토큰, 2.7초 | 14ms | AI 1번, 6,694 토큰, 3.2초 | 9ms |
| 강의자료 크기 54쪽 (54,264자) | **AI 5번, 37,566 토큰, 15.6초** | **9ms** | AI 1번, 6,731 토큰, 3.4초 | 7ms |

54쪽 자료는 샘플 PDF 3개를 세 번 이어 붙여 만들었다 (15,000자 묶음 4개 → map-reduce).

예를 들어 4명 스터디가 54쪽 자료 하나로 각자 요약을 2번 열고 퀴즈 하나를 2번씩 풀면 (위 측정값으로 계산):

| | AI 호출 | 토큰 | 요약 대기 |
| --- | --- | --- | --- |
| 열 때마다 새로 만들기 | 48번 (요약 8 × 5 + 퀴즈 8 × 1) | 약 354,000 | 매번 15.6초 |
| 저장해서 재사용 (현재) | 6번 (요약 5 + 퀴즈 1) | 약 44,000 | 처음 1번만 15.6초, 이후 9ms |

AI 호출과 토큰 모두 **87.5% 감소**. Gemini 무료 등급은 분당 요청 수 제한이 있어, 호출 수가 줄어드는 것이 비용보다 더 직접적인 효과다 (429 오류 감소).

**한계**: 재사용 횟수는 이 기록을 넣은 뒤부터 센다. 그 전에 만든 요약·퀴즈는 비용이 비어 있어(`measured`에서 빠짐) 아낀 양 계산에 들어가지 않는다. 퀴즈의 "첫 풀이를 뺀 나머지"는 "풀 때마다 새 퀴즈를 만든다"고 가정한 비교라, 같은 사람의 다시 풀기도 재사용으로 센다.

## 추후 개선

- **Refresh Token:** 지금은 Access Token(24시간)만 있다. 짧은 Access Token + Refresh Token(재발급·폐기)으로
- **S3 저장소:** PDF 원본을 DB 대신 S3에 (`StorageService` 구현체 추가)
- **작업 큐:** 임베딩 큐가 서버 메모리 안에 있어, 서버가 여러 대가 되면 Redis 큐로
- **캐시:** 학습 현황은 볼 때마다 집계한다. 데이터가 늘면 요약 테이블이나 Redis 캐시
- **실시간 알림:** 지금은 60초마다 묻는 폴링이다. SSE 또는 웹 푸시로 생기는 즉시 보내기 (서버가 여러 대면 Redis Pub/Sub로 연결을 나눠 가진 서버에 전달)
- 비밀번호 변경, 오답 노트에서 다시 맞힌 문제 숨기기

---

# 개발 문서

## 디렉터리 구조

```
study-ai/
├── backend/                  # Spring Boot (패키지는 위 "구조" 표)
│   ├── Dockerfile            # Render 배포용 (512MB에 맞춘 JVM 옵션)
│   └── src/main/resources/   # application.yml, application-prod.yml, schema.sql(document_chunks)
├── frontend/                 # Vite + React + TS
│   └── src/
│       ├── api/              # API 호출 함수 (apiFetch가 토큰 헤더를 붙인다)
│       ├── pages/            # 화면별 폴더 (MainPage, GroupDocumentsPage, DocumentDetailPage, QuizPage, AuthPage)
│       ├── components/       # 공통 컴포넌트 (Sidebar, Modal 등)
│       ├── stores/           # Zustand (authStore, groupStore)
│       ├── styles/tokens.css # 디자인 토큰 (DESIGN.md)
│       └── types/api.ts      # API 응답 타입
├── docs/                     # rag.md, 데모 샘플 PDF(samples/), README 이미지(images/)
├── scripts/seed-demo.sh      # 데모 그룹에 샘플 PDF·요약·퀴즈 넣기
├── .github/workflows/ci.yml  # CI
├── docker-compose.yml        # 로컬 postgres(pgvector), redis
├── render.yaml               # Render Blueprint
└── .env.example              # 환경변수 예시 (.env는 git 제외)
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

- http://localhost:8080/actuator/health → `{"status":"UP", ...}`, `components.db`, `components.redis`가 `UP`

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
cd backend && ./gradlew test     # 백엔드 테스트 (Docker의 Postgres·Redis가 떠 있어야 함, AI는 호출하지 않음)
cd frontend && npm run lint && npm run build     # lint + 타입 체크(tsc) + 빌드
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
브라우저 → localhost:5173/api/... → (Vite 개발 서버가 대신 전달) → localhost:8080/api/...
```

- 브라우저는 페이지와 같은 출처(5173)로만 요청하므로 **CORS 설정이 필요 없음**
- 프론트 코드에서는 `apiUrl('/api/...')`(`src/api/config.ts`)로만 주소를 만든다. 로컬에서는 상대 경로, 배포에서는 `VITE_API_BASE_URL`이 앞에 붙는다
- 설정 위치: `frontend/vite.config.ts`의 `server.proxy` (`BACKEND_URL` 환경변수로 대상 변경 가능, 기본 `http://localhost:8080`)
- 운영 환경에서는 Nginx 같은 리버스 프록시로 `/api`를 백엔드로 넘기면 같은 구조가 됨

## API

`/api/auth/**`, `/actuator/health` 말고는 모두 `Authorization: Bearer <토큰>` 헤더가 필요하다. 토큰이 없거나 틀리면 401, 권한이 없으면(그룹 멤버가 아님) 403. 에러 응답은 모두 `{"message": "..."}` 형식이다.

| Method | Path | 응답 | 설명 |
| --- | --- | --- | --- |
| GET | `/actuator/health` | `{"status":"UP", ...}` | 서버 상태 (db, redis 포함) |
| POST | `/api/auth/signup` | `201 {id, email, nickname}` | 가입 `{email, password, nickname}`. 이메일 형식, 비밀번호 8자 이상 검사(400, `field` 포함). 이미 있는 이메일 409 |
| POST | `/api/auth/login` | `{accessToken, user}` | 로그인. 토큰 유효 시간 24시간. 실패 401 |
| GET | `/api/users/me` | `{id, email, nickname}` | 내 정보 |
| POST | `/api/groups` | `201` 그룹 상세 | 그룹 만들기 `{name, description}`. 만든 사람은 OWNER, 초대 코드(영문+숫자 8자리) 발급 |
| GET | `/api/groups/me` | `[{id, name, description, myRole, memberCount, documentCount}]` | 내가 속한 그룹 목록 |
| GET | `/api/groups/{groupId}` | `{..., inviteCode, members: [{userId, nickname, role, joinedAt}]}` | 그룹 상세. 멤버만 |
| POST | `/api/groups/join` | 그룹 상세 | 초대 코드로 참여 `{inviteCode}`. 이미 멤버여도 성공, 없는 코드 404 |
| DELETE | `/api/groups/{groupId}/members/me` | `204` | 그룹 나가기. 방장이면 409(다른 멤버가 있으면 "방장을 넘긴 뒤", 혼자면 "그룹 삭제를 이용"). 데모 계정은 데모 그룹에서 403 |
| POST | `/api/groups/{groupId}/owner` | 그룹 상세 | 방장 넘기기 `{userId}`. **방장만**. 대상이 멤버가 아니면 400 |
| DELETE | `/api/groups/{groupId}/members/{userId}` | 그룹 상세 (새 초대 코드) | 멤버 내보내기. **방장만**, 자기 자신 400, 멤버가 아니면 404. 초대 코드도 새로 바뀐다 |
| POST | `/api/groups/{groupId}/invite-code` | 그룹 상세 (새 초대 코드) | 초대 코드 재발급. **방장만**. 이전 코드는 바로 404 |
| DELETE | `/api/groups/{groupId}` | `204` | 그룹 삭제 `{name}` (그룹 이름과 같아야 함, 다르면 400). **방장만**. 안의 문서·퀴즈·기록 전부 삭제. 데모 계정은 데모 그룹에서 403 |
| GET | `/api/groups/{groupId}/documents` | 문서 목록 (최신순, `uploaderNickname` 포함) | 그룹 문서 목록. 멤버만. 처리 중인 문서는 `progress`(0~100) |
| POST | `/api/groups/{groupId}/documents` | `201 {id, fileName, status, pageCount, uploadedAt, userId, groupId, errorMessage, progress, uploaderNickname}` | 그룹에 PDF 업로드 (multipart `file`, PDF만, 10MB 이하 → 400/413). 멤버만. 텍스트 추출까지 하고 바로 응답(PROCESSING, progress 10). 임베딩은 백그라운드 → 끝나면 DONE |
| POST | `/api/documents/{id}/chat` | SSE (`token` 여러 번 → `done {"sources":[3,5]}`, 실패 시 `error {"message"}`) | 문서 채팅 (RAG). 질문 최대 2000자. 근거가 없으면 "문서에서 찾지 못했어요" + `sources: []`. 권한은 스트림 시작 전에 검사(멤버가 아니면 일반 403 JSON) |
| GET | `/api/documents/{id}/chat/history` | `[{id, role: USER\|ASSISTANT, content, sources, createdAt}]` | 이 문서에서 **내** 대화 (오래된 순, 최근 50개). 같은 그룹의 다른 멤버 대화는 보이지 않는다 |
| GET | `/api/me/recent-documents` | `[{id, fileName, groupId, groupName, uploadedAt, status}]` | 내가 속한 모든 그룹의 최근 문서 5개 |
| GET | `/api/me/recent-questions` | `[{documentId, documentName, groupName, question, askedAt}]` | 내가 최근에 한 질문 5개 |
| GET | `/api/me/continue` | 위와 같은 모양 하나, 없으면 `204` | 이어서 공부하기: 마지막으로 질문한 문서와 질문 |
| POST | `/api/documents/{id}/quizzes` | `201 {id, documentId, documentName, questionCount, createdAt, createdByNickname, myBestScore, myAttemptCount}` | 퀴즈 만들기 `{count}` (기본 5, 1~10). AI 응답이 두 번 다 형식에 안 맞으면 503 |
| GET | `/api/documents/{id}/quizzes` | 위 모양의 목록 (최신순) | 이 문서의 퀴즈, 내 최고 점수(안 풀었으면 null)·푼 횟수 |
| GET | `/api/groups/{groupId}/quizzes` | 위 모양의 목록 | 그룹의 모든 문서 퀴즈 (그룹 화면 "퀴즈" 탭) |
| GET | `/api/quizzes/{quizId}` | `{id, documentId, documentName, questionCount, questions: [{id, orderNo, question, options}]}` | 문제와 보기. **정답·해설·근거 페이지는 없다** |
| POST | `/api/quizzes/{quizId}/questions/{questionId}/hint` | `{questionId, hint}` | 1단계 글 힌트. 힌트 없는 예전 문제는 404. 요청 기록을 남겨 제출에 표시 |
| POST | `/api/quizzes/{quizId}/questions/{questionId}/source-hint` | `{questionId, sourcePage}` | 2단계 근거 페이지 번호 (모든 문제) |
| POST | `/api/quizzes/{quizId}/attempts` | `201 {attemptId, score, total, results: [{questionId, selectedIndex, answerIndex, correct, explanation, sourcePage, ...}]}` | 제출 `{answers: [{questionId, selectedIndex}]}` (안 고른 문제는 null → 오답). 여러 번 제출 가능 |
| GET | `/api/groups/{groupId}/stats` | `{groupId, recentSince, members: [{userId, nickname, role, me, total, recent, lastActivityAt}]}` | 그룹 멤버별 학습 현황. `total`/`recent`(최근 7일) = `{quizCount, attemptCount, averageScore, questionCount}`. 멤버만 |
| GET | `/api/me/wrong-answers?groupId=` | `[{questionId, quizId, documentId, documentName, groupName, question, options, selectedIndex, answerIndex, explanation, sourcePage, answeredAt}]` | 내 오답 노트 (최근순 50개, 같은 문제는 가장 최근에 틀린 것 하나). `groupId`는 선택 |
| GET | `/api/me/weekly` | `{weekStart, quizCount, attemptCount, averageScore, wrongCount, questionCount}` | 메인 화면 이번 주 요약 (한국 시간 월요일 0시부터) |
| GET | `/api/notifications?cursor=` | `{items: [{id, type, title, body, link, read, createdAt}], nextCursor}` | 내 알림 최신순 20개. 다음 페이지는 `cursor=nextCursor` (마지막이면 null) |
| GET | `/api/notifications/unread-count` | `{count}` | 안 읽은 개수 (종 배지, 60초마다) |
| POST | `/api/notifications/{id}/read` | 알림 | 읽음 처리. 남의 알림은 404 |
| POST | `/api/notifications/read-all` | `{updated}` | 모두 읽음 (UPDATE 한 번) |
| POST | `/api/documents/{id}/embeddings` | 문서 (PROCESSING) | 임베딩 다시 하기 ("다시 시도" 버튼). 처리 중이거나 글자 없는 문서는 400 |
| POST | `/api/admin/embeddings/backfill` | `{"queued":[16,54]}` | RAG 이전에 올린 문서(조각 없음)를 한꺼번에 임베딩. **관리자만**(`ADMIN_EMAILS`) |
| GET | `/api/admin/ai-usage` | `{summary: {...}, quiz: {...}}` 각각 `{generated, measured, aiCalls, inputTokens, outputTokens, avgGenerationMs, reused, savedCalls, savedTokens}` | 요약·퀴즈를 만드는 데 쓴 AI 비용과 재사용으로 아낀 호출·토큰. **관리자만** |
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
| `ADMIN_EMAILS` | | `/api/admin/**`을 쓸 수 있는 이메일 (쉼표로 구분). 데모 계정은 비밀번호를 공개하므로 관리자가 아니다 |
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

### 나가기와 그룹 관리
- **나가기**: 일반 멤버는 바로 나간다. 올린 문서와 풀이·질문 기록은 지우지 않고 그룹에 남긴다. 학습 현황은 `group_members` 기준이라 나간 사람은 표에서 빠진다
- **방장**은 그룹을 맡을 사람이 있어야 해서 바로 못 나간다: 다른 멤버가 있으면 409 "방장을 다른 멤버에게 넘긴 뒤 나갈 수 있어요", 혼자면 409 "그룹 삭제를 이용해 주세요"
- **내보내기**하면 초대 코드도 새로 바뀐다. 내보낸 사람이 알던 코드로 다시 들어오지 못하게 하려는 것이고, 차단 목록 테이블을 따로 두지 않는 방법이다 (DB 변경 없음). 다른 사람을 초대하려면 새 코드를 알려 줘야 한다
- **그룹 삭제**는 그룹 이름을 똑같이 입력해야 한다(화면과 서버 둘 다 확인). 문서·원본 파일·페이지·조각·요약·퀴즈(문제·풀이·답)·채팅 기록·멤버를 한 트랜잭션에서 표마다 `DELETE` 한 번씩 지운다 (`GroupDeletionRepository`). 일부 표는 FK가 없어서(`quizzes.document_id` 등) DB가 대신 지워 주지 않으므로, 가리키는 쪽부터 순서대로 지운다
- **데모 그룹 보호**: 데모 비밀번호가 공개돼 있어, 데모 계정으로는 데모 그룹에서 나가기·삭제·방장 넘기기를 막는다(403). 방장 넘기기까지 막는 이유는 데모 그룹을 "데모 계정이 방장인 첫 그룹"으로 찾기 때문 (`DemoGroupPolicy`)

### 기존 데이터 이전
로그인 기능 전에는 모든 문서가 `user_id = 1, group_id = 1`로 저장돼 있었다. 서버가 시작할 때 `DemoDataInitializer`가
1. 데모 계정(`demo@study-ai.dev`, 비밀번호 `DEMO_PASSWORD`)과 데모 계정의 "데모 그룹"이 없으면 만들고
2. **존재하지 않는 그룹을 가리키는 문서**를 데모 그룹으로 옮긴다 (값만 바꾸고 지우지 않음)

"id가 1인 문서"가 아니라 "그룹이 없는 문서"를 찾기 때문에 여러 번 실행해도 안전하고, 나중에 생긴 진짜 그룹 1번과 섞이지 않는다.

### 채팅 기록
- `chat_messages`(document_id, user_id, role, content, sources jsonb). 질문은 받자마자 저장하고, 답변은 SSE가 `done`까지 와서 출처가 정해졌을 때 저장한다. 중간에 실패(`error`)하면 답변은 저장하지 않는다
- 답변 저장은 DB를 기다리는 작업이라 스트림 스레드를 막지 않게 `Schedulers.boundedElastic()`에서 하고, 저장이 끝난 뒤 `done`을 보낸다
- 메인 화면 쿼리는 엔티티 대신 `SELECT new ...`로 화면에 필요한 값만 받는다. "내가 멤버인 그룹" 서브쿼리로 다른 그룹 문서를 거른다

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

### 두 단계 힌트
정답을 알려 주지 않고 **다시 생각하고 다시 읽게** 돕는다. "힌트 보기"를 누를 때마다 한 단계씩.
1. **글 힌트**: 떠올릴 개념이나 생각할 방향 한 문장. 퀴즈를 만들 때 함께 받는다(AI를 더 부르지 않음). 검사(`QuizDraftValidator`)에 "힌트가 비어 있으면", "힌트에 정답 보기 문장이 그대로 들어 있으면(띄어쓰기·마침표·대소문자 무시)" 실패를 더해, 걸리면 이유를 붙여 다시 요청한다
2. **근거 페이지**: 두 번째로 누르면 근거 페이지가 퀴즈 화면 안에서 바로 열린다 — 768px 이상은 **문제 오른쪽 칸**, 폰은 아래에서 올라오는 창(`PdfSheet`). 그 페이지 **한 장만** 보여 주고(react-pdf `<Page>` 하나, 다른 페이지로 가는 버튼 없음) 확대·축소와 닫기만 있다(`SourcePagePanel`). 닫은 뒤에는 "PDF ○쪽 다시 보기"로 다시 연다. 퀴즈 칸은 그대로 남아 있어서 고른 답·현재 문제가 바뀌지 않는다. Ctrl/⌘ 클릭은 브라우저 기본대로 새 탭(문서 화면)
   - 처음엔 새 탭으로 열었는데 퀴즈 탭과 문서 탭을 오가야 해서 불편했다 → 같은 화면 두 칸 → 페이지를 넘겨 정답 근처를 뒤지지 않게 한 장만 보여 주기로
   - **PDF는 한 번만 받는다**: 힌트를 처음 누를 때 받기 시작해(`useLoadedPdf`, pdf.js `getDocument`) 이 퀴즈 화면에 있는 동안 같은 문서를 다시 쓴다. 창을 닫았다 열어도 파일 요청이 0번. `<Document>` 없이 `<Page pdf={...}>`에 받아 둔 문서를 직접 넘긴다. 받는 동안은 빈 종이 + "PDF를 불러오는 중…"
   - **HTTP Range**: `GET /api/documents/{id}/file`이 몸통을 `byte[]` 대신 `Resource`로 돌려주면 Spring MVC가 `Range` 요청에 206 Partial Content로 그 부분만 보낸다(`Accept-Ranges: bytes` 자동). pdf.js는 이걸 보고 필요한 부분만 64KB씩 요청한다(`disableAutoFetch`, `disableStream`). 다른 주소(Vercel)에서도 쓰도록 CORS에 `Range` 요청 헤더와 `Accept-Ranges`·`Content-Range`·`Content-Length` 응답 헤더를 열었다. DB에서는 여전히 파일 전체를 읽는다(아끼는 건 전송량)

   | 27쪽 2MB PDF의 24쪽 근거 보기 (힌트 1단계 클릭 → 페이지가 그려질 때까지, 크롬 네트워크 제한, 2회 평균) | 받은 양 | 느린 회선 200KB/s | 보통 회선 1.25MB/s |
   | --- | --- | --- | --- |
   | 전: 파일 전체 (`byte[]`, Range 없음) | 1,970KB | 10.6초 | 2.0초 |
   | 후: 필요한 부분만 (Range, 요청 8번) | 380~562KB | **3.1초** | **0.84초** |
- 힌트 기능 전에 만든 퀴즈는 `hint`가 null → 1단계를 건너뛰고 바로 근거 페이지. 예전 문제의 힌트를 AI로 새로 만들지 않는다
- 점수는 그대로. `quiz_answers.hint_level`(0 안 씀, 1 글 힌트, 2 근거 페이지까지)을 남기고, 결과 화면에 "힌트 1단계"·"힌트 2단계"를 표시한다

**힌트를 퀴즈 조회 응답에 넣지 않고 따로 받는 이유**
1. **누가 힌트를 봤는지 서버가 알아야 한다.** 조회 응답에 넣어 두면 화면에서 숨겨도 이미 브라우저에 와 있어, 실제로 펼쳐 봤는지 서버는 알 수 없다(개발자 도구로 몰래 볼 수도 있다). 버튼을 누를 때 요청을 받으면 그 순간을 서버가 `quiz_hint_requests`에 기록하고, 제출할 때 그 기록으로 `hint_level`을 채운다. 화면이 보내는 "힌트 썼음" 값을 믿지 않는다 — 채점과 같은 원칙
2. **힌트도 정답 쪽을 가리키는 정보다.** 특히 근거 페이지는 답이 있는 곳이다. "정답은 제출 전에 내려주지 않는다"를 지키려면, 힌트도 요청한 사람에게 요청한 문제만 준다
3. 대부분은 힌트 없이 푸니, 쓰지 않을 글을 매번 보내지 않는다

**기록 방식**: 제출 전에 받은 힌트는 `quiz_hint_requests`에 `attempt_id = null`로 쌓이고, 제출하면 그 제출에 묶인다. 그래서 새로고침해도 받은 힌트가 다시 보이고(조회 응답이 "이번 풀이에서 이미 받은 것"만 `hint`·`hintPage`로 채워 줌), 다시 풀기에서는 처음부터 다시 받는다

**트러블슈팅: enum 칸과 ddl-auto** — 처음엔 힌트 종류를 enum 문자열(`HINT`, `FIFTY_FIFTY`)로 저장했다. Hibernate 7은 enum 칸에 "이 값들만 허용" CHECK 제약을 만드는데, `ddl-auto: update`는 기존 제약을 고치지 않는다. 그래서 50:50을 근거 페이지(`SOURCE`)로 바꾸자 새 값 저장이 DB에서 거부됐다(테스트에서 발견). 운영 DB를 손으로 고치지 않도록 단계를 **숫자(1, 2)** 로 저장하는 새 표 `quiz_hint_requests`를 만들었다. 같은 이유로 `hint_level`도 Java `int`와 같은 `integer`로 둔다(`smallint`로 두면 ddl-auto가 시작할 때마다 타입 변경을 시도하다 실패)

### 기록
- `quiz_attempts`(제출 1번 = 1줄, 점수) + `quiz_answers`(문제별 내 답, 맞았는지, 받은 힌트 단계) → 다시 풀 수 있고, 목록의 "내 최고 점수"는 `GROUP BY`로 한 번에 구한다. 오답(`correct = false`)은 Phase 4 오답 노트에서 쓴다

## 학습 현황

- **새 테이블 없이** 기존 기록(`quiz_attempts`, `quiz_answers`, `chat_messages`)을 조회할 때마다 집계한다. 데이터가 적은 지금은 통계 테이블을 따로 두고 맞춰 갱신하는 것보다 단순하고 틀릴 일이 없다. 느려지면 그때 요약 테이블이나 캐시(Redis)를 둘 자리
- 집계 쿼리는 `COUNT`, `AVG`, `FILTER (WHERE ...)`, `DISTINCT ON`처럼 SQL 기능을 많이 써서 JPQL 대신 `NamedParameterJdbcTemplate`으로 SQL을 그대로 썼다 (`StatsQueryRepository`)
  - `FILTER`: 같은 묶음에서 조건에 맞는 줄만 따로 센다 → 전체 값과 최근 7일 값을 쿼리 한 번에
  - `DISTINCT ON (문제 id)`: 같은 문제를 여러 번 틀렸으면 가장 최근 것 하나만 → 오답 노트가 중복으로 쌓이지 않는다
- 그룹 현황은 **그 그룹 문서로 한 활동만** 센다. 평균 점수는 제출할 때마다의 정답률(맞힌 수 / 문제 수)의 평균. 힌트 사용률은 제출한 문제(`quiz_answers` 한 줄) 중 힌트를 한 단계라도 받은 비율(`hint_level > 0`)
- "이번 주"는 사용자 기준인 **한국 시간 월요일 0시**부터. 서버(Render)는 UTC로 돌기 때문에, 한국 시간 월요일 0시를 서버 시간대로 바꿔 DB 값과 비교한다

## 알림

| 언제 | 누구에게 | 누르면 |
| --- | --- | --- |
| 그룹에 새 문서 업로드 | 올린 사람을 뺀 그룹 멤버 | 문서 화면 |
| 문서 임베딩 완료 / 실패 | 올린 사람 | 문서 화면 |
| 새 퀴즈 생성 | 만든 사람을 뺀 그룹 멤버 | 퀴즈 화면 |
| 새 멤버 참여 | 방장 (방장 본인이 들어온 경우 제외) | 그룹 화면 |
| 방장이 됨 / 그룹에서 내보내짐 | 당사자 | 그룹 화면 / 메인 (더는 그룹에 못 들어가므로) |

- **커밋된 뒤에 저장**: 각 서비스는 "일이 일어났다"는 이벤트만 보내고(`ApplicationEventPublisher`), `NotificationEventListener`가 `@TransactionalEventListener`(기본 AFTER_COMMIT)로 받는다. 원래 작업이 롤백되면 알림도 생기지 않는다 (방장 넘기기가 취소됐는데 "방장이 됐어요"가 오면 안 되므로). 트랜잭션 밖에서 보낸 이벤트(업로드·임베딩은 저장이 이미 끝난 뒤 보냄)는 `fallbackExecution = true`로 바로 처리
  - 커밋 뒤 단계에서는 원래 트랜잭션에 더 쓸 수 없어서 알림 저장은 `REQUIRES_NEW`로 새 트랜잭션
  - 알림 저장이 실패해도(DB 오류 등) 리스너가 예외를 잡아 로그만 남긴다 → 업로드·퀴즈 생성 등 원래 요청은 성공 그대로
  - 문서·그룹·퀴즈 코드는 알림을 몰라도 된다 (누구에게 어떤 문구로 보낼지는 리스너 한 곳에)
- **`type`은 enum 칸이 아니라 문자열**: Hibernate가 enum 칸에 CHECK 제약을 만들고 ddl-auto가 고치지 않아, 알림 종류를 늘리면 저장이 거부된다 (힌트 기능에서 겪은 문제)
- **커서 페이징**: `WHERE user_id = ? AND id < 커서 ORDER BY id DESC LIMIT 21`. OFFSET과 달리 그사이 새 알림이 생겨도 다음 페이지가 밀려 같은 알림이 두 번 나오지 않고, 뒤 페이지도 앞을 세어 건너뛰지 않는다. 21개를 읽어 다음 페이지가 있는지 안다
- **시간대**: `createdAt`은 `+00:00`처럼 시간대를 붙여 보낸다. 운영 서버는 UTC라 시간대 없이 보내면 브라우저가 한국 시간으로 읽어 새 알림이 "9시간 전"으로 보인다
- **30일 지난 알림 삭제**: `@Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")` + 서버 시작 때 한 번. Render 무료 서버는 15분간 요청이 없으면 잠들어 새벽 4시를 놓칠 수 있어서, 깨어날 때(= 재시작)도 지운다

### 폴링과 SSE

- **폴링**: 브라우저가 정해진 간격(60초)마다 "안 읽은 거 몇 개야?"를 묻는다. 평범한 HTTP 요청이라 서버는 아무것도 기억하지 않는다. 대신 알림이 최대 60초 늦게 보이고, 새 알림이 없어도 요청이 간다
- **SSE(Server-Sent Events)**: 브라우저가 연결을 하나 열어 두고, 서버가 알림이 생기는 순간 그 연결로 밀어 준다. 바로 보이지만 서버가 사용자마다 열린 연결을 들고 있어야 한다
- **폴링을 고른 이유**
  - 알림은 몇 초 늦어도 되는 정보다 (채팅처럼 즉시 주고받는 게 아님). 60초 지연이 사용성에 큰 문제가 없다
  - 무료 서버(512MB, 1대)에 사용자마다 연결을 붙잡아 두지 않아도 된다. Render 무료 서버는 요청이 없으면 잠드는데, SSE 연결은 끊김·재연결 처리가 따로 필요하다
  - 서버가 여러 대가 되면 SSE는 "이 사용자의 연결을 가진 서버"를 찾아 전달해야 한다(Redis Pub/Sub 등). 폴링은 어느 서버가 받아도 DB에서 세면 된다
  - 요청 부담을 줄이려고 개수만 묻는 가벼운 API(`COUNT`, `(user_id, is_read)` 인덱스)로 하고, **탭이 화면에 보일 때만** 묻는다(`visibilitychange`). 다른 탭을 보는 동안은 멈추고, 돌아오면 바로 한 번 묻는다
  - 이벤트를 받는 쪽(리스너)과 저장이 이미 분리돼 있어서, 나중에 SSE로 바꿀 때 리스너에서 "열린 연결에 보내기"만 더하면 된다

## 채팅 답변 표시와 로딩

- **마크다운**: `react-markdown` + `remark-breaks`(엔터 한 번도 줄바꿈). 문단·굵게·기울임·목록·줄바꿈만 허용하고(`allowedElements`, 나머지는 글자만 남김), 답변 속 HTML은 무시한다(`skipHtml`). 글을 HTML로 끼워 넣지 않고(`dangerouslySetInnerHTML` 없음) React 요소로 그려서 `<img onerror>` 같은 것도 실행되지 않는다
  - 스트리밍 중에는 닫히지 않은 `**`를 임시로 닫고, 끝에 걸린 미완성 인용 `(3`을 잠깐 감춰 기호가 깜박이지 않게 한다. 커서는 마지막 문단 끝에 CSS(`::after`)로 붙인다
- **"(N쪽)" 정리** (`citations.ts`, 화면 표시만 바꾸고 서버의 `sources` 계산은 그대로): 답변의 인용이 한 종류뿐이면(모두 "(3쪽)") 본문에서 지우고 아래 출처 칩으로만 보여 준다. 여러 쪽이 섞이면 문장 끝(마침표 뒤)의 작은 칩으로 바꾸고, 바로 앞과 같은 쪽이 연달아 나오면 지운다. 칩을 누르면 PDF가 그 쪽으로 가고 페이지 테두리가 형광펜 색으로 2초쯤 강조된다
- **첫 로딩**: 데이터가 오기 전에는 제목·목록·PDF·문제 자리에 회색 막대(스켈레톤, `components/Loading`). 5초 넘게 응답이 없으면 "서버를 깨우는 중이에요. 최대 1분 정도 걸릴 수 있어요" 안내(`useIsSlow`). Render 무료 서버가 잠들면 첫 요청에 약 65초가 걸려, 그동안 빈 화면이면 고장 난 것처럼 보이기 때문. 적용: 로그인·가입 버튼, 메인, 그룹(문서·퀴즈·학습 현황 탭), 문서 상세, 퀴즈

## 반응형 (폰·태블릿)

규칙은 DESIGN.md 7절. 기준은 **폰 768px 미만, 태블릿 768~1023px**.

- **미디어쿼리**: "화면 폭이 이 조건일 때만 이 CSS를 적용하라"는 CSS 문법. `@media (max-width: 767.98px) { ... }` 안의 규칙은 폭이 768px보다 좁을 때만 적용된다. 그래서 같은 HTML이 화면 폭에 따라 다른 배치가 된다. JS로 폭을 재지 않고 CSS만으로 바꾸므로, 화면을 돌리거나 창 크기를 바꿔도 바로 반영된다
  - 구간마다 달라지는 값(본문 여백, 누르는 영역 크기, 입력칸 글자 크기)은 `tokens.css`의 CSS 변수를 미디어쿼리 안에서 바꾼다. 각 화면은 변수만 쓰면 된다
- **문서 상세를 폰에서 탭으로 바꾼 이유**: 데스크톱은 PDF와 채팅(최소 380px)을 나란히 둔다. 폰 폭(360~393px)에 둘을 나란히 두면 PDF 글자를 읽을 수 없고 채팅도 한 줄에 몇 글자 안 들어간다. 위아래로 쌓으면 키보드가 올라올 때 PDF가 거의 안 보인다. 그래서 한 번에 하나만 화면 전체로 보여 주고 탭으로 바꾼다. 대신 "답변의 근거를 바로 확인"하는 흐름이 끊기지 않게, 출처 칩(1쪽)을 누르면 PDF 탭으로 자동 전환하고 그 쪽으로 이동한다. 탭을 바꿔도 칸을 없애지 않고 숨기기만 해서 대화와 보던 쪽이 그대로 남는다
- **PDF 폭**: react-pdf의 `<Page width>`는 px 숫자만 받는다. `ResizeObserver`로 PDF 칸 폭을 재서 넘긴다 (360px 폰에서 336px, 393px에서 369px)
- **키보드와 채팅 입력창**: 문서 상세 높이를 `100dvh`(지금 보이는 높이)로 두고 입력창을 맨 아래 칸에 둔다. `viewport`의 `interactive-widget=resizes-content`로 안드로이드 크롬도 키보드가 올라오면 높이가 줄어든다
- **확인 방법**: Playwright(헤드리스 크로미움, 크롬 개발자 도구 기기 모드와 같은 방식)로 360×780·393×852·768×1024에서 9개 화면을 열어 가로 넘침, 44px 미만 버튼, 16px 미만 입력칸을 검사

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

## RAG 구현 메모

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
5. 확인: 문서 화면에서 질문해 답변이 오는지 본다
