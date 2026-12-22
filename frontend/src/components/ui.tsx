import { useEffect, useId, useRef, type ComponentProps, type ReactNode } from 'react'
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

export const dangerButton = `${BUTTON} border border-danger/50 bg-white text-danger hover:bg-danger/5`

interface TextAreaProps extends ComponentProps<'textarea'> {
  label: string
  hint?: string
  error?: string
}

export function TextArea({ label, hint, error, ...textarea }: TextAreaProps) {
  const id = useId()
  return (
    <div>
      <label htmlFor={id} className="mb-1 block font-medium">
        {label}
      </label>
      <textarea
        id={id}
        rows={3}
        aria-invalid={error ? true : undefined}
        aria-describedby={error || hint ? `${id}-note` : undefined}
        className="w-full rounded-lg border border-muted/60 bg-white px-3 py-2 aria-invalid:border-danger"
        {...textarea}
      />
      <Note id={`${id}-note`} hint={hint} error={error} />
    </div>
  )
}

/** Something that needs attention but is not urgent. The text says what, so colour is never the only sign. */
export function AttentionLabel({ children }: { children: ReactNode }) {
  return (
    <span className="inline-block rounded-md border border-amber-600 bg-amber-100 px-2 py-0.5 text-sm font-semibold text-amber-950">
      {children}
    </span>
  )
}

interface SelectProps extends ComponentProps<'select'> {
  label: string
  hint?: string
  error?: string
}

export function Select({ label, hint, error, children, ...select }: SelectProps) {
  const id = useId()
  return (
    <div>
      <label htmlFor={id} className="mb-1 block font-medium">
        {label}
      </label>
      <select
        id={id}
        aria-invalid={error ? true : undefined}
        aria-describedby={error || hint ? `${id}-note` : undefined}
        className="min-h-11 w-full rounded-lg border border-muted/60 bg-white px-3 aria-invalid:border-danger"
        {...select}
      >
        {children}
      </select>
      <Note id={`${id}-note`} hint={hint} error={error} />
    </div>
  )
}

export function Checkbox(props: { label: string; checked: boolean; onChange: (checked: boolean) => void }) {
  return (
    <label className="flex min-h-11 cursor-pointer items-center gap-3">
      <input
        type="checkbox"
        className="size-5 accent-primary"
        checked={props.checked}
        onChange={(event) => props.onChange(event.target.checked)}
      />
      {props.label}
    </label>
  )
}

/** A few choices of which exactly one is on, such as day or week. */
export function Choice<T extends string>(props: {
  label: string
  options: { value: T; label: string }[]
  value: T
  onChange: (value: T) => void
}) {
  return (
    <div role="group" aria-label={props.label} className="inline-flex flex-wrap rounded-lg border border-muted/40 bg-white p-0.5">
      {props.options.map((option) => (
        <button
          key={option.value}
          type="button"
          aria-pressed={option.value === props.value}
          className="min-h-11 rounded-md px-4 font-medium text-primary hover:bg-blush aria-pressed:bg-primary aria-pressed:text-white"
          onClick={() => props.onChange(option.value)}
        >
          {option.label}
        </button>
      ))}
    </div>
  )
}

/** Open for as long as it is rendered. The browser keeps the focus inside and closes it on Escape. */
export function Dialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const { t } = useTranslation()
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()

  useEffect(() => {
    const dialog = ref.current
    if (dialog && !dialog.open) dialog.showModal()
    return () => dialog?.close()
  }, [])

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault()
        onClose()
      }}
      className="m-auto max-h-[calc(100dvh-2rem)] w-[calc(100vw-2rem)] max-w-xl overflow-y-auto rounded-2xl bg-white p-6 text-text backdrop:bg-text/50"
    >
      <div className="mb-5 flex items-start justify-between gap-4">
        <h2 id={titleId} className="font-display text-3xl font-semibold">
          {title}
        </h2>
        <button type="button" className={secondaryButton} onClick={onClose}>
          {t('common.close')}
        </button>
      </div>
      {children}
    </dialog>
  )
}
