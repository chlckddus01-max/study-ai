import { useEffect, useRef, useState } from 'react'
import { createPortal } from 'react-dom'
import { useNavigate } from 'react-router'
import { fetchNotifications, markAllNotificationsRead, markNotificationRead } from '../../api/notificationApi'
import { useNotificationStore } from '../../stores/notificationStore'
import type { AppNotification } from '../../types/api'
import { formatRelative } from '../../utils/date'
import styles from './NotificationBell.module.css'

type NotificationBellProps = {
  onOpen?: () => void // 목록을 열 때 할 일 (폰: 왼쪽 서랍 메뉴 닫기)
}

// 종 아이콘 + 안 읽은 개수 배지. 누르면 알림 목록이 열린다.
// 목록은 넓은 화면에서는 종 아래에 뜨는 작은 창, 폰(768px 미만)에서는 전체 화면 (모양은 CSS가 바꾼다).
// 개수 자체는 AppShell의 useUnreadPolling이 60초마다 새로 받아 저장소에 넣는다.
function NotificationBell({ onOpen }: NotificationBellProps) {
  const unreadCount = useNotificationStore((s) => s.unreadCount)
  const [isOpen, setIsOpen] = useState(false)
  // 넓은 화면에서 창을 띄울 위치 (종 버튼 바로 아래). 폰에서는 CSS가 전체 화면으로 덮어쓴다
  const [position, setPosition] = useState({ top: 0, left: 0 })
  const buttonRef = useRef<HTMLButtonElement>(null) // useRef: 화면의 실제 요소(버튼)를 가리키는 손잡이

  function open() {
    const rect = buttonRef.current?.getBoundingClientRect() // 버튼이 화면 어디에 있는지
    if (rect) {
      const width = 360
      setPosition({ top: rect.bottom + 8, left: Math.max(8, Math.min(rect.left, window.innerWidth - width - 8)) })
    }
    onOpen?.()
    setIsOpen(true)
  }

  // 배지 숫자: 100개부터는 "99+"
  const badge = unreadCount > 99 ? '99+' : String(unreadCount)

  return (
    <>
      <button
        ref={buttonRef}
        type="button"
        className={styles.bell}
        onClick={() => (isOpen ? setIsOpen(false) : open())}
        aria-label={unreadCount > 0 ? `알림 ${unreadCount}개 안 읽음` : '알림'}
        aria-expanded={isOpen}
      >
        <BellIcon />
        {unreadCount > 0 && (
          <span className={styles.badge} aria-hidden="true">
            {badge}
          </span>
        )}
      </button>
      {isOpen && <NotificationPanel position={position} onClose={() => setIsOpen(false)} />}
    </>
  )
}

type NotificationPanelProps = {
  position: { top: number; left: number }
  onClose: () => void
}

// 알림 목록 창. 열릴 때마다 첫 20개를 새로 불러온다
function NotificationPanel({ position, onClose }: NotificationPanelProps) {
  const navigate = useNavigate()
  const unreadCount = useNotificationStore((s) => s.unreadCount)
  const setUnreadCount = useNotificationStore((s) => s.setUnreadCount)
  const refreshCount = useNotificationStore((s) => s.refresh)

  const [items, setItems] = useState<AppNotification[]>([])
  const [nextCursor, setNextCursor] = useState<number | null>(null)
  const [isLoading, setIsLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  // 첫 페이지 (창이 열릴 때 한 번). 배지 숫자도 이참에 최신으로 맞춘다
  useEffect(() => {
    let ignore = false // 응답이 오기 전에 창이 닫히면 결과를 버린다
    fetchNotifications()
      .then((page) => {
        if (ignore) return
        setItems(page.items)
        setNextCursor(page.nextCursor)
      })
      .catch((e: Error) => !ignore && setError(e.message))
      .finally(() => !ignore && setIsLoading(false))
    refreshCount()
    return () => {
      ignore = true
    }
  }, [refreshCount])

  // Esc로 닫기, 폰 전체 화면일 때 뒤 화면이 같이 스크롤되지 않게
  useEffect(() => {
    function handleKey(e: KeyboardEvent) {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', handleKey)
    return () => window.removeEventListener('keydown', handleKey)
  }, [onClose])

  async function loadMore() {
    if (nextCursor === null) return
    setIsLoading(true)
    try {
      const page = await fetchNotifications(nextCursor)
      setItems((prev) => [...prev, ...page.items]) // 이어 붙이기
      setNextCursor(page.nextCursor)
    } catch (e) {
      setError((e as Error).message)
    } finally {
      setIsLoading(false)
    }
  }

  // 항목을 누르면: 읽음 처리 → 창 닫기 → 그 화면으로 이동.
  // 읽음 처리가 실패해도 이동은 한다 (알림을 보러 온 게 목적이므로)
  async function openItem(item: AppNotification) {
    if (!item.read) {
      setUnreadCount((n) => n - 1) // 서버 응답을 기다리지 않고 숫자부터 줄인다
      markNotificationRead(item.id).catch(() => refreshCount()) // 실패하면 서버 숫자로 되돌린다
    }
    onClose()
    navigate(item.link)
  }

  async function readAll() {
    setItems((prev) => prev.map((item) => ({ ...item, read: true })))
    setUnreadCount(0)
    try {
      await markAllNotificationsRead()
    } catch (e) {
      setError((e as Error).message)
      refreshCount()
    }
  }

  // createPortal: 창을 <body> 바로 아래에 그린다. 왼쪽 메뉴(서랍) 안에 그리면 메뉴의 크기·겹침 순서에 갇히기 때문
  return createPortal(
    <>
      {/* 바깥을 누르면 닫히게 하는 투명한 막 */}
      <div className={styles.backdrop} onClick={onClose} />
      <section
        className={styles.panel}
        style={{ top: position.top, left: position.left }}
        role="dialog"
        aria-label="알림"
      >
        <header className={styles.panelHeader}>
          <h2 className={styles.panelTitle}>알림</h2>
          <button type="button" className={styles.readAll} onClick={readAll} disabled={unreadCount === 0}>
            모두 읽음
          </button>
          <button type="button" className={styles.close} onClick={onClose} aria-label="알림 닫기">
            ×
          </button>
        </header>

        <div className={styles.list}>
          {error && <p className={styles.error}>{error}</p>}
          {!isLoading && !error && items.length === 0 && <p className={styles.empty}>아직 알림이 없어요</p>}
          <ul>
            {items.map((item) => (
              <li key={item.id}>
                <button
                  type="button"
                  className={item.read ? styles.item : `${styles.item} ${styles.unread}`}
                  onClick={() => openItem(item)}
                >
                  {/* 안 읽은 알림 앞의 청록 점 */}
                  <span className={styles.dot} aria-hidden="true" />
                  <span className={styles.itemText}>
                    <span className={styles.itemTitle}>{item.title}</span>
                    <span className={styles.itemBody}>{item.body}</span>
                    <span className={styles.itemTime}>{formatRelative(item.createdAt)}</span>
                  </span>
                </button>
              </li>
            ))}
          </ul>
          {isLoading && <p className={styles.empty}>불러오는 중…</p>}
          {!isLoading && nextCursor !== null && (
            <button type="button" className={styles.more} onClick={loadMore}>
              이전 알림 더 보기
            </button>
          )}
        </div>
      </section>
    </>,
    document.body,
  )
}

// 종 모양 선 아이콘 (글자색을 따라간다: currentColor)
function BellIcon() {
  return (
    <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
      strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9" />
      <path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" />
    </svg>
  )
}

export default NotificationBell
