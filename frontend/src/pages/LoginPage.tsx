import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { LoginRequest, StaffResponse } from '../api/schema'
import { Field, FormError, primaryButton } from '../components/ui'

export function LoginPage() {
  const { t } = useTranslation()
  const queryClient = useQueryClient()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')

  const login = useMutation({
    mutationFn: (body: LoginRequest) => api.post<StaffResponse>('/api/auth/login', body),
    onSuccess: (me) => queryClient.setQueryData(['me'], me),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    login.mutate({ username, password })
  }

  return (
    <main className="flex min-h-screen items-center justify-center p-4">
      <form onSubmit={submit} className="w-full max-w-sm space-y-5 rounded-2xl border border-blush bg-white p-8">
        <p className="text-center font-display text-4xl font-semibold tracking-widest text-burgundy">ÉLAN</p>
        <h1 className="text-center font-display text-2xl font-semibold">{t('login.title')}</h1>
        <Field
          label={t('login.username')}
          autoComplete="username"
          autoCapitalize="none"
          autoFocus
          required
          value={username}
          onChange={(event) => setUsername(event.target.value)}
        />
        <Field
          label={t('login.password')}
          type="password"
          autoComplete="current-password"
          required
          value={password}
          onChange={(event) => setPassword(event.target.value)}
        />
        <FormError error={login.error} />
        <button type="submit" className={`${primaryButton} w-full`} disabled={login.isPending}>
          {t('login.submit')}
        </button>
      </form>
    </main>
  )
}
