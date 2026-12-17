import { useEffect } from 'react'
import { useNotificationStore } from '../stores/notificationStore'

const POLL_MS = 60_000 // 60초

// 안 읽은 알림 개수를 60초마다 서버에 물어본다 (폴링). 단, 브라우저 탭이 화면에 보일 때만.
//
// document.visibilityState: 탭이 화면에 보이면 'visible', 다른 탭으로 가거나 창을 내리면 'hidden'.
// visibilitychange 이벤트: 이 값이 바뀔 때마다 불린다.
//  - 숨겨지면 타이머를 멈춘다 → 아무도 안 보는 탭이 서버에 요청을 보내지 않는다
//  - 다시 보이면 바로 한 번 확인하고 타이머를 다시 켠다 → 돌아왔을 때 숫자가 최신이 된다
export function useUnreadPolling() {
  const refresh = useNotificationStore((s) => s.refresh)

  useEffect(() => {
    let timer: number | undefined

    function start() {
      if (timer !== undefined) return // 이미 돌고 있으면 그대로
      refresh()
      timer = window.setInterval(refresh, POLL_MS)
    }

    function stop() {
      window.clearInterval(timer)
      timer = undefined
    }

    function handleVisibility() {
      if (document.visibilityState === 'visible') start()
      else stop()
    }

    handleVisibility() // 처음 화면이 열렸을 때
    document.addEventListener('visibilitychange', handleVisibility)
    // 정리 함수: 화면을 떠나면(로그아웃 등) 타이머와 이벤트를 모두 치운다
    return () => {
      stop()
      document.removeEventListener('visibilitychange', handleVisibility)
    }
  }, [refresh])
}
