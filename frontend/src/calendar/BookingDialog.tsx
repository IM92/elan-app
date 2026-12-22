import { useEffect, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { AppointmentResponse, ClientResponse, HoldRequest } from '../api/schema'
import { useTreatments } from '../catalog'
import { ClientForm } from '../clients/ClientForm'
import { ClientSearch, ClientSummary, clientRowClass } from '../clients/ClientSearch'
import { Dialog, FormError, primaryButton, secondaryButton, Select } from '../components/ui'
import { dayOf, formatLongDay, formatTime } from '../time'
import { useAppointmentChange } from './data'
import { BookingError } from './SameDayApproval'
import { SlotPicker } from './SlotPicker'

const SOURCES: HoldRequest['source'][] = ['PHONE', 'RECEPTION', 'INSTAGRAM', 'WHATSAPP', 'SMS', 'WEB']

interface Choice {
  treatmentId?: number
  source: HoldRequest['source']
  day: string
}

/** Client, then treatment and slot, then ten minutes to confirm. */
export function BookingDialog(props: {
  day: string
  staffId?: number
  /** What is already known, for example about somebody from the waitlist. */
  client?: ClientResponse
  treatmentId?: number
  source?: HoldRequest['source']
  /** Called instead of `onClose` once the appointment is confirmed. */
  onBooked?: () => void
  onClose: () => void
}) {
  const { t } = useTranslation()
  const [client, setClient] = useState(props.client)
  const [held, setHeld] = useState<AppointmentResponse>()
  // Kept here, so that after letting a slot go the next one is a single tap away.
  const [choice, setChoice] = useState<Choice>({
    treatmentId: props.treatmentId,
    source: props.source ?? 'PHONE',
    day: props.day,
  })

  return (
    <Dialog title={held ? t('booking.held') : t('booking.title')} onClose={props.onClose}>
      {!client ? (
        <PickClient onPick={setClient} />
      ) : !held ? (
        <PickSlot
          client={client}
          choice={choice}
          onChoice={setChoice}
          staffId={props.staffId}
          onChangeClient={props.client ? undefined : () => setClient(undefined)}
          onHeld={setHeld}
        />
      ) : (
        <ConfirmHold
          appointment={held}
          onAgain={() => setHeld(undefined)}
          onConfirmed={props.onBooked ?? props.onClose}
        />
      )}
    </Dialog>
  )
}

export function PickClient({ onPick }: { onPick: (client: ClientResponse) => void }) {
  const { t } = useTranslation()
  const [adding, setAdding] = useState(false)

  if (adding) {
    return (
      <ClientForm
        onSaved={onPick}
        actions={
          <button type="button" className={secondaryButton} onClick={() => setAdding(false)}>
            {t('common.back')}
          </button>
        }
      />
    )
  }
  return (
    <div className="space-y-5">
      <ClientSearch>
        {(client) => (
          <button type="button" className={clientRowClass} onClick={() => onPick(client)}>
            <ClientSummary client={client} />
          </button>
        )}
      </ClientSearch>
      <button type="button" className={secondaryButton} onClick={() => setAdding(true)}>
        {t('booking.newClient')}
      </button>
    </div>
  )
}

function PickSlot(props: {
  client: ClientResponse
  choice: Choice
  onChoice: (choice: Choice) => void
  staffId?: number
  onChangeClient?: () => void
  onHeld: (appointment: AppointmentResponse) => void
}) {
  const { client, choice, onChoice } = props
  const { treatmentId, source, day } = choice
  const { t } = useTranslation()
  const treatments = useTreatments()
  const hold = useAppointmentChange((body: HoldRequest) => api.post<AppointmentResponse>('/api/appointments', body))

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p>
          <span className="text-muted">{t('booking.client')}: </span>
          <span className="font-semibold">
            {client.firstName} {client.lastName}
          </span>
        </p>
        {props.onChangeClient && (
          <button type="button" className={secondaryButton} onClick={props.onChangeClient}>
            {t('booking.changeClient')}
          </button>
        )}
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        <Select
          label={t('booking.treatment')}
          value={treatmentId ?? ''}
          onChange={(event) => {
            hold.reset()
            onChoice({ ...choice, treatmentId: event.target.value ? Number(event.target.value) : undefined })
          }}
        >
          <option value="">{t('common.choose')}</option>
          {treatments.data
            ?.filter((treatment) => treatment.active)
            .map((treatment) => (
              <option key={treatment.id} value={treatment.id}>
                {treatment.name} ({t('settings.minutes', { count: treatment.durationMin })})
              </option>
            ))}
        </Select>
        <Select
          label={t('booking.source')}
          value={source}
          onChange={(event) => onChoice({ ...choice, source: event.target.value as HoldRequest['source'] })}
        >
          {SOURCES.map((option) => (
            <option key={option} value={option}>
              {t(`sources.${option}`)}
            </option>
          ))}
        </Select>
      </div>
      <FormError error={treatments.error} />
      {treatmentId && (
        <>
          <BookingError
            key={hold.submittedAt}
            error={hold.error}
            clientId={client.id}
            treatmentId={treatmentId}
            day={day}
          />
          <SlotPicker
            key={treatmentId}
            treatmentId={treatmentId}
            day={day}
            onDay={(changed) => {
              hold.reset()
              onChoice({ ...choice, day: changed })
            }}
            staffId={props.staffId}
            disabled={hold.isPending}
            onPick={(slot) =>
              hold.mutate(
                { clientId: client.id, treatmentId, staffId: slot.staffId, startsAt: slot.startsAt, source },
                { onSuccess: props.onHeld },
              )
            }
          />
        </>
      )}
    </div>
  )
}

function ConfirmHold(props: { appointment: AppointmentResponse; onAgain: () => void; onConfirmed: () => void }) {
  const { appointment } = props
  const { t } = useTranslation()
  const secondsLeft = useSecondsUntil(appointment.expiresAt)
  const confirm = useAppointmentChange(() => api.post<AppointmentResponse>(`/api/appointments/${appointment.id}/confirm`))
  const release = useAppointmentChange(() => api.post<AppointmentResponse>(`/api/appointments/${appointment.id}/cancel`))
  const expired = secondsLeft === 0 && !confirm.isSuccess

  return (
    <div className="space-y-5">
      <p className="text-lg">
        <span className="font-semibold">{appointment.clientName}</span>, {appointment.treatmentName}
        <br />
        {formatLongDay(dayOf(appointment.startsAt))}, {formatTime(appointment.startsAt)}–{formatTime(appointment.endsAt)}
        <br />
        {appointment.staffName}, {appointment.roomName}
        {appointment.deviceName && `, ${appointment.deviceName}`}
      </p>
      {expired ? (
        <p role="alert" className="font-medium text-danger">
          {t('booking.heldExpired')}
        </p>
      ) : (
        <p className="rounded-lg border border-amber-600 bg-amber-100 p-3 font-medium text-amber-950">
          {t('booking.heldFor', {
            time: `${Math.floor(secondsLeft / 60)}:${String(secondsLeft % 60).padStart(2, '0')}`,
          })}
        </p>
      )}
      <FormError error={confirm.error ?? release.error} />
      <div className="flex flex-wrap gap-3">
        {expired ? (
          <button type="button" className={primaryButton} onClick={props.onAgain}>
            {t('booking.again')}
          </button>
        ) : (
          <>
            <button
              type="button"
              className={primaryButton}
              disabled={confirm.isPending || release.isPending}
              onClick={() => confirm.mutate(undefined, { onSuccess: props.onConfirmed })}
            >
              {t('booking.confirm')}
            </button>
            <button
              type="button"
              className={secondaryButton}
              disabled={confirm.isPending || release.isPending}
              onClick={() => release.mutate(undefined, { onSuccess: props.onAgain })}
            >
              {t('booking.release')}
            </button>
          </>
        )}
      </div>
    </div>
  )
}

function useSecondsUntil(instant: string | null): number {
  const left = () => Math.max(0, Math.ceil((Date.parse(instant ?? '') - Date.now()) / 1000)) || 0
  const [seconds, setSeconds] = useState(left)
  useEffect(() => {
    const timer = setInterval(() => setSeconds(left()), 1000)
    return () => clearInterval(timer)
  })
  return seconds
}
