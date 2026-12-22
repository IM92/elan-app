import { useId, type ComponentProps, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../api/client'

export function PageTitle({ children }: { children: ReactNode }) {
  return <h1 className="font-display text-4xl font-semibold">{children}</h1>
}

const BUTTON = 'inline-flex min-h-11 items-center justify-center rounded-lg px-5 font-semibold disabled:opacity-60'

export const primaryButton = `${BUTTON} bg-primary text-white hover:bg-burgundy`
export const secondaryButton = `${BUTTON} border border-muted/40 bg-white text-primary hover:bg-blush`

interface FieldProps extends ComponentProps<'input'> {
  label: string
  hint?: string
  error?: string
}

export function Field({ label, hint, error, ...input }: FieldProps) {
  const id = useId()
  return (
    <div>
      <label htmlFor={id} className="mb-1 block font-medium">
        {label}
      </label>
      <input
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={error || hint ? `${id}-note` : undefined}
        className="min-h-11 w-full rounded-lg border border-muted/60 bg-white px-3 aria-invalid:border-danger"
        {...input}
      />
      <Note id={`${id}-note`} hint={hint} error={error} />
    </div>
  )
}

export function Note({ id, hint, error }: { id?: string; hint?: string; error?: string }) {
  if (error) return <p id={id} className="mt-1 text-sm font-medium text-danger">{error}</p>
  if (hint) return <p id={id} className="mt-1 text-sm text-muted">{hint}</p>
  return null
}

/** The general message of a failed save. Field messages appear next to their fields. */
export function FormError({ error }: { error: Error | null }) {
  if (!error) return null
  return (
    <p role="alert" className="rounded-lg border border-danger/40 bg-white p-3 font-medium text-danger">
      {error.message}
    </p>
  )
}

export function fieldError(error: Error | null, field: string): string | undefined {
  return error instanceof ApiError ? error.forField(field) : undefined
}

export function Loading() {
  const { t } = useTranslation()
  return <p className="p-6 text-muted">{t('app.loading')}</p>
}

export function LoadError({ error, retry }: { error: Error; retry: () => void }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-4 p-6">
      <FormError error={error} />
      <button type="button" className={secondaryButton} onClick={retry}>
        {t('common.retry')}
      </button>
    </div>
  )
}
