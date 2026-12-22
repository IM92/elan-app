import { useId, type ComponentProps, type ReactNode } from 'react'
import type { TreatmentInfo } from '../api/schema'
import { treatmentName, useHome } from './language'

export const container = 'mx-auto max-w-[1180px]'
export const gutter = 'px-5 md:px-12'
/** On burgundy, the usual dark focus ring would not be seen. */
export const onDark = '[&_:focus-visible]:outline-white'

const BUTTON = 'inline-flex min-h-13 items-center justify-center rounded-full border-[1.5px] px-7 font-semibold disabled:opacity-60'

export const wineButton = `${BUTTON} border-wine bg-wine text-white hover:border-black hover:bg-black`
/** These two stand on burgundy. */
export const whiteButton = `${BUTTON} border-white bg-white text-wine hover:text-black`
export const ghostButton = `${BUTTON} border-white text-white hover:bg-white hover:text-wine`
export const outlineButton = `${BUTTON} border-black bg-white text-black hover:bg-black hover:text-white`
export const linkButton = 'min-h-12 px-1.5 font-semibold text-wine underline underline-offset-4 hover:text-black'
export const pickButton =
  'min-h-12 rounded-3xl border-[1.5px] border-black bg-white px-1 text-black hover:border-wine hover:text-wine aria-pressed:border-wine aria-pressed:bg-wine aria-pressed:text-white'
/** Something to notice inside a form, such as the chosen slot. */
export const note = 'rounded-3xl border-[1.5px] border-black px-5 py-3.5'

const inputClass = 'min-h-13 w-full rounded-full border-[1.5px] border-black bg-white px-5 aria-invalid:border-danger'

export function SectionTitle({ children }: { children: ReactNode }) {
  return <h2 className="max-w-[16em] font-home text-[clamp(34px,4.4vw,54px)] leading-[1.08] text-balance">{children}</h2>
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
  treatments: TreatmentInfo[]
  value: number
  onChange: (id: number) => void
}) {
  const { language } = useHome()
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
            {treatmentName(treatment, language)}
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
