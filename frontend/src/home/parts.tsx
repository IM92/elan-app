import { useId, type ComponentProps, type ReactNode } from 'react'

const BUTTON = 'inline-flex min-h-12 items-center justify-center px-5 font-semibold disabled:opacity-60'

export const wineButton = `${BUTTON} bg-wine text-white hover:bg-wine-dark`
export const outlineButton = `${BUTTON} border border-wine bg-white text-wine hover:bg-sand`
export const linkButton = 'min-h-12 px-1.5 font-semibold text-wine underline'
export const pickButton =
  'min-h-12 border border-ink-line bg-white px-1 text-ink hover:bg-sand aria-pressed:border-wine aria-pressed:bg-wine aria-pressed:text-white'

const inputClass = 'min-h-12 w-full border border-ink-line bg-white px-3 aria-invalid:border-danger'

export function SectionTitle({ children, light }: { children: ReactNode; light?: boolean }) {
  return (
    <h2 className={`font-home text-[44px] leading-[1.1] ${light ? 'text-cream' : 'text-wine-dark'}`}>
      {children}
      <span aria-hidden className={`mt-3.5 block h-0.5 w-9 ${light ? 'bg-cream' : 'bg-wine'}`} />
    </h2>
  )
}

export function TextInput({ label, error, ...input }: ComponentProps<'input'> & { label: string; error?: string }) {
  const id = useId()
  return (
    <div className="min-w-0">
      <label htmlFor={id} className="mb-1.5 block font-semibold">
        {label}
      </label>
      <input
        id={id}
        className={inputClass}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${id}-error` : undefined}
        {...input}
      />
      {error && (
        <p id={`${id}-error`} className="mt-1 text-base font-medium text-danger">
          {error}
        </p>
      )}
    </div>
  )
}

export function TreatmentSelect(props: {
  label: string
  treatments: { id: number; name: string }[]
  value: number
  onChange: (id: number) => void
}) {
  const id = useId()
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block font-semibold">
        {props.label}
      </label>
      <select
        id={id}
        className={inputClass}
        value={props.value}
        onChange={(event) => props.onChange(Number(event.target.value))}
      >
        {props.treatments.map((treatment) => (
          <option key={treatment.id} value={treatment.id}>
            {treatment.name}
          </option>
        ))}
      </select>
    </div>
  )
}

/** A failed request, unless the message already stands next to a field. */
export function Problem({ error, fields = [] }: { error: Error | null; fields?: (string | undefined)[] }) {
  if (!error || fields.some(Boolean)) return null
  return (
    <p role="alert" className="font-medium text-danger">
      {error.message}
    </p>
  )
}

/** Stands in for a picture or clip the clinic has not sent yet. */
export function PictureSlot({ children, className }: { children: ReactNode; className: string }) {
  return (
    <div
      className={`home-frame-light flex items-center justify-center bg-white p-6 text-center text-base text-ink-muted ${className}`}
    >
      {children}
    </div>
  )
}
