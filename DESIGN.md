# study-ai 디자인 명세

화면설계서(Claude 캔버스)를 코드로 옮기기 위한 명세. 프론트 구현 시 이 파일을 기준으로 한다.

## 1. 디자인 원칙

- 따뜻한 회백색 바탕 + 짙은 먹색 글자 + 포인트 색은 청록 하나만.
- 카드를 겹겹이 쌓지 않고, 목록은 **선으로 구분**한다 (위쪽 굵은 먹색 선 1px, 행 사이 연한 선).
- 형광펜 노랑은 **PDF 출처 강조에만** 쓴다.
- 모든 화면은 같은 왼쪽 메뉴, 같은 글꼴을 쓴다. (문서 상세 + 채팅 화면만 메뉴 없이 상단 바)

## 2. 디자인 토큰 (CSS 변수로 정의)

```css
:root {
  /* 바탕 */
  --bg: #F7F6F2;            /* 본문 바탕 */
  --bg-sidebar: #EFEDE6;    /* 왼쪽 메뉴, 상단 바 */
  --bg-subtle: #FBFAF7;     /* 입력창, 업로드 영역 */
  --surface: #FFFFFF;       /* 선택된 메뉴, PDF 페이지 */
  --border: #E2DFD6;        /* 연한 구분선 */
  --border-strong: #CFCABD; /* 점선, 버튼 테두리 */

  /* 글자 */
  --ink: #1E2430;           /* 본문 글자, 강조 블록 배경 */
  --ink-2: #4A4F59;         /* 보조 글자 */
  --muted: #7A7F88;         /* 날짜, 라벨 */
  --disabled: #A3A7AE;

  /* 포인트 */
  --accent: #0E7C6B;        /* 버튼, 링크, AI 이름 */
  --accent-hover: #095C50;
  --accent-soft: #E3F1EE;   /* 아이콘 배경, 완료 상태 배경 */
  --accent-border: #9FC9C1; /* 출처 칩 테두리, 업로드 점선 */

  /* 상태 */
  --done-bg: #E3F1EE;     --done-fg: #0B6457;
  --pending-bg: #FBEFD5;  --pending-fg: #845500;  --pending-bar: #C98A12;
  --failed-bg: #F8E3E1;   --failed-fg: #9C3528;

  /* 형광펜 (출처 강조 전용) */
  --highlight: #FFE38A;

  /* 모양 */
  --radius-sm: 4px;   /* 상태 배지 */
  --radius: 6px;      /* 버튼, 메뉴 */
  --radius-lg: 10px;  /* 큰 블록 */
}
```

## 3. 글꼴

- **IBM Plex Sans KR** (Google Fonts, 400 / 500 / 600 / 700)
- 크기: 페이지 제목 28px 700 (letter-spacing -0.5px) / 섹션 제목 15px 600 / 본문 14px / 보조 13px / 라벨 12px

## 4. 공통 레이아웃 (AppShell)

- 왼쪽 메뉴(Sidebar) 220px, 배경 `--bg-sidebar`, 오른쪽 테두리 `--border`
  - 로고: `study·ai` (가운데 점만 `--accent`), 18px 700
  - 메뉴 항목: 14px, padding 8px 12px, radius 6px, 색 `--ink-2`
  - 선택된 항목: 배경 `--surface`, 글자 600, 색 `--ink`
  - "내 스터디 그룹" 라벨(12px `--muted`) 아래 그룹 목록, 맨 아래 "＋ 새 그룹"(색 `--accent`)
  - 가장 아래에 프로필(동그란 아바타 28px + 이름)
- 본문 영역: 배경 `--bg`, padding 40px 44px, 섹션 사이 간격 30px

## 5. 메인 화면 (SCR-000, 경로 `/`)

위에서 아래 순서:

1. **머리말**: 날짜(13px `--muted`, 예: "12월 3일 수요일") + 제목 "오늘도 이어서 공부해 볼까요?"
2. **이어서 공부하기** 블록 (가장 눈에 띄는 요소)
   - 배경 `--ink`, 글자 밝은색, radius 10px, padding 22px 24px
   - 왼쪽: "마지막으로 공부한 문서 · 그룹명"(12px) / 문서 이름(18px 600) / 마지막 질문(13px)
   - 오른쪽: "이어서 질문하기 →" 버튼(배경 `--accent`)
   - 누르면 `/documents/:id`로 이동
3. **최근 문서 / 최근 질문** 두 열 (비율 1.3 : 1, 간격 36px)
   - 각 열: 섹션 제목 + 목록(위쪽 1px `--ink` 선, 행마다 아래 1px `--border` 선, 행 padding 13px)
   - 최근 문서 행: 파일명(14px) + 아래 줄 "그룹명 · 날짜"(12px `--muted`), 오른쪽에 상태 배지
   - 상태 배지: 완료 / 처리 중 / 실패 (2절 상태 색, radius 4px, 12px 500)
   - 완료된 문서만 클릭 가능
   - 최근 질문 행: 질문 내용 + 아래 줄 문서 이름
4. **학습 현황 자리**: 점선 테두리(`--border-strong`) 박스, "3순위 단계에서 추가 예정" 안내만

### 메인 화면이 쓸 API (백엔드 구현 전에는 목업 데이터로)

- `GET /api/groups/me` → 내 그룹 목록
- `GET /api/documents/recent` → 최근 문서 5개 (id, fileName, groupName, uploadedAt, status: DONE | PROCESSING | FAILED)
- `GET /api/chat/recent` → 최근 질문 5개 (documentId, documentName, question)

## 6. 다른 화면 (구현은 나중에)

- SCR-001 문서 업로드 `/groups/:groupId/documents`: 업로드 영역(점선 `--accent-border`, 배경 `--bg-subtle`), 탭(문서 / 퀴즈 예정 / 학습 현황 예정), 선 구분 목록(칸: 파일명 / 올린 사람 / 날짜 `MM.DD` / 상태, 실패는 "다시 시도" 버튼), 처리 중은 진행률 막대
- SCR-002 문서 상세 + 채팅 `/documents/:documentId`: 상단 바 + 왼쪽 PDF 뷰어(출처 문단 `--highlight`) + 오른쪽 채팅(내 질문 말풍선 `--ink`, AI 답변은 말풍선 없이 "study·ai" 이름 + 본문 + 출처 칩)
