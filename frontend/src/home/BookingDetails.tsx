import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { FormEvent } from 'react'
import type { FreeSlot, TreatmentInfo, WebsiteBooked, WebsiteBookingRequest, WebsiteCodeRequest, WebsiteCodeSent } from '../api/schema'
import { fieldError } from '../components/ui'
import { dayOf, formatTime } from '../time'
import { treatmentName, useHome } from './language'
import { linkButton, note, Problem, TextInput, wineButton } from './parts'
import { countStep } from './visits'

/** Kept while the visitor changes the slot, so that nobody types it twice or needs a second code. */
export interface Contact {
  firstName: string
  lastName: string
  phone: string
  reminder: boolean
  code: string
  /** Set once a code has been sent to the phone above. */
  sent?: WebsiteCodeSent
}

export const NOBODY: Contact = { firstName: '', lastName: '', phone: '', reminder: false, code: '' }

/** Name and phone first, then the code sent to that phone. */
export function BookingDetails(props: {
  treatment: TreatmentInfo
  slot: FreeSlot
  contact: Contact
  onContact: (contact: Contact) => void
  onBack: () => void
  onBooked: (booked: WebsiteBooked) => void
}) {
  const { treatment, slot, contact, onContact } = props
  const { language, t, api } = useHome()
  const queryClient = useQueryClient()
  const choice = { treatmentId: treatment.id, staffId: slot.staffId, startsAt: slot.startsAt, language }
  // Taken or booked, the slot is no longer free.
  const refreshSlots = () => queryClient.invalidateQueries({ queryKey: ['website', 'slots'] })
  const send = useMutation({
    mutationFn: (body: WebsiteCodeRequest) => api.post<WebsiteCodeSent>('/api/public/website/codes', body),
    onSuccess: (sent) => onContact({ ...contact, code: '', sent }),
    onError: refreshSlots,
  })
  const book = useMutation({
    mutationFn: (body: WebsiteBookingRequest) => api.post<WebsiteBooked>('/api/public/website/bookings', body),
    onSuccess: (booked) => {
      countStep('BOOKING')
      props.onBooked(booked)
    },
    onSettled: refreshSlots,
  })
  const { sent } = contact
  const field = (name: 'firstName' | 'lastName' | 'phone') => ({
    label: t.form[name],
    value: contact[name],
    error: fieldError(send.error, name),
    onChange: (event: { target: { value: string } }) => onContact({ ...contact, [name]: event.target.value }),
  })

  function sendCode() {
    book.reset()
    send.mutate({ ...choice, phone: contact.phone })
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (!sent) return sendCode()
    const { firstName, lastName, phone, reminder, code } = contact
    book.mutate({
      ...choice,
      firstName,
      lastName,
      phone,
      reminderConsent: reminder,
      verificationId: sent.verificationId,
      code,
    })
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      <h3 className="font-home text-[30px] leading-tight">{t.booking.chosen}</h3>
      <Summary name={treatmentName(treatment, language)} staffName={slot.staffName} startsAt={slot.startsAt} />
      {sent ? (
        <>
          <p role="status">
            {t.booking.codeSent} <strong>{contact.phone}</strong>. {t.booking.codeValid}
          </p>
          {sent.trialCode && (
            <p className={`${note} text-base`}>
              {t.booking.codeTrial} <strong>{sent.trialCode}</strong>
            </p>
          )}
          <TextInput
            key={sent.verificationId}
            required
            autoFocus
            inputMode="numeric"
            autoComplete="one-time-code"
            maxLength={6}
            label={t.booking.code}
            value={contact.code}
            error={fieldError(book.error, 'code')}
            onChange={(event) => onContact({ ...contact, code: event.target.value })}
          />
          <Problem error={book.error ?? send.error} fields={[fieldError(book.error, 'code')]} />
          <button type="submit" className={`${wineButton} w-full`} disabled={book.isPending || send.isPending}>
            {t.booking.confirm}
          </button>
          <div className="flex flex-wrap justify-center gap-x-4">
            <button type="button" className={linkButton} disabled={send.isPending} onClick={sendCode}>
              {t.booking.codeAgain}
            </button>
            <button type="button" className={linkButton} onClick={() => onContact({ ...contact, code: '', sent: undefined })}>
              {t.booking.changePhone}
            </button>
          </div>
        </>
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2">
            <TextInput required maxLength={100} autoComplete="given-name" {...field('firstName')} />
            <TextInput required maxLength={100} autoComplete="family-name" {...field('lastName')} />
          </div>
          <TextInput required type="tel" autoComplete="tel" {...field('phone')} />
          <fieldset>
            <legend className="mb-1.5 font-semibold">{t.booking.reminderTitle}</legend>
            <label className="flex min-h-11 cursor-pointer items-start gap-3">
              <input
                type="checkbox"
                className="mt-0.5 size-6 shrink-0 accent-wine"
                checked={contact.reminder}
                onChange={(event) => onContact({ ...contact, reminder: event.target.checked })}
              />
              {t.booking.reminder}
            </label>
          </fieldset>
          <Problem error={send.error} fields={[fieldError(send.error, 'phone')]} />
          <button type="submit" className={`${wineButton} w-full`} disabled={send.isPending}>
            {t.booking.sendCode}
          </button>
        </>
      )}
      <button type="button" className={`${linkButton} w-full`} onClick={props.onBack}>
        {t.booking.otherTime}
      </button>
    </form>
  )
}

export function Summary({ name, staffName, startsAt }: { name: string; staffName: string; startsAt: string }) {
  const { t, dates } = useHome()
  return (
    <p className={note}>
      <strong>{name}</strong>
      <br />
      {dates.longDay(dayOf(startsAt))} {t.booking.at} {formatTime(startsAt)}
      <br />
      {staffName}
    </p>
  )
}
