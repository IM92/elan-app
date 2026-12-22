import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { publicApi } from '../api/client'
import type { FreeSlot, TreatmentInfo, WebsiteBooked, WebsiteBookingRequest, WebsiteCodeRequest, WebsiteCodeSent } from '../api/schema'
import { fieldError } from '../components/ui'
import t from '../locales/home.json'
import { addDays, dayOf, formatLongDay, formatShortDay, formatTime, today } from '../time'
import { linkButton, note, outlineButton, pickButton, Problem, TextInput, TreatmentSelect, wineButton } from './parts'
import { firstVisitFor, slotsByDay } from './slots'
import { countStep } from './visits'

const DAYS_AHEAD = 14
const DAYS_AT_FIRST = 4
/** What the page's fixed header covers. */
const HEADER_PX = 80

interface Props {
  treatments: TreatmentInfo[]
  chosen: TreatmentInfo
  onChoose: (id: number) => void
  onChat: () => void
}

/** Kept while the visitor changes the slot, so that nobody types it twice or needs a second code. */
interface Contact {
  firstName: string
  lastName: string
  phone: string
  reminder: boolean
  code: string
  /** Set once a code has been sent to the phone above. */
  sent?: WebsiteCodeSent
}

const NOBODY: Contact = { firstName: '', lastName: '', phone: '', reminder: false, code: '' }

/** Shown once the clinic is open: free slots from the clinic's calendar, confirmed at once. */
export function BookingForm({ treatments, chosen, onChoose, onChat }: Props) {
  const [returning, setReturning] = useState(false)
  const [picked, setPicked] = useState<{ treatment: TreatmentInfo; slot: FreeSlot }>()
  const [booked, setBooked] = useState<WebsiteBooked>()
  const [contact, setContact] = useState(NOBODY)
  const visit = firstVisitFor(chosen, treatments)

  // On a phone the next step is much shorter than the list of times, so it would end up above the screen.
  const step = booked ? 'done' : picked ? 'details' : 'slots'
  const shownStep = useRef(step)
  useEffect(() => {
    if (shownStep.current === step) return
    shownStep.current = step
    const box = document.getElementById('zakazi')
    if (box && box.getBoundingClientRect().top < HEADER_PX) box.scrollIntoView({ block: 'start' })
  }, [step])

  function backToSlots() {
    setPicked(undefined)
    setBooked(undefined)
  }

  if (booked) {
    return (
      <div role="status" className="space-y-4">
        <h3 className="font-home text-[30px] leading-tight">{t.booking.doneTitle}</h3>
        <Summary name={booked.treatmentName} staffName={booked.staffName} startsAt={booked.startsAt} />
        <p>{t.booking.done}</p>
        <button type="button" className={`${outlineButton} w-full`} onClick={backToSlots}>
          {t.booking.another}
        </button>
      </div>
    )
  }
  // Choosing another treatment further down the page leaves the details form.
  if (picked && picked.treatment.id === visit?.id) {
    return (
      <Details
        treatment={picked.treatment}
        slot={picked.slot}
        contact={contact}
        onContact={setContact}
        onBack={backToSlots}
        onBooked={(done) => {
          setBooked(done)
          // The code is used up.
          setContact({ ...contact, code: '', sent: undefined })
        }}
      />
    )
  }
  return (
    <div className="space-y-4">
      <h3 className="font-home text-[30px] leading-tight">{t.booking.title}</h3>
      <TreatmentSelect label={t.booking.treatment} treatments={treatments} value={chosen.id} onChange={onChoose} />
      <div role="group" aria-label={t.booking.visited}>
        <p className="mb-1.5 font-semibold">{t.booking.visited}</p>
        <div className="grid grid-cols-2 gap-2">
          <button type="button" className={pickButton} aria-pressed={!returning} onClick={() => setReturning(false)}>
            {t.booking.first}
          </button>
          <button type="button" className={pickButton} aria-pressed={returning} onClick={() => setReturning(true)}>
            {t.booking.returning}
          </button>
        </div>
      </div>
      {returning || !visit ? (
        <>
          <p className={note}>{t.booking.returningNote}</p>
          <button type="button" className={`${wineButton} w-full`} onClick={onChat}>
            {t.intro.question}
          </button>
        </>
      ) : (
        <>
          {visit !== chosen && <p className={`${note} text-base`}>{t.booking.consultFirst}</p>}
          <SlotChoice key={visit.id} treatment={visit} onPick={(slot) => setPicked({ treatment: visit, slot })} />
        </>
      )}
    </div>
  )
}

function SlotChoice({ treatment, onPick }: { treatment: TreatmentInfo; onPick: (slot: FreeSlot) => void }) {
  const [day, setDay] = useState<string>()
  const [allDays, setAllDays] = useState(false)
  const from = today()
  const slots = useQuery({
    queryKey: ['website', 'slots', treatment.id, from],
    queryFn: () =>
      publicApi.get<FreeSlot[]>(
        `/api/public/website/slots?treatmentId=${treatment.id}&from=${from}&to=${addDays(from, DAYS_AHEAD - 1)}`,
      ),
  })

  if (slots.isPending) return <p role="status">{t.loading}</p>
  if (slots.isError) {
    return (
      <>
        <Problem error={slots.error} />
        <button type="button" className={outlineButton} onClick={() => void slots.refetch()}>
          {t.retry}
        </button>
      </>
    )
  }
  const days = slotsByDay(slots.data)
  const shown = days.find((each) => each.day === day) ?? days[0]
  if (!shown) return <p className={note}>{t.booking.none}</p>
  return (
    <>
      <div role="group" aria-label={t.booking.day}>
        <p className="mb-1.5 font-semibold">{t.booking.day}</p>
        <div className="grid grid-cols-4 gap-2">
          {(allDays ? days : days.slice(0, DAYS_AT_FIRST)).map((each) => (
            <button
              key={each.day}
              type="button"
              className={`${pickButton} min-h-14 text-[15px] leading-tight`}
              aria-pressed={each.day === shown.day}
              onClick={() => setDay(each.day)}
            >
              {formatShortDay(each.day)}
            </button>
          ))}
        </div>
        {!allDays && days.length > DAYS_AT_FIRST && (
          <button type="button" className={linkButton} onClick={() => setAllDays(true)}>
            {t.booking.moreDays}
          </button>
        )}
      </div>
      <div role="group" aria-label={t.booking.time}>
        <p className="mb-1.5 font-semibold">{t.booking.time}</p>
        <div className="grid max-h-60 grid-cols-3 gap-2 overflow-y-auto">
          {shown.slots.map((slot) => (
            <button
              key={slot.startsAt}
              type="button"
              className="min-h-12 rounded-full border-[1.5px] border-wine bg-white font-semibold text-wine hover:bg-wine hover:text-white"
              onClick={() => onPick(slot)}
            >
              {formatTime(slot.startsAt)}
            </button>
          ))}
        </div>
      </div>
    </>
  )
}

/** Name and phone first, then the code sent to that phone. */
function Details(props: {
  treatment: TreatmentInfo
  slot: FreeSlot
  contact: Contact
  onContact: (contact: Contact) => void
  onBack: () => void
  onBooked: (booked: WebsiteBooked) => void
}) {
  const { treatment, slot, contact, onContact } = props
  const queryClient = useQueryClient()
  const choice = { treatmentId: treatment.id, staffId: slot.staffId, startsAt: slot.startsAt, language: 'sr' as const }
  // Taken or booked, the slot is no longer free.
  const refreshSlots = () => queryClient.invalidateQueries({ queryKey: ['website', 'slots'] })
  const send = useMutation({
    mutationFn: (body: WebsiteCodeRequest) => publicApi.post<WebsiteCodeSent>('/api/public/website/codes', body),
    onSuccess: (sent) => onContact({ ...contact, code: '', sent }),
    onError: refreshSlots,
  })
  const book = useMutation({
    mutationFn: (body: WebsiteBookingRequest) => publicApi.post<WebsiteBooked>('/api/public/website/bookings', body),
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
      <Summary name={treatment.name} staffName={slot.staffName} startsAt={slot.startsAt} />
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

function Summary({ name, staffName, startsAt }: { name: string; staffName: string; startsAt: string }) {
  return (
    <p className={note}>
      <strong>{name}</strong>
      <br />
      {formatLongDay(dayOf(startsAt))} {t.booking.at} {formatTime(startsAt)}
      <br />
      {staffName}
    </p>
  )
}
