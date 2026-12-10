import type { InputHTMLAttributes } from 'react'
import styles from './AuthPage.module.css'

// 라벨 + 입력칸 + (있으면) 입력칸 아래 에러 문구. 로그인·가입 화면이 같이 쓴다.
//
// InputHTMLAttributes<HTMLInputElement>: <input>이 받을 수 있는 속성(type, value, onChange …) 전부의 타입.
// "& { ... }"로 우리가 추가한 label, error를 더한다. ...inputProps로 나머지 속성은 <input>에 그대로 넘긴다.
type FieldProps = InputHTMLAttributes<HTMLInputElement> & {
  label: string
  error?: string
  hint?: string
}

function Field({ label, error, hint, id, ...inputProps }: FieldProps) {
  return (
    <div className={styles.field}>
      {/* htmlFor ↔ id: 라벨을 누르면 입력칸에 커서가 간다 (HTML의 for를 React에서는 htmlFor로 쓴다) */}
      <label htmlFor={id} className={styles.label}>
        {label}
      </label>
      <input
        id={id}
        className={error ? `${styles.input} ${styles.inputError}` : styles.input}
        // 화면 읽기 프로그램에 "이 칸에 문제가 있다"고 알려 준다
        aria-invalid={error ? true : undefined}
        {...inputProps}
      />
      {error ? <p className={styles.fieldError}>{error}</p> : hint && <p className={styles.hint}>{hint}</p>}
    </div>
  )
}

export default Field
