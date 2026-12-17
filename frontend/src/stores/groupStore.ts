// 내 그룹 목록 저장소 (Zustand).
// 왼쪽 메뉴가 목록을 보여 주고, "새 그룹"·"초대 코드로 참여" 창이 목록에 그룹을 더한다.
// 서로 부모·자식이 아닌 곳에서 같은 목록을 쓰므로 authStore처럼 컴포넌트 밖 저장소에 둔다.
import { create } from 'zustand'
import { fetchMyGroups } from '../api/groupApi'
import type { Group } from '../types/api'

type GroupState = {
  groups: Group[]
  isLoaded: boolean // 목록을 한 번이라도 받아 왔는지 (받기 전에는 "그룹이 없어요"를 보여 주지 않는다)
  loadGroups: () => Promise<void>
  upsertGroup: (group: Group) => void // 새로 만든/참여한 그룹을 목록에 넣는다 (이미 있으면 바꿔 끼움)
  reset: () => void // 로그아웃할 때 비운다 (다음에 로그인한 사람에게 이전 목록이 보이지 않게)
}

export const useGroupStore = create<GroupState>((set) => ({
  groups: [],
  isLoaded: false,

  loadGroups: async () => {
    try {
      set({ groups: await fetchMyGroups() })
    } catch {
      // 목록을 못 불러와도 화면은 그대로 쓸 수 있게 둔다 (401이면 apiFetch가 이미 로그아웃 처리)
    } finally {
      set({ isLoaded: true })
    }
  },

  upsertGroup: (group) =>
    // set에 함수를 넘기면 "지금 값"(state)을 받아서 새 값을 만든다
    set((state) => {
      const exists = state.groups.some((g) => g.id === group.id)
      return {
        groups: exists ? state.groups.map((g) => (g.id === group.id ? group : g)) : [...state.groups, group],
      }
    }),

  reset: () => set({ groups: [], isLoaded: false }),
}))
