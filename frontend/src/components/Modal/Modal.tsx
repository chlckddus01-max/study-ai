import { useEffect } from 'react'
import type { ReactNode } from 'react'
import { createPortal } from 'react-dom'
import styles from './Modal.module.css'

type ModalProps = {
  title: string
  onClose: () => void
  children: ReactNode // 여는 태그와 닫는 태그 사이에 넣은 내용 (<Modal>여기</Modal>)
}

// 화면 가운데 뜨는 작은 창. 바깥(어두운 배경)을 누르거나 Esc를 누르면 닫힌다.
// 부모가 "열려 있을 때만" 그린다: {isOpen && <Modal ...>}
function Modal({ title, onClose, children }: ModalProps) {
  // Esc 키로 닫기: 창이 떠 있는 동안만 키보드 이벤트를 듣고, 닫히면(정리 함수) 그만 듣는다
  useEffect(() => {
    function handleKey(e: KeyboardEvent) {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', handleKey)
    return () => window.removeEventListener('keydown', handleKey)
  }, [onClose])

  // createPortal(내용, 위치): 컴포넌트 트리 안에서 쓰지만, 실제 화면 요소는 <body> 바로 아래에 붙인다.
  // 폰의 서랍 메뉴(움직이는 transform이 걸린 상자) 안에서 창을 열어도, 서랍 크기에 갇히지 않고 화면 전체를 덮게 하려는 것
  return createPortal(
    // 바깥 배경을 누르면 닫는다. 창 안을 누른 것은 e.target이 배경이 아니므로 닫히지 않는다
    <div className={styles.backdrop} onMouseDown={(e) => e.target === e.currentTarget && onClose()}>
      <div className={styles.dialog} role="dialog" aria-modal="true" aria-labelledby="modal-title">
        <div className={styles.header}>
          <h2 id="modal-title" className={styles.title}>
            {title}
          </h2>
          <button type="button" className={styles.close} onClick={onClose} aria-label="닫기">
            ×
          </button>
        </div>
        {children}
      </div>
    </div>,
    document.body,
  )
}

export default Modal
