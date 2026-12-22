import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { api } from '../api/client'
import type { AppointmentResponse, ClientResponse, MoveRequest, StaffResponse, WaitlistEntryResponse } from '../api/schema'
import { canBook } from '../auth'
import { dangerButton, Dialog, FormError, primaryButton, secondaryButton } from '../components/ui'
import { dayOf, formatLongDay, formatTime, today } from '../time'
import { useWaitlist, waitingForTreatment } from '../waitlist/data'
import { WaitlistBooking } from '../waitlist/WaitlistBooking'
import { ClientNotice, PhoneLink } from './ClientNotice'
import { useAppointmentChange, useAttention } from './data'
import { BookingError, SameDayApprovalForm } from './SameDayApproval'
import { Reminders } from './Reminders'
import { SlotPicker } from './SlotPicker'
import { StatusLabel } from './StatusLabel'

type Action = 'confirm' | 'check-in' | 'complete' | 'no-show' | 'cancel'

export function AppointmentDialog(props: {
  appointment: AppointmentResponse
  me: StaffResponse
  /** Left out where the client's page is already open. */
  linkToClient?: boolean
  onClose: () => void
}) {
  const { appointment, me, linkToClient = true, onClose } = props
  const { t } = useTranslation()
  const [step, setStep] = useState<'details' | 'move' | 'cancel' | 'offer' | 'notice'>('details')
  // What the last change here gave, because the lists around this dialog are read again only later.
  const [changed, setChanged] = useState<AppointmentResponse>()
  const waiting = waitingForTreatment(appointment, useWaitlist(me).data ?? [])
  const impossible = useAttention(me).impossible.some(({ id }) => id === appointment.id)
  const change = useAppointmentChange(({ action, byClient }: { action: Action; byClient?: boolean }) =>
    api.post<AppointmentResponse>(
      `/api/appointments/${appointment.id}/${action}`,
      byClient === undefined ? undefined : { byClient },
    ),
  )
  const client = useQuery({
    queryKey: ['client', appointment.clientId],
    queryFn: () => api.get<ClientResponse>(`/api/clients/${appointment.clientId}`),
    enabled: canBook(me),
  })
  const see = useAppointmentChange(() => api.post<AppointmentResponse>(`/api/appointments/${appointment.id}/seen`))
  /** A slot that has become free goes to the waitlist, unless nobody waits for it. */
  function offerOrClose() {
    if (Date.parse(appointment.startsAt) > Date.now() && waiting.length > 0) setStep('offer')
    else onClose()
  }
  const run = (action: Action, byClient?: boolean) =>
    change.mutate(
      { action, byClient },
      {
        onSuccess: (done) => {
          if (done.informClient) {
            setChanged(done)
            setStep('notice')
          } else if (action === 'cancel') offerOrClose()
          else onClose()
        },
      },
    )

  if (step === 'offer') return <OfferSlot appointment={appointment} waiting={waiting} onClose={onClose} />

  if (step === 'move') {
    return (
      <Dialog title={t('appointment.moveTitle')} onClose={onClose}>
        <Move
          appointment={changed ?? appointment}
          onBack={() => setStep('details')}
          onMoved={(moved) => {
            if (!moved.informClient) return onClose()
            setChanged(moved)
            setStep('notice')
          }}
        />
      </Dialog>
    )
  }

  if (step === 'notice') {
    return (
      <Dialog title={t('notice.title')} onClose={onClose}>
        <ClientNotice appointment={changed ?? appointment} onOtherTime={() => setStep('move')} onDone={onClose} />
      </Dialog>
    )
  }

  const { status } = appointment
  const booker = canBook(me)
  // The day of the visit has come: only now can the client arrive or fail to.
  const dayHasCome = dayOf(appointment.startsAt) <= today()
  const day = dayOf(appointment.startsAt)
  const facts = [
    [t('appointment.when'), `${formatLongDay(day)}, ${formatTime(appointment.startsAt)}–${formatTime(appointment.endsAt)}`],
    [t('booking.treatment'), appointment.treatmentName],
    [t('appointment.staff'), appointment.staffName],
    [t('appointment.room'), appointment.roomName],
    ...(appointment.deviceName ? [[t('appointment.device'), appointment.deviceName]] : []),
    [t('appointment.source'), t(`sources.${appointment.source}`)],
  ]
  const button = (action: Action, label: string, style: string, byClient?: boolean) => (
    <button type="button" className={style} disabled={change.isPending} onClick={() => run(action, byClient)}>
      {t(label)}
    </button>
  )

  return (
    <Dialog title={appointment.clientName} onClose={onClose}>
      <div className="space-y-5">
        <StatusLabel status={status} />
        {booker && impossible && (
          <div className="space-y-3 rounded-lg border border-amber-600 bg-amber-100 p-3 text-amber-950">
            <p className="font-medium">{t('appointment.impossible')}</p>
            <button type="button" className={primaryButton} onClick={() => setStep('notice')}>
              {t('appointment.offerTime')}
            </button>
          </div>
        )}
        {booker && appointment.informClient && (
          <div className="space-y-3 rounded-lg border border-amber-600 bg-amber-100 p-3 text-amber-950">
            <p className="font-medium">{t('appointment.notInformed')}</p>
            <button type="button" className={primaryButton} onClick={() => setStep('notice')}>
              {t('notice.title')}
            </button>
          </div>
        )}
        {booker && appointment.unseen && (status === 'CONFIRMED' || appointment.clientAction === 'CANCELLED') && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-amber-600 bg-amber-100 p-3 text-amber-950">
            <span className="font-medium">{t(`appointment.clientHint.${appointment.clientAction ?? 'BOOKED'}`)}</span>
            <button type="button" className={secondaryButton} disabled={see.isPending} onClick={() =>
                see.mutate(undefined, { onSuccess: () => status === 'CANCELLED' && offerOrClose() })
              }>
              {t('appointment.seen')}
            </button>
          </div>
        )}
        <dl className="grid grid-cols-[auto_1fr] gap-x-6 gap-y-2">
          {facts.map(([label, value]) => (
            <div key={label} className="contents">
              <dt className="text-muted">{label}</dt>
              <dd>{value}</dd>
            </div>
          ))}
          {booker && client.data && (
            <div className="contents">
              <dt className="text-muted">{t('clients.phone')}</dt>
              <dd>{client.data.phone ? <PhoneLink phone={client.data.phone} /> : t('notice.noPhone')}</dd>
            </div>
          )}
          {booker && ['HELD', 'CONFIRMED', 'CHECKED_IN'].includes(status) && (
            <div className="contents">
              <dt className="text-muted">{t('reminders.title')}</dt>
              <dd>
                <Reminders appointmentId={appointment.id} />
              </dd>
            </div>
          )}
        </dl>
        {booker && linkToClient && (
          <Link
            to={`/clients/${appointment.clientId}`}
            className="inline-flex min-h-11 items-center font-semibold text-primary underline-offset-4 hover:underline"
          >
            {t('appointment.openClient')}
          </Link>
        )}
        <FormError error={change.error ?? see.error} />
        {step === 'cancel' ? (
          <div className="space-y-3">
            <p className="font-medium">
              {t(status === 'CONFIRMED' ? 'appointment.whoCancels' : 'appointment.cancelQuestion')}
            </p>
            <div className="flex flex-wrap gap-3">
              {status === 'CONFIRMED' ? (
                <>
                  {button('cancel', 'appointment.clientCancels', dangerButton, true)}
                  {button('cancel', 'appointment.clinicCancels', dangerButton, false)}
                </>
              ) : (
                button('cancel', 'appointment.cancelYes', dangerButton, true)
              )}
              <button type="button" className={secondaryButton} onClick={() => setStep('details')}>
                {t('appointment.cancelNo')}
              </button>
            </div>
          </div>
        ) : (
          <div className="flex flex-wrap gap-3">
            {booker && status === 'HELD' && button('confirm', 'appointment.confirm', primaryButton)}
            {booker && status === 'CONFIRMED' && dayHasCome && button('check-in', 'appointment.checkIn', primaryButton)}
            {status === 'CHECKED_IN' && button('complete', 'appointment.complete', primaryButton)}
            {booker && (status === 'HELD' || status === 'CONFIRMED') && (
              <button type="button" className={secondaryButton} onClick={() => setStep('move')}>
                {t('appointment.move')}
              </button>
            )}
            {booker && status === 'CONFIRMED' && dayHasCome && button('no-show', 'appointment.noShow', secondaryButton)}
            {booker && ['HELD', 'CONFIRMED', 'CHECKED_IN'].includes(status) && (
              <button type="button" className={dangerButton} onClick={() => setStep('cancel')}>
                {t('appointment.cancel')}
              </button>
            )}
          </div>
        )}
        {me.roles.includes('DOCTOR') && day >= today() && (
          <SameDayApprovalForm clientId={appointment.clientId} day={day} />
        )}
      </div>
    </Dialog>
  )
}

/** After a cancellation: the people on the waitlist who could take the slot. */
function OfferSlot(props: { appointment: AppointmentResponse; waiting: WaitlistEntryResponse[]; onClose: () => void }) {
  const { appointment, onClose } = props
  const { t } = useTranslation()
  const [entry, setEntry] = useState<WaitlistEntryResponse>()
  const day = dayOf(appointment.startsAt)

  if (entry) {
    return <WaitlistBooking entry={entry} day={day} treatmentId={appointment.treatmentId} onClose={onClose} />
  }
  return (
    <Dialog title={t('waitlist.offerTitle')} onClose={onClose}>
      <div className="space-y-5">
        <p>
          {t('waitlist.offerHint', {
            treatment: appointment.treatmentName,
            when: `${formatLongDay(day)}, ${formatTime(appointment.startsAt)}`,
          })}
        </p>
        <ul className="divide-y divide-blush rounded-xl border border-blush">
          {props.waiting.map((person) => (
            <li key={person.id} className="flex flex-wrap items-center justify-between gap-3 px-4 py-2">
              <span className="min-w-0 flex-1 basis-48 break-words">
                <span className="font-semibold">
                  {person.firstName} {person.lastName}
                </span>
                , {person.phone}
                <br />
                <span className="text-muted">{person.interest}</span>
              </span>
              <button type="button" className={primaryButton} onClick={() => setEntry(person)}>
                {t('waitlist.book')}
              </button>
            </li>
          ))}
        </ul>
      </div>
    </Dialog>
  )
}

function Move(props: {
  appointment: AppointmentResponse
  onBack: () => void
  onMoved: (moved: AppointmentResponse) => void
}) {
  const { appointment } = props
  const { t } = useTranslation()
  // Taken once, when the form opens: a background refresh must not hide that someone else changed it meanwhile.
  const [version] = useState(appointment.version)
  const [day, setDay] = useState(() => {
    const current = dayOf(appointment.startsAt)
    return current < today() ? today() : current
  })
  const move = useAppointmentChange((body: MoveRequest) =>
    api.put<AppointmentResponse>(`/api/appointments/${appointment.id}/slot`, body),
  )

  return (
    <div className="space-y-5">
      <p>
        <span className="font-semibold">{appointment.clientName}</span>, {appointment.treatmentName}
      </p>
      <BookingError
        key={move.submittedAt}
        error={move.error}
        clientId={appointment.clientId}
        treatmentId={appointment.treatmentId}
        day={day}
      />
      <SlotPicker
        treatmentId={appointment.treatmentId}
        movingAppointmentId={appointment.id}
        day={day}
        onDay={(changed) => {
          move.reset()
          setDay(changed)
        }}
        staffId={appointment.staffId}
        disabled={move.isPending}
        onPick={(slot) =>
          move.mutate({ staffId: slot.staffId, startsAt: slot.startsAt, version }, { onSuccess: props.onMoved })
        }
      />
      <button type="button" className={secondaryButton} onClick={props.onBack}>
        {t('common.back')}
      </button>
    </div>
  )
}
