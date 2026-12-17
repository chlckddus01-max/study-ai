// 알림 API 함수. 모두 로그인한 본인의 알림만 다룬다
import { apiJson } from './client'
import type { AppNotification, NotificationPage } from '../types/api'

// GET /api/notifications — 최신순 20개. cursor를 주면 그 다음(더 오래된) 20개
export function fetchNotifications(cursor?: number): Promise<NotificationPage> {
  const query = cursor ? `?cursor=${cursor}` : ''
  return apiJson<NotificationPage>(`/api/notifications${query}`, { fallback: '알림을 불러오지 못했어요.' })
}

// GET /api/notifications/unread-count — 종 아이콘 배지에 쓰는 안 읽은 개수
export async function fetchUnreadCount(): Promise<number> {
  const res = await apiJson<{ count: number }>('/api/notifications/unread-count', {
    fallback: '알림 개수를 불러오지 못했어요.',
  })
  return res.count
}

// POST /api/notifications/:id/read
export function markNotificationRead(id: number): Promise<AppNotification> {
  return apiJson<AppNotification>(`/api/notifications/${id}/read`, {
    method: 'POST',
    fallback: '읽음 처리하지 못했어요.',
  })
}

// POST /api/notifications/read-all
export function markAllNotificationsRead(): Promise<{ updated: number }> {
  return apiJson<{ updated: number }>('/api/notifications/read-all', {
    method: 'POST',
    fallback: '읽음 처리하지 못했어요.',
  })
}
