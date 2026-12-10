# study-ai 남은 개발 로드맵

> 기준: 2026-12-10. 업로드·글자 추출·요약·RAG 채팅·배포(Vercel / Render / Neon)까지 완료된 상태에서 시작한다.
> 이 문서는 Claude Code가 순서대로 따라 구현하기 위한 설계서다. CLAUDE.md, DESIGN.md와 함께 읽는다.

---

## 0. 작업 규칙 (모든 단계 공통)

1. **작업 위치**: `/Users/changyeon/IdeaProjects/study-ai`의 `main` 브랜치에서 바로 작업한다. 별도 worktree를 만들지 않는다.
2. **진행 단위**: 한 Phase는 아래의 작은 Step들로 나눠 진행한다. **Step 하나가 끝날 때마다 커밋**하고, Phase가 끝나면 사용자에게 결과를 보고한 뒤 다음 Phase로 넘어간다. (사용자가 "계속 진행"이라고 하면 이어서)
3. **배포 전 확인**: `git push`는 곧 Render·Vercel 자동 배포다. push 전에 로컬에서 동작을 확인하고, 사용자에게 push해도 되는지 묻는다.
4. **DB 변경**: 테이블은 **추가 위주**로 바꾼다. 컬럼 삭제·이름 변경·데이터 삭제가 필요하면 먼저 사용자에게 설명하고 허락을 받는다. 운영 DB(Neon)에 반영되는 변경은 Phase 보고에 꼭 적는다.
5. **무료 한도 지키기**
   - Render 메모리 512MB: 무거운 라이브러리 추가 금지, 대량 데이터를 한 번에 메모리에 올리지 않기
   - Neon 1GB: 큰 데이터(파일, 벡터) 추가 시 용량 고려
   - Gemini 무료 등급: AI 호출은 꼭 필요한 곳에만. 결과는 저장해서 재사용. 429면 기다렸다 재시도
6. **디자인**: 새 화면은 DESIGN.md의 토큰, 글꼴, 레이아웃 원칙을 따른다. 설계서에 없는 화면(로그인, 퀴즈 등)도 같은 톤으로 만든다. (회백색 바탕, 먹색 글자, 청록 포인트 하나, 선으로 구분하는 목록, 카드 남발 금지)
7. **설명하기**: 사용자는 React/TypeScript를 배우는 중이다. 새 개념(JWT, Spring Security 필터, Zustand, 보호된 라우트 등)이 나오면 Phase 보고에 쉽게 설명한다.
8. **문서 갱신**: Phase가 끝나면 CLAUDE.md(현재 상태), README(기능 목록)를 갱신한다.
9. **비밀값**: JWT 비밀키, API 키, DB 비밀번호는 코드·yml에 쓰지 않고 환경변수로만. 새 환경변수가 생기면 Render·Vercel에 등록해야 할 목록을 보고에 적는다.

---

## Phase 1. 회원 / 그룹 (JWT)

### 목표
지금 `userId = 1`, `groupId = 1`로 고정된 부분을 실제 로그인 사용자와 실제 그룹으로 바꾼다. 다른 사람과 초대 코드로 그룹을 만들어 문서를 함께 볼 수 있게 한다.

### 백엔드

**테이블**
| 테이블 | 컬럼 |
|---|---|
| `users` | id, email(unique), password_hash, nickname, created_at |
| `study_groups` | id, name, description, invite_code(unique, 영문+숫자 8자리 랜덤), owner_id, created_at |
| `group_members` | id, group_id, user_id, role(OWNER / MEMBER), joined_at, unique(group_id, user_id) |

- 비밀번호는 **BCrypt**로 해시해서 저장한다. 원문 저장 금지.
- 기존 문서 데이터 이전: "기본 사용자(데모 계정)"와 "기본 그룹"을 만들고, 기존 `documents`의 userId=1, groupId=1을 그 사용자·그룹 id로 연결한다. (기존 문서가 사라지면 안 됨)

**API**
| Method | Path | 설명 | 인증 |
|---|---|---|---|
| POST | `/api/auth/signup` | {email, password, nickname} → 가입. 이메일 형식, 비밀번호 8자 이상 검증. 중복 이메일 409 | 불필요 |
| POST | `/api/auth/login` | {email, password} → {accessToken, user} | 불필요 |
| GET | `/api/users/me` | 내 정보 | 필요 |
| POST | `/api/groups` | {name, description} → 그룹 생성, 만든 사람은 OWNER | 필요 |
| GET | `/api/groups/me` | 내가 속한 그룹 목록 (멤버 수, 문서 수 포함) | 필요 |
| GET | `/api/groups/{groupId}` | 그룹 상세: 이름, 초대 코드, 멤버 목록 | 멤버만 |
| POST | `/api/groups/join` | {inviteCode} → 가입. 이미 멤버면 그대로 성공 처리 | 필요 |
| GET | `/api/groups/{groupId}/documents` | 그 그룹 문서 목록 (기존 목록 API를 그룹 기준으로) | 멤버만 |
| POST | `/api/groups/{groupId}/documents` | 그 그룹에 PDF 업로드 (기존 업로드 API를 그룹 기준으로) | 멤버만 |

- 기존 `/api/documents/{id}/...` API들(상세, 원본, 채팅, 요약, 다시 시도)은 **그 문서가 속한 그룹의 멤버만** 쓸 수 있게 권한 검사를 추가한다. 멤버가 아니면 403.
- `/api/admin/**`은 데모 계정(또는 환경변수로 지정한 관리자 이메일)만 쓰게 막는다.

**인증 방식**
- Spring Security + JWT. Access Token만 사용하고 만료는 하루(24시간). Refresh Token은 이번 범위에서 제외 (README에 "추후 개선"으로 기록).
- 토큰은 `Authorization: Bearer ...` 헤더로 받는다. (프론트 Vercel ↔ 백엔드 Render가 다른 도메인이라 쿠키 방식은 설정이 복잡해서 헤더 방식으로 간다. 이 선택 이유를 README에 남긴다.)
- 인증 없이 열어 둘 경로: `/api/auth/**`, `/actuator/health`, `/api/hello`
- CORS 설정에 `Authorization` 헤더 허용 추가.
- 인증 실패는 401, 권한 없음은 403을 기존 `ApiExceptionHandler` 형식의 JSON으로 응답한다.
- JWT 비밀키는 환경변수 `JWT_SECRET`.

### 프론트

- **화면**
  - `/login`, `/signup`: 가운데 정렬된 단순한 폼. DESIGN.md 톤. 에러 메시지는 입력칸 아래에.
  - 그룹 만들기: 왼쪽 메뉴 "＋ 새 그룹" → 이름·설명 입력 창(모달)
  - 그룹 참여: 메인 화면 또는 메뉴에 "초대 코드로 참여" 입력
  - 그룹 문서 화면 상단에 초대 코드 표시 + 복사 버튼, 멤버 수
- **상태 관리**: Zustand로 `authStore` (token, user, login, logout). 토큰은 localStorage에도 저장해서 새로고침해도 유지.
- **API 호출 공통화**: `api/client.ts`에 fetch 래퍼를 만들어 모든 요청에 토큰 헤더를 붙인다. 401을 받으면 로그아웃 후 `/login`으로 이동.
  - SSE 채팅(`askQuestion`)도 같은 방식으로 헤더를 붙인다.
  - PDF 뷰어(react-pdf)는 `file={{ url, httpHeaders: { Authorization: ... } }}` 형태로 헤더를 넘긴다.
- **보호된 라우트**: 로그인 안 했으면 `/login`으로 보내는 `ProtectedRoute`. 로그인 후에는 원래 가려던 주소로 돌아간다.
- **목업 제거**: Sidebar 그룹 목록, 그룹 이름을 진짜 API(`/api/groups/me`)로 바꾸고 `mocks/`의 그룹 데이터는 삭제.

### 완료 기준
1. A 계정 가입 → 그룹 생성 → PDF 업로드
2. B 계정 가입 → A의 초대 코드로 참여 → A가 올린 문서를 보고 질문할 수 있음
3. C 계정(그룹 미참여)은 그 문서 주소로 직접 들어가도 403, 화면에는 "접근 권한이 없어요" 표시
4. 로그아웃 후 보호된 화면에 들어가면 로그인 화면으로 이동
5. 기존에 올려둔 문서들이 데모 계정의 기본 그룹에 그대로 남아 있음

### Step 나누기 (Step마다 커밋)
1. users 테이블 + 가입/로그인 API + JWT 발급 (아직 다른 API는 막지 않음)
2. Spring Security 필터로 인증 적용, 공개 경로 설정, 401/403 응답
3. 그룹·멤버 테이블 + 그룹 API + 기존 데이터 이전
4. 문서 API들에 그룹 권한 검사 적용
5. 프론트 로그인·가입 화면, authStore, fetch 래퍼, ProtectedRoute
6. 프론트 그룹 만들기·참여·초대 코드, Sidebar 실제 데이터
7. 전체 시나리오(완료 기준 1~5) 확인 → 사용자 허락 후 push → 배포 환경에서 다시 확인

---

## Phase 2. 채팅 기록 저장 + 메인 화면 실제 데이터

### 목표
지금 가짜 데이터인 채팅 기록과 메인 화면(최근 문서, 최근 질문, 이어서 공부하기)을 실제 데이터로 바꾼다.

### 백엔드
**테이블**: `chat_messages` — id, document_id, user_id, role(USER / ASSISTANT), content, sources(jsonb, 페이지 번호 배열), created_at

- 채팅 API에서 질문을 받으면 USER 메시지를 저장하고, 답변 스트림이 끝나면(done) ASSISTANT 메시지와 sources를 저장한다. 중간에 에러가 나면 답변은 저장하지 않는다.
- 채팅 기록은 **사용자별**이다. (같은 문서라도 내 대화만 보임)

**API**
| Method | Path | 설명 |
|---|---|---|
| GET | `/api/documents/{id}/chat/history` | 내 대화 기록 (오래된 순, 최근 50개) |
| GET | `/api/me/recent-documents` | 내 모든 그룹의 최근 문서 5개 (그룹 이름 포함) |
| GET | `/api/me/recent-questions` | 내가 최근에 한 질문 5개 (문서 이름 포함) |
| GET | `/api/me/continue` | 마지막으로 질문한 문서와 마지막 질문. 없으면 204 |

### 프론트
- 문서 상세에 들어오면 기존 대화 기록을 불러와 채팅창에 보여준다.
- 메인 화면: "이어서 공부하기", 최근 문서, 최근 질문을 실제 API로 교체. 데이터가 없을 때의 빈 상태 문구도 만든다. (예: "아직 공부한 문서가 없어요. 그룹에 PDF를 올려 보세요.")
- `mocks/`의 메인 화면, 채팅 기록 목업 삭제.

### 완료 기준
1. 질문하고 새로고침해도 대화가 남아 있음
2. B 계정으로 같은 문서에 들어가면 A의 대화는 안 보임
3. 메인 화면의 세 영역이 실제 데이터로 나오고, 처음 가입한 계정은 빈 상태 문구가 나옴

---

## Phase 3. 퀴즈

### 목표
문서 내용으로 객관식 퀴즈를 만들고, 풀고, 채점하고, 해설과 출처 페이지를 보여준다.

### 백엔드
**테이블**
| 테이블 | 컬럼 |
|---|---|
| `quizzes` | id, document_id, created_by, question_count, created_at |
| `quiz_questions` | id, quiz_id, order_no, question, options(jsonb, 보기 4개), answer_index(0~3), explanation, source_page |
| `quiz_attempts` | id, quiz_id, user_id, score, total, submitted_at |
| `quiz_answers` | id, attempt_id, question_id, selected_index, correct(boolean) |

**퀴즈 생성 방식**
- 문서의 조각(document_chunks) 중 고르게 여러 개를 골라 AI에게 보내고, "이 내용만 근거로 객관식 N문제, 보기 4개, 정답 번호, 해설, 근거 페이지"를 **JSON 형식**으로 받는다.
- AI 응답은 그대로 믿지 않는다. 보기가 4개인지, 정답 번호가 0~3인지, 근거 페이지가 실제 문서 페이지 범위인지 검사하고, 형식이 틀리면 한 번 다시 요청한다. 그래도 틀리면 실패 응답.
- AI 호출은 퀴즈 하나당 1번(재시도 포함 최대 2번). 기본 5문제, 최대 10문제.

**API**
| Method | Path | 설명 |
|---|---|---|
| POST | `/api/documents/{id}/quizzes` | {count} → 퀴즈 생성 |
| GET | `/api/documents/{id}/quizzes` | 그 문서의 퀴즈 목록 (내 최고 점수 포함) |
| GET | `/api/quizzes/{quizId}` | 문제와 보기. **정답과 해설은 절대 포함하지 않는다** |
| POST | `/api/quizzes/{quizId}/attempts` | {answers: [{questionId, selectedIndex}]} → 채점 결과, 정답, 해설, 근거 페이지 |

- 권한: 문서가 속한 그룹의 멤버만.
- 정답을 제출 전에 내려주지 않는 이유(개발자 도구로 정답을 볼 수 있음)를 README 트러블슈팅/설계 포인트에 적는다.

### 프론트
- 문서 상세의 "퀴즈 만들기" 버튼 활성화 → 문제 수 선택(5/10) → 생성 중 로딩 → 퀴즈 화면으로 이동
- 퀴즈 화면 `/quizzes/:quizId`: 한 문제씩, 진행 표시(3 / 5), 이전·다음, 마지막에 제출
- 결과 화면: 점수, 문제별 정답·내 답·해설, "12쪽 보기" 누르면 문서 상세로 이동해 그 페이지를 연다
- 그룹 문서 화면의 "퀴즈" 탭: 그 그룹 문서들의 퀴즈 목록
- 퀴즈 화면은 DESIGN.md 톤. 정답은 청록, 오답은 실패 상태 색(`--failed-*`)을 쓴다.

### 완료 기준
1. 문서에서 5문제 퀴즈가 만들어지고, 문제마다 근거 페이지가 실제 문서 범위 안에 있음
2. 제출 전 `/api/quizzes/{id}` 응답에 정답이 없음
3. 제출하면 점수와 해설이 나오고, 근거 페이지로 이동 가능
4. 같은 퀴즈를 다시 풀 수 있고, 목록에 최고 점수가 보임

---

## Phase 4. 학습 현황 + 오답 노트

### 목표
그룹원별 학습 상황과 내 오답을 모아 본다.

### 백엔드
| Method | Path | 설명 |
|---|---|---|
| GET | `/api/groups/{groupId}/stats` | 멤버별: 이름, 푼 퀴즈 수, 평균 점수, 질문 수, 마지막 활동 시간. 최근 7일 기준 값도 함께 |
| GET | `/api/me/wrong-answers?groupId=` | 내 오답 목록: 문제, 내 답, 정답, 해설, 문서 이름, 근거 페이지 (최근순) |
| GET | `/api/me/weekly` | 메인 화면용: 이번 주 푼 퀴즈 수, 평균 점수, 오답 수 |

- 통계는 기존 테이블(quiz_attempts, quiz_answers, chat_messages)을 집계해서 만든다. 새 테이블은 만들지 않는다.

### 프론트
- 그룹 문서 화면의 "학습 현황" 탭: 멤버별 표(선으로 구분하는 목록 스타일), 나는 강조 표시
- 오답 노트: 학습 현황 탭 안에 "내 오답" 목록. 각 항목에서 근거 페이지로 이동
- 메인 화면의 "학습 현황 자리"를 `/api/me/weekly` 실제 데이터로 교체

### 완료 기준
1. 두 계정이 퀴즈를 풀면 그룹 학습 현황에 둘 다 반영됨
2. 틀린 문제가 오답 노트에 쌓이고, 근거 페이지로 이동됨
3. 메인 화면에 이번 주 요약이 보임

---

## Phase 5. 포트폴리오 마무리

### 목표
면접관이 README만 보고도 프로젝트를 이해하고, 바로 써볼 수 있게 만든다.

1. **데모 계정**: README에 데모 계정 이메일/비밀번호를 적고, 데모 그룹에 샘플 PDF 1~2개와 퀴즈를 미리 넣어 둔다. (샘플 PDF는 저작권 문제 없는 직접 만든 자료로)
2. **README 구성**
   - 한 줄 소개, 배포 주소, "첫 접속 시 서버가 깨어나는 데 약 1분 걸려요" 안내
   - 동작 GIF (업로드 → 질문 → 출처 클릭, 요약, 퀴즈)
   - 기술 스택과 **선택 이유** (Spring Boot, React+TS, PostgreSQL+pgvector, Gemini OpenAI 호환, Render/Neon/Vercel)
   - 구조도 (프론트 → 백엔드 → DB / AI)
   - RAG 흐름 설명 (청킹 800자 + 겹침 150자, 768차원, 상위 5개, 출처 페이지)
   - **트러블슈팅** (문제 → 원인 → 해결):
     - 한글 IME 조합 중 Enter 중복 전송
     - PDF 추출 텍스트의 제어 문자로 DB 저장 실패
     - 한글 PDF 표시(cMap) 문제
     - Spring AI 기본 임베딩 클래스가 Gemini 응답 형식과 맞지 않아 직접 구현
     - JPA가 vector 타입을 못 다뤄 네이티브 SQL 사용
     - Gemini 무료 등급 429 → 묶어 보내기 + 재시도
     - Render 임시 파일 시스템 → PDF를 DB에 저장 (StorageService로 분리)
     - 퀴즈 정답을 제출 전에 내려주지 않기
   - 추후 개선 (Refresh Token, S3 저장소, 하이브리드 검색 등)
3. **테스트**: 핵심 서비스(인증, 그룹 권한, 퀴즈 채점, 출처 추출)에 단위/통합 테스트 추가
4. **CI**: GitHub Actions로 push·PR마다 백엔드 테스트 + 프론트 빌드(tsc 포함) 실행. 배지(badge)를 README에 표시
5. **정리**: 쓰지 않는 코드(`/api/hello`, `AiTestController` 등) 정리 여부를 사용자에게 묻고 처리

---

## Phase 6. 개선 실험 (선택)

시간이 되면 하나씩. 결과는 README에 **수치**로 기록한다.

1. **검색 정확도 평가셋**: 샘플 PDF로 질문 30~50개와 정답 페이지를 만들고, "상위 5개 안에 정답 페이지가 들어있는 비율"을 측정하는 테스트/스크립트
2. **청킹 비교**: 500 / 800 / 1200자, 겹침 0 / 150자 조합별 정확도 비교
3. **하이브리드 검색**: 키워드 검색(PostgreSQL 전문 검색 또는 pg_trgm)과 벡터 검색 점수를 합쳐 순위 매기기. 용어·코드 질문에서 정확도 변화 측정
4. **캐싱 효과**: 요약·퀴즈 재사용으로 줄어든 AI 호출 수 기록

---

## 진행 보고 형식 (Phase 끝날 때마다)

```
## Phase N 완료 보고
- 만든 것:
- 바뀐 테이블 / 운영 DB 영향:
- 새 환경변수 (Render / Vercel에 등록 필요):
- 확인한 것 (완료 기준별):
- 새로 나온 개념 쉬운 설명:
- 남은 문제 / 다음에 할 것:
```
