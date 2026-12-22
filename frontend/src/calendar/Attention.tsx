import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import type { AppointmentResponse, StaffResponse } from '../api/schema'
import { useMe } from '../auth'
import { dayOf, formatShortDay, formatTime } from '../time'
import { useAttention } from './data'

/** Appointments somebody at the reception has to do something about, above the calendar. */
export function Attention({ me, onOpen }: { me: StaffResponse; onOpen: (appointment: AppointmentResponse) => void }) {
  const { t } = useTranslation()
  const { impossible, toInform, unseen } = useAttention(me)
  return (
    <>
      <Group title={t('calendar.impossible', { count: impossible.length })} appointments={impossible} onOpen={onOpen} />
      <Group title={t('calendar.toInform', { count: toInform.length })} appointments={toInform} onOpen={onOpen}>
        {(appointment) => t(`appointmentStatus.${appointment.status}`)}
      </Group>
      <Group title={t('calendar.unseen', { count: unseen.length })} appointments={unseen} onOpen={onOpen}>
        {(appointment) => t(`clientActions.${appointment.clientAction ?? 'BOOKED'}`)}
      </Group>
    </>
  )
}

function Group(props: {
  title: string
  appointments: AppointmentResponse[]
  onOpen: (appointment: AppointmentResponse) => void
  children?: (appointment: AppointmentResponse) => ReactNode
}) {
  if (props.appointments.length === 0) return null
  return (
    <details className="rounded-xl border border-amber-600 bg-amber-100 text-amber-950">
      <summary className="flex min-h-11 cursor-pointer items-center px-4 font-semibold">{props.title}</summary>
      <ul className="divide-y divide-amber-600/40 border-t border-amber-600/40">
        {props.appointments.map((appointment) => (
          <li key={appointment.id}>
            <button
              type="button"
              className="flex min-h-11 w-full flex-wrap items-center gap-x-4 px-4 py-2 text-left hover:bg-amber-200/60"
              onClick={() => props.onOpen(appointment)}
            >
              <span>
                {formatShortDay(dayOf(appointment.startsAt))} {formatTime(appointment.startsAt)}
              </span>
              <span className="font-semibold">{appointment.clientName}</span>
              <span>{appointment.treatmentName}</span>
              {props.children && <span className="font-medium">{props.children(appointment)}</span>}
            </button>
          </li>
        ))}
      </ul>
    </details>
  )
}

/** Where working time is changed: says at once that booked clients are affected, and where to find them. */
export function ImpossibleNotice({ staffId }: { staffId?: number }) {
  const { t } = useTranslation()
  const { impossible } = useAttention(useMe().data ?? null)
  const count = impossible.filter((appointment) => staffId === undefined || appointment.staffId === staffId).length
  if (count === 0) return null
  return (
    <p role="status" className="rounded-lg border border-amber-600 bg-amber-100 p-3 text-amber-950">
      <span className="font-semibold">{t('calendar.impossible', { count })}</span>{' '}
      <Link to="/calendar" className="inline-flex min-h-11 items-center font-semibold underline underline-offset-4">
        {t('calendar.callThem')}
      </Link>
    </p>
  )
}
