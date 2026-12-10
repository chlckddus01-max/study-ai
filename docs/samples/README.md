# 데모용 샘플 자료

데모 그룹에 넣는 학습 자료. 저작권 문제가 없도록 직접 쓴 요약 노트다.

| 파일 | 내용 |
|---|---|
| `os-basics.pdf` | 운영체제 핵심 정리 (5쪽): 운영체제의 역할, 프로세스와 스레드, CPU 스케줄링, 동기화와 교착 상태, 메모리 관리 |
| `db-basics.pdf` | 데이터베이스 기초 (5쪽): 관계형 모델과 키, SQL, 정규화, 트랜잭션과 격리 수준, 인덱스 |

- 원본은 같은 이름의 `.html`이고, PDF는 Chrome으로 인쇄해 만들었다 (한 장 = 한 쪽, 장마다 약 700자 → 한 쪽이 조각 하나)
  ```bash
  "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --no-pdf-header-footer \
    --print-to-pdf=$PWD/os-basics.pdf file://$PWD/os-basics.html
  ```
- 데모 그룹에 올리기 (요약·퀴즈까지 만든다, 이미 있으면 건너뜀): `DEMO_PASSWORD=... ./scripts/seed-demo.sh <백엔드 주소>`
