import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { ChangePasswordRequest } from '../api/schema'
import { Field, fieldError, FormError, PageTitle, primaryButton } from '../components/ui'

export function PasswordPage() {
  const { t } = useTranslation()
  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')

  const change = useMutation({
    mutationFn: (body: ChangePasswordRequest) => api.post('/api/auth/password', body),
    onSuccess: () => {
      setCurrentPassword('')
      setNewPassword('')
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    change.mutate({ currentPassword, newPassword })
  }

  return (
    <div className="max-w-md space-y-6">
      <PageTitle>{t('password.title')}</PageTitle>
      <form onSubmit={submit} className="space-y-5">
        <Field
          label={t('password.current')}
          type="password"
          autoComplete="current-password"
          required
          value={currentPassword}
          onChange={(event) => setCurrentPassword(event.target.value)}
          error={fieldError(change.error, 'currentPassword')}
        />
        <Field
          label={t('password.new')}
          type="password"
          autoComplete="new-password"
          required
          hint={t('password.hint')}
          value={newPassword}
          onChange={(event) => setNewPassword(event.target.value)}
          error={fieldError(change.error, 'newPassword')}
        />
        <FormError error={change.error} />
        {change.isSuccess && <p role="status">{t('password.done')}</p>}
        <button type="submit" className={primaryButton} disabled={change.isPending}>
          {t('password.submit')}
        </button>
      </form>
    </div>
  )
}
