import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { login } from '../../api/authApi'
import { ApiError, NETWORK_ERROR_MESSAGE } from '../../api/client'
import { useAuthStore } from '../../stores/authStore'
import Field from './Field'
import { redirectTarget } from './redirect'
import { WakeNotice } from '../../components/Loading/Loading'
import styles from './AuthPage.module.css'

// 입력칸별 에러 문구. ?: 문제가 없으면 비어 있다
type Errors = { email?: string; password?: string }

// 로그인 화면 (/login)
function LoginPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const token = useAuthStore((s) => s.token)
  const saveLogin = useAuthStore((s) => s.login)

  // 입력값도 state로 들고 있다 ("제어 컴포넌트": 화면의 값 = state의 값)
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [errors, setErrors] = useState<Errors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [isSubmitting, setIsSubmitting] = useState(false)

  // 이미 로그인했으면 로그인 화면을 보여 줄 필요가 없다
  if (token) return <Navigate to={redirectTarget(location.state)} replace />

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    // 폼 제출의 기본 동작(페이지 새로고침)을 막고 우리가 직접 처리한다
    e.preventDefault()

    // 1. 화면에서 먼저 확인
    const next: Errors = {}
    if (!email.trim()) next.email = '이메일을 입력해 주세요'
    if (!password) next.password = '비밀번호를 입력해 주세요'
    setErrors(next)
    setFormError(null)
    if (Object.keys(next).length > 0) return

    // 2. 서버에 로그인 요청
    setIsSubmitting(true)
    try {
      const res = await login(email.trim(), password)
      saveLogin(res.accessToken, res.user) // 저장소 + localStorage에 저장
      navigate(redirectTarget(location.state), { replace: true }) // 원래 가려던 곳으로
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        // 이메일·비밀번호 중 무엇이 틀렸는지 서버는 알려 주지 않는다 → 비밀번호 칸 아래에 표시
        setErrors({ password: err.message })
      } else if (err instanceof ApiError && err.field) {
        setErrors({ [err.field]: err.message })
      } else {
        setFormError(err instanceof ApiError ? err.message : NETWORK_ERROR_MESSAGE)
      }
    } finally {
      setIsSubmitting(false)
    }
  }

  return (
    <div className={styles.page}>
      <div className={styles.box}>
        <Link to="/login" className={styles.logo}>
          study<span className={styles.logoDot}>·</span>ai
        </Link>
        <h1 className={styles.title}>로그인</h1>
        <p className={styles.subtitle}>스터디 그룹의 문서를 함께 읽고 질문해 보세요.</p>

        {/* noValidate: 브라우저 기본 검사 말풍선 대신 우리가 만든 에러 문구를 쓴다 */}
        <form className={styles.form} onSubmit={handleSubmit} noValidate>
          {formError && <p className={styles.formError}>{formError}</p>}
          <Field
            id="email"
            label="이메일"
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            error={errors.email}
            autoFocus
          />
          <Field
            id="password"
            label="비밀번호"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            error={errors.password}
          />
          <button type="submit" className={styles.submit} disabled={isSubmitting}>
            {isSubmitting ? '로그인하는 중…' : '로그인'}
          </button>
          {/* 무료 서버가 잠들어 있으면 첫 요청에 1분 가까이 걸린다 → 5초 넘으면 안내 */}
          <WakeNotice waiting={isSubmitting} />
        </form>

        <p className={styles.switch}>
          처음이신가요?
          {/* state를 그대로 넘겨서, 가입 후에도 원래 가려던 곳으로 간다 */}
          <Link to="/signup" state={location.state} className={styles.switchLink}>
            가입하기
          </Link>
        </p>
      </div>
    </div>
  )
}

export default LoginPage
