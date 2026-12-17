import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router'
import { login, signup } from '../../api/authApi'
import { ApiError, NETWORK_ERROR_MESSAGE } from '../../api/client'
import { useAuthStore } from '../../stores/authStore'
import Field from './Field'
import { redirectTarget } from './redirect'
import { WakeNotice } from '../../components/Loading/Loading'
import styles from './AuthPage.module.css'

type Errors = { email?: string; nickname?: string; password?: string; passwordConfirm?: string }

// 이메일 모양만 간단히 확인 (최종 확인은 서버가 한다)
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

// 가입 화면 (/signup). 가입이 끝나면 바로 로그인까지 해서 화면으로 들어간다.
function SignupPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const token = useAuthStore((s) => s.token)
  const saveLogin = useAuthStore((s) => s.login)

  const [email, setEmail] = useState('')
  const [nickname, setNickname] = useState('')
  const [password, setPassword] = useState('')
  const [passwordConfirm, setPasswordConfirm] = useState('')
  const [errors, setErrors] = useState<Errors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [isSubmitting, setIsSubmitting] = useState(false)

  if (token) return <Navigate to={redirectTarget(location.state)} replace />

  function validate(): Errors {
    const next: Errors = {}
    if (!email.trim()) next.email = '이메일을 입력해 주세요'
    else if (!EMAIL_PATTERN.test(email.trim())) next.email = '이메일 형식이 맞지 않아요'
    if (!nickname.trim()) next.nickname = '닉네임을 입력해 주세요'
    else if (nickname.trim().length > 30) next.nickname = '닉네임은 30자 이하로 입력해 주세요'
    if (password.length < 8 || password.length > 72) next.password = '비밀번호는 8자 이상 72자 이하로 입력해 주세요'
    if (password !== passwordConfirm) next.passwordConfirm = '비밀번호가 서로 달라요'
    return next
  }

  async function handleSubmit(e: FormEvent<HTMLFormElement>) {
    e.preventDefault()
    const next = validate()
    setErrors(next)
    setFormError(null)
    if (Object.keys(next).length > 0) return

    setIsSubmitting(true)
    try {
      await signup(email.trim(), password, nickname.trim())
      // 가입 성공 → 같은 정보로 바로 로그인
      const res = await login(email.trim(), password)
      saveLogin(res.accessToken, res.user)
      navigate(redirectTarget(location.state), { replace: true })
    } catch (err) {
      if (err instanceof ApiError && err.status === 409) {
        setErrors({ email: err.message }) // 이미 가입된 이메일
      } else if (err instanceof ApiError && err.field) {
        setErrors({ [err.field]: err.message }) // 서버가 알려 준 칸 (예: email 형식)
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
        <h1 className={styles.title}>가입하기</h1>
        <p className={styles.subtitle}>가입하면 스터디 그룹을 만들거나 초대 코드로 참여할 수 있어요.</p>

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
            id="nickname"
            label="닉네임"
            autoComplete="nickname"
            maxLength={30}
            value={nickname}
            onChange={(e) => setNickname(e.target.value)}
            error={errors.nickname}
            hint="그룹원에게 보이는 이름이에요"
          />
          <Field
            id="password"
            label="비밀번호"
            type="password"
            autoComplete="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            error={errors.password}
            hint="8자 이상"
          />
          <Field
            id="passwordConfirm"
            label="비밀번호 확인"
            type="password"
            autoComplete="new-password"
            value={passwordConfirm}
            onChange={(e) => setPasswordConfirm(e.target.value)}
            error={errors.passwordConfirm}
          />
          <button type="submit" className={styles.submit} disabled={isSubmitting}>
            {isSubmitting ? '가입하는 중…' : '가입하기'}
          </button>
          {/* 무료 서버가 잠들어 있으면 첫 요청에 1분 가까이 걸린다 → 5초 넘으면 안내 */}
          <WakeNotice waiting={isSubmitting} />
        </form>

        <p className={styles.switch}>
          이미 계정이 있나요?
          <Link to="/login" state={location.state} className={styles.switchLink}>
            로그인
          </Link>
        </p>
      </div>
    </div>
  )
}

export default SignupPage
