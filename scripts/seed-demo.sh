#!/usr/bin/env bash
# 데모 그룹에 샘플 PDF(docs/samples)를 올리고, 문서마다 요약과 퀴즈를 미리 만들어 둔다.
# 이미 같은 이름의 문서가 있으면 그 문서는 건너뛴다 (여러 번 실행해도 중복되지 않음).
#
#   DEMO_PASSWORD=... ./scripts/seed-demo.sh [백엔드 주소]
#   예) DEMO_PASSWORD=... ./scripts/seed-demo.sh https://study-ai-backend-nul0.onrender.com
#
# AI 호출: 문서마다 임베딩 1번(조각 5개), 요약 1번, 퀴즈 1번 (Gemini 무료 등급 안에서 충분)
set -euo pipefail

BASE="${1:-http://localhost:8080}"
EMAIL="${DEMO_EMAIL:-demo@study-ai.dev}"
: "${DEMO_PASSWORD:?DEMO_PASSWORD 환경변수가 필요해요}"
DIR="$(cd "$(dirname "$0")/../docs/samples" && pwd)"
SAMPLES=(os-basics.pdf db-basics.pdf)

json() { python3 -c "import sys,json; d=json.load(sys.stdin); print($1)"; }

TOKEN=$(curl -sf -X POST "$BASE/api/auth/login" -H 'Content-Type: application/json' \
  -d "$(python3 -c 'import json,os,sys; print(json.dumps({"email":sys.argv[1],"password":os.environ["DEMO_PASSWORD"]}))' "$EMAIL")" \
  | json 'd["accessToken"]')
AUTH=(-H "Authorization: Bearer $TOKEN")

# 데모 계정이 만든 그룹 중 id가 가장 작은 것 = 데모 그룹 (DemoDataInitializer와 같은 기준)
GROUP=$(curl -sf "${AUTH[@]}" "$BASE/api/groups/me" | json 'min(g["id"] for g in d if g["myRole"]=="OWNER")')
echo "데모 그룹: $GROUP"

for f in "${SAMPLES[@]}"; do
  EXISTING=$(curl -sf "${AUTH[@]}" "$BASE/api/groups/$GROUP/documents" | json "next((x['id'] for x in d if x['fileName']=='$f'), '')")
  if [ -n "$EXISTING" ]; then
    echo "$f: 이미 있음 (문서 $EXISTING) → 건너뜀"
    continue
  fi
  DOC=$(curl -sf "${AUTH[@]}" -F "file=@$DIR/$f;type=application/pdf" "$BASE/api/groups/$GROUP/documents" | json 'd["id"]')
  echo "$f: 업로드 (문서 $DOC), 임베딩 기다리는 중"
  for _ in $(seq 1 60); do
    STATUS=$(curl -sf "${AUTH[@]}" "$BASE/api/documents/$DOC" | json 'd["status"]')
    [ "$STATUS" = "DONE" ] && break
    [ "$STATUS" = "FAILED" ] && { echo "임베딩 실패"; exit 1; }
    sleep 3
  done
  curl -sf -X POST "${AUTH[@]}" "$BASE/api/documents/$DOC/summary" > /dev/null && echo "  요약 완료"
  QUIZ=$(curl -sf -X POST "${AUTH[@]}" -H 'Content-Type: application/json' -d '{"count":5}' \
    "$BASE/api/documents/$DOC/quizzes" | json 'd["id"]')
  echo "  퀴즈 완료 (퀴즈 $QUIZ)"
done
