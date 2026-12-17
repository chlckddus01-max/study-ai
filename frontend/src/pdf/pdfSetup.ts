import { pdfjs } from 'react-pdf'
// PDF 위에 글자 선택 레이어, 링크 레이어를 올리기 위한 react-pdf 기본 CSS
import 'react-pdf/dist/Page/TextLayer.css'
import 'react-pdf/dist/Page/AnnotationLayer.css'

// PDF를 쓰는 화면(문서 상세의 PdfViewer, 퀴즈의 근거 페이지)이 함께 쓰는 pdf.js 설정.
// 한 곳에 모아 두어 어느 화면을 먼저 열어도 같은 설정이 적용되게 한다.

// PDF 해석은 무거워서 화면이 멈추지 않도록 별도 스레드(Web Worker)에서 한다. 그 파일 위치를 알려 준다.
pdfjs.GlobalWorkerOptions.workerSrc = new URL('pdfjs-dist/build/pdf.worker.min.mjs', import.meta.url).toString()

// 한글 PDF 중에는 글꼴을 파일 안에 넣지 않고 "명조/고딕을 써라"는 이름만 적어 둔 것이 많다.
// 그런 PDF를 그리려면 pdf.js에 CMap(글자 코드 → 유니코드 변환표)과 기본 글꼴 데이터가 필요하다.
// 없으면 영어·숫자만 보이고 한글 자리가 비어 버린다.
// 지금은 설치된 pdfjs와 같은 버전의 파일을 CDN(unpkg)에서 받는다. (배포 때는 직접 서빙하는 방식으로 바꿀 수 있음)
// 객체를 모듈에 한 번만 만든다: 렌더링마다 새 객체가 만들어지면 react-pdf가 "옵션이 바뀌었다"며 PDF를 다시 불러온다.
export const PDF_OPTIONS = {
  cMapUrl: `https://unpkg.com/pdfjs-dist@${pdfjs.version}/cmaps/`,
  cMapPacked: true,
  standardFontDataUrl: `https://unpkg.com/pdfjs-dist@${pdfjs.version}/standard_fonts/`,
}

export { pdfjs }
