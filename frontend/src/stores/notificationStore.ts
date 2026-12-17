// 안 읽은 알림 개수 저장소 (Zustand).
// 종 아이콘이 데스크톱(왼쪽 메뉴 위)과 폰(상단 바) 두 곳에 있어서, 같은 숫자를 함께 보도록 컴포넌트 밖에 둔다.
import { create } from 'zustand'
import { fetchUnreadCount } from '../api/notificationApi'

type NotificationState = {
  unreadCount: number
  refresh: () => Promise<void> // 서버에서 개수를 다시 받아 온다
  setUnreadCount: (count: number | ((prev: number) => number)) => void // 읽음 처리 직후 화면에서 바로 줄일 때
  reset: () => void // 로그아웃할 때
}

export const useNotificationStore = create<NotificationState>((set) => ({
  unreadCount: 0,

  refresh: async () => {
    try {
      set({ unreadCount: await fetchUnreadCount() })
    } catch {
      // 개수 확인이 실패해도(서버가 잠든 동안 등) 화면은 그대로 둔다. 다음 확인 때 다시 시도
    }
  },

  setUnreadCount: (count) =>
    set((state) => ({ unreadCount: Math.max(0, typeof count === 'function' ? count(state.unreadCount) : count) })),

  reset: () => set({ unreadCount: 0 }),
}))
