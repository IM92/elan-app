import { useMutation } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import type { TreatmentInfo, WaitlistFormReceived, WaitlistFormRequest } from '../api/schema'
import { fieldError } from '../components/ui'
import { treatmentName, useHome } from './language'
import { note, outlineButton, Problem, TextInput, TreatmentSelect, wineButton } from './parts'
import { countStep } from './visits'

/** Shown until the clinic opens. The entry appears on the reception's waitlist. */
export function WaitlistForm(props: { treatments: TreatmentInfo[]; chosen: TreatmentInfo; onChoose: (id: number) => void }) {
  const { language, t, api } = useHome()
  const [person, setPerson] = useState({ firstName: '', lastName: '', phone: '', email: '' })
  const [consent, setConsent] = useState(false)
  const join = useMutation({
    mutationFn: (body: WaitlistFormRequest) => api.post<WaitlistFormReceived>('/api/public/waitlist', body),
    onSuccess: () => countStep('WAITLIST'),
  })
  const field = (name: keyof typeof person) => ({
    label: t.form[name],
    value: person[name],
    error: fieldError(join.error, name),
    onChange: (event: { target: { value: string } }) => setPerson({ ...person, [name]: event.target.value }),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    // The reception reads what the visitor is interested in, so the treatment is named in Serbian.
    join.mutate({ ...person, language, interest: props.chosen.name, contactConsent: consent })
  }

  function startAgain() {
    setPerson({ firstName: '', lastName: '', phone: '', email: '' })
    setConsent(false)
    join.reset()
  }

  if (join.isSuccess) {
    return (
      <div role="status" className="space-y-4">
        <h3 className="font-home text-[30px] leading-tight">{t.waitlist.doneTitle}</h3>
        <p className={note}>
          <strong>{treatmentName(props.chosen, language)}</strong>
          <br />
          {t.waitlist.done}
        </p>
        <button type="button" className={`${outlineButton} w-full`} onClick={startAgain}>
          {t.form.again}
        </button>
      </div>
    )
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      <h3 className="font-home text-[30px] leading-tight">{t.waitlist.title}</h3>
      <div className="grid gap-4 sm:grid-cols-2">
        <TextInput required maxLength={100} autoComplete="given-name" {...field('firstName')} />
        <TextInput required maxLength={100} autoComplete="family-name" {...field('lastName')} />
      </div>
      <TextInput required type="tel" autoComplete="tel" {...field('phone')} />
      <TextInput type="email" autoComplete="email" {...field('email')} />
      <TreatmentSelect
        label={t.waitlist.interest}
        treatments={props.treatments}
        value={props.chosen.id}
        onChange={props.onChoose}
      />
      <label className="flex min-h-11 cursor-pointer items-start gap-3 text-base">
        <input
          type="checkbox"
          required
          className="size-6 shrink-0 accent-wine"
          checked={consent}
          onChange={(event) => setConsent(event.target.checked)}
        />
        {t.waitlist.consent}
      </label>
      <Problem error={join.error} fields={['firstName', 'lastName', 'phone', 'email'].map((name) => fieldError(join.error, name))} />
      <button type="submit" className={`${wineButton} w-full`} disabled={join.isPending}>
        {t.waitlist.submit}
      </button>
    </form>
  )
}
