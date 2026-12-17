// AI 답변 속 "(N쪽)" 인용을 화면에 맞게 정리한다. (서버의 출처 계산 sources와는 별개: 화면 표시만 바꾼다)
//
// 규칙
//  - 답변 전체에서 인용이 한 종류뿐이면(예: 모두 "(3쪽)") 본문에서 지운다 → 아래 출처 칩으로만 보인다
//  - 여러 페이지가 섞여 있으면 각 인용을 문장 끝의 작은 칩으로 바꾼다 (누르면 그 쪽으로 이동)
//    바로 앞 인용과 같은 쪽이 연달아 나오면 반복이므로 지운다
//  - 스트리밍 중 아직 덜 온 인용("(3", "(3쪽")과 닫히지 않은 굵게("**")는 잠깐 감춰서 기호가 깜박이지 않게 한다

// 괄호 안 "3쪽", "3, 5쪽", "3~5쪽". 앞의 공백까지 함께 잡아 지운 자리에 공백이 남지 않게 한다.
// 바로 뒤의 문장부호(. ! ?)도 함께 잡아서, 칩을 "문장이에요. [3쪽]"처럼 문장부호 뒤로 옮긴다
const CITATION = /\s*[(（]\s*(\d+(?:\s*[,~\-–]\s*\d+)*)\s*쪽\s*[)）]([.。!?])?/g
// 스트리밍 중 끝에 걸린 미완성 인용: "(", "(3", "(3, 5", "(3쪽"
const TRAILING_PARTIAL = /\s*[(（]\s*(\d+(?:\s*[,~\-–]\s*\d*)*\s*쪽?)?\s*$/

// 칩 링크 주소 모양. 마크다운 링크 [3쪽](#page-3)로 바꿔 두면 화면 쪽(AnswerText)이 칩 버튼으로 그린다
export const PAGE_LINK_PREFIX = '#page-'

/** "3 , 5" → "3, 5", "3 ~ 5" → "3~5" (같은 인용인지 비교하고 칩에 쓸 모양) */
function normalize(label: string): string {
  return label
    .replace(/\s*,\s*/g, ', ')
    .replace(/\s*[~\-–]\s*/g, '~')
    .trim()
}

/** 답변 글 → 화면에 그릴 마크다운 */
export function prepareAnswer(text: string, isStreaming: boolean): string {
  let md = text
  if (isStreaming) {
    md = md.replace(TRAILING_PARTIAL, '')
    // "**"가 홀수 개 = 굵게가 열리고 아직 안 닫힘 → 임시로 닫아서 별표가 보이지 않게
    if ((md.match(/\*\*/g) ?? []).length % 2 === 1) md += '**'
  }

  const labels = [...md.matchAll(CITATION)].map((m) => normalize(m[1]))
  const distinct = new Set(labels)
  if (distinct.size <= 1) {
    // 한 종류뿐(또는 없음) → 본문에서 지움 (뒤의 문장부호는 남긴다)
    return md.replace(CITATION, (_match, _raw: string, punct?: string) => punct ?? '')
  }

  let previous: string | null = null
  return md.replace(CITATION, (_match, raw: string, punct?: string) => {
    const label = normalize(raw)
    const end = punct ?? ''
    if (label === previous) return end // 바로 앞과 같은 쪽 반복
    previous = label
    const firstPage = label.match(/\d+/)?.[0] // "3~5" → 3쪽으로 이동
    return `${end} [${label}쪽](${PAGE_LINK_PREFIX}${firstPage})`
  })
}
