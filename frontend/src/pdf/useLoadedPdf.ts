import { useCallback, useEffect, useRef, useState } from 'react'
import { useAuthStore } from '../stores/authStore'
import { PDF_OPTIONS, pdfjs } from './pdfSetup'

// pdf.js가 돌려주는 "불러오는 작업"과 "다 불러온 문서" 타입 (pdfjs-dist를 직접 설치하지 않고 함수 타입에서 꺼낸다)
type LoadingTask = ReturnType<typeof pdfjs.getDocument>
export type LoadedPdf = Awaited<LoadingTask['promise']>

export type PdfStatus = 'idle' | 'loading' | 'ready' | 'error'

// PDF를 "한 번만" 불러와 들고 있는 훅. load()를 처음 부를 때 받기 시작하고, 그 뒤로는 같은 문서를 계속 쓴다.
// 퀴즈 화면에서 근거 페이지 창을 열고 닫아도 다시 받지 않는다 (화면을 떠나면 정리).
//
// HTTP Range: 서버가 "Accept-Ranges: bytes"를 주면 pdf.js가 파일 전체 대신 필요한 부분만 64KB씩 요청한다.
//  - disableAutoFetch: 보지 않는 나머지 부분을 뒤에서 몰래 받지 않는다 (근거 페이지 한 장만 볼 거라서)
//  - disableStream: 처음부터 전체를 흘려 받지 않고 부분 요청으로만
// 서버가 부분 요청을 지원하지 않으면 pdf.js가 알아서 전체를 받는다 (그래도 동작은 같다)
export function useLoadedPdf(fileUrl: string) {
  const [status, setStatus] = useState<PdfStatus>('idle')
  const [doc, setDoc] = useState<LoadedPdf | null>(null)
  const taskRef = useRef<LoadingTask | null>(null) // 지금 받는 중(또는 받은) 작업. 있으면 다시 시작하지 않는다

  const load = useCallback(() => {
    if (taskRef.current) return
    const token = useAuthStore.getState().token
    const task = pdfjs.getDocument({
      url: fileUrl,
      httpHeaders: token ? { Authorization: `Bearer ${token}` } : {},
      ...PDF_OPTIONS,
      disableAutoFetch: true,
      disableStream: true,
      rangeChunkSize: 65536, // 한 번에 요청하는 크기 (64KB, pdf.js 기본값)
    })
    taskRef.current = task
    setStatus('loading')
    task.promise.then(
      (loaded) => {
        setDoc(loaded)
        setStatus('ready')
      },
      () => {
        taskRef.current = null // 실패하면 다음에 다시 시도할 수 있게
        setStatus('error')
      },
    )
  }, [fileUrl])

  // 화면을 떠날 때 받던 것을 멈추고 pdf.js가 잡고 있던 메모리를 돌려준다
  useEffect(() => {
    return () => {
      taskRef.current?.destroy()
      taskRef.current = null
    }
  }, [])

  return { status, doc, load }
}
