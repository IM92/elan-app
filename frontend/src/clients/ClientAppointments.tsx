import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import type { AppointmentResponse, StaffResponse } from '../api/schema'
import { AppointmentDialog } from '../calendar/AppointmentDialog'
import { splitByTime, useClientAppointments } from '../calendar/data'
import { StatusLabel } from '../calendar/StatusLabel'
import { LoadError, Loading } from '../components/ui'
import { dayOf, formatLongDay, formatTime } from '../time'

/** Answers "when is my appointment?" on the phone. Opening one offers moving and cancelling. */
export function ClientAppointments({ clientId, me }: { clientId: number; me: StaffResponse }) {
  const { t } = useTranslation()
  const appointments = useClientAppointments(clientId)
  const [openId, setOpenId] = useState<number>()

  if (appointments.isPending) return <Loading />
  if (appointments.isError) return <LoadError error={appointments.error} retry={() => void appointments.refetch()} />
  const { upcoming, earlier } = splitByTime(appointments.data, appointments.dataUpdatedAt)
  const open = appointments.data.find((appointment) => appointment.id === openId)
  const list = (shown: AppointmentResponse[]) => (
    <ul className="divide-y divide-blush rounded-xl border border-blush bg-white">
      {shown.map((appointment) => (
        <li key={appointment.id}>
          <button
            type="button"
            className="flex min-h-11 w-full flex-wrap items-center gap-x-4 gap-y-1 px-4 py-2 text-left hover:bg-blush/60"
            onClick={() => setOpenId(appointment.id)}
          >
            <span className="font-semibold">
              {formatLongDay(dayOf(appointment.startsAt))}, {formatTime(appointment.startsAt)}
            </span>
            <span>
              {appointment.treatmentName}, {appointment.staffName}
            </span>
            <StatusLabel status={appointment.status} />
          </button>
        </li>
      ))}
    </ul>
  )

  return (
    <section aria-label={t('clients.appointments')} className="space-y-3">
      <h2 className="font-semibold">{t('clients.upcoming')}</h2>
      {upcoming.length > 0 ? list(upcoming) : <p className="text-muted">{t('clients.noUpcoming')}</p>}
      {earlier.length > 0 && (
        <details>
          <summary className="flex min-h-11 cursor-pointer items-center font-medium text-muted">
            {t('clients.earlier')} ({earlier.length})
          </summary>
          {list(earlier)}
        </details>
      )}
      {open && (
        <AppointmentDialog
          key={open.id}
          appointment={open}
          me={me}
          linkToClient={false}
          onClose={() => setOpenId(undefined)}
        />
      )}
    </section>
  )
}
