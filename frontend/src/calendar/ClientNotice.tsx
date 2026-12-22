import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { AppointmentResponse, ClientNoticeResponse, ClientResponse, SlotResponse } from '../api/schema'
import { FormError, LoadError, Loading, primaryButton, secondaryButton, TextArea } from '../components/ui'
import { dayOf, formatShortDay, formatTime } from '../time'
import { BookingDialog } from './BookingDialog'
import { useAppointmentChange } from './data'
import { BookingError } from './SameDayApproval'

/**
 * Whom to call and what to say after the clinic has cancelled or moved an appointment, or cannot keep it. Nothing
 * is sent from here: a person calls, or copies the text into a message.
 */
export function ClientNotice(props: { appointment: AppointmentResponse; onOtherTime?: () => void; onDone: () => void }) {
  const { appointment, onDone } = props
  const { t } = useTranslation()
  // Taken once: the offered times must not change while somebody is reading them out.
  const notice = useQuery({
    queryKey: ['client-notice', appointment.id, appointment.version],
    queryFn: () => api.get<ClientNoticeResponse>(`/api/appointments/${appointment.id}/client-notice`),
    refetchOnWindowFocus: false,
    gcTime: 0,
  })
  const informed = useAppointmentChange(() =>
    api.post<AppointmentResponse>(`/api/appointments/${appointment.id}/informed`),
  )
  const accept = useAppointmentChange((slot: SlotResponse) => takeSlot(appointment, slot))
  const [booking, setBooking] = useState<ClientResponse>()
  const findClient = useMutation({
    mutationFn: () => api.get<ClientResponse>(`/api/clients/${appointment.clientId}`),
    onSuccess: setBooking,
  })
  const markInformed = () => informed.mutate(undefined, { onSuccess: onDone })
  const busy = accept.isPending || informed.isPending
  const cancelled = appointment.status === 'CANCELLED'

  if (booking) {
    return (
      <BookingDialog
        day={dayOf(appointment.startsAt)}
        client={booking}
        treatmentId={appointment.treatmentId}
        onBooked={() => {
          setBooking(undefined)
          markInformed()
        }}
        onClose={() => setBooking(undefined)}
      />
    )
  }
  if (notice.isPending) return <Loading />
  if (notice.isError) return <LoadError error={notice.error} retry={() => void notice.refetch()} />
  const { phone, text, offers } = notice.data
  return (
    <div className="space-y-5">
      <p>
        <span className="font-semibold">{appointment.clientName}</span>
        <br />
        {phone ? <PhoneLink phone={phone} /> : t('notice.noPhone')}
      </p>
      <Message text={text} />
      {offers.length > 0 && (
        <div className="space-y-2">
          <h3 className="font-semibold">{t('notice.chosen')}</h3>
          <div className="flex flex-wrap gap-2">
            {offers.map((slot) => (
              <button
                key={slot.startsAt}
                type="button"
                className={secondaryButton}
                disabled={busy}
                onClick={() => accept.mutate(slot, { onSuccess: onDone })}
              >
                {formatShortDay(dayOf(slot.startsAt))} {formatTime(slot.startsAt)}, {slot.staffName}
              </button>
            ))}
          </div>
        </div>
      )}
      <BookingError
        key={accept.submittedAt}
        error={accept.error}
        clientId={appointment.clientId}
        treatmentId={appointment.treatmentId}
        day={dayOf(accept.variables?.startsAt ?? appointment.startsAt)}
      />
      <FormError error={informed.error ?? findClient.error} />
      <div className="flex flex-wrap gap-3 border-t border-blush pt-5">
        {appointment.informClient && (
          <button type="button" className={primaryButton} disabled={busy} onClick={markInformed}>
            {t('notice.informed')}
          </button>
        )}
        {cancelled ? (
          <button type="button" className={secondaryButton} disabled={busy || findClient.isPending} onClick={() => findClient.mutate()}>
            {t('notice.otherTime')}
          </button>
        ) : (
          props.onOtherTime && (
            <button type="button" className={secondaryButton} disabled={busy} onClick={props.onOtherTime}>
              {t('notice.otherTime')}
            </button>
          )
        )}
      </div>
      <p className="text-sm text-muted">{t('notice.stays')}</p>
    </div>
  )
}

export function PhoneLink({ phone }: { phone: string }) {
  return (
    <a href={`tel:${phone}`} className="-my-2.5 inline-block py-2.5 font-semibold text-primary underline underline-offset-4">
      {phone}
    </a>
  )
}

function Message({ text }: { text: string }) {
  const { t } = useTranslation()
  const copy = useMutation({ mutationFn: () => navigator.clipboard.writeText(text) })
  return (
    <div className="space-y-2">
      <TextArea label={t('notice.text')} readOnly rows={5} value={text} onFocus={(event) => event.target.select()} />
      <div className="flex flex-wrap items-center gap-3">
        <button type="button" className={secondaryButton} onClick={() => copy.mutate()}>
          {t('notice.copy')}
        </button>
        {copy.isSuccess && <span role="status">{t('notice.copied')}</span>}
        {copy.isError && <span role="alert">{t('notice.copyFailed')}</span>}
      </div>
    </div>
  )
}

/** The client has said yes to this slot, so nobody has to tell them about it any more. */
async function takeSlot(appointment: AppointmentResponse, slot: SlotResponse): Promise<AppointmentResponse> {
  const { staffId, startsAt } = slot
  if (appointment.status !== 'CANCELLED') {
    return api.put<AppointmentResponse>(`/api/appointments/${appointment.id}/slot`, {
      staffId,
      startsAt,
      version: appointment.version,
      clientInformed: true,
    })
  }
  const { clientId, treatmentId } = appointment
  const held = await api.post<AppointmentResponse>('/api/appointments', { clientId, treatmentId, staffId, startsAt, source: 'PHONE' })
  await api.post<AppointmentResponse>(`/api/appointments/${held.id}/confirm`)
  return api.post<AppointmentResponse>(`/api/appointments/${appointment.id}/informed`)
}
