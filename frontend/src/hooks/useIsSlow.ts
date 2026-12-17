import { useEffect, useState } from 'react'

// active(기다리는 중)가 ms(기본 5초) 넘게 계속되면 true.
// Render 무료 서버는 15분 동안 요청이 없으면 잠들고, 첫 요청에 1분 가까이 걸린다.
// 보통 요청은 1초 안에 끝나므로 "5초 넘게 응답이 없음"을 "서버가 깨어나는 중"의 신호로 본다
export function useIsSlow(active: boolean, ms = 5000): boolean {
  const [isSlow, setIsSlow] = useState(false)

  useEffect(() => {
    if (!active) return
    const timer = window.setTimeout(() => setIsSlow(true), ms)
    // 응답이 오면(active가 false가 되면) 타이머를 치우고 안내도 내린다
    return () => {
      window.clearTimeout(timer)
      setIsSlow(false)
    }
  }, [active, ms])

  return active && isSlow
}
