import { useTranslation } from 'react-i18next'
import type { AppointmentResponse } from '../api/schema'
import { formatLongDay, formatShortDay, formatTime, today } from '../time'
import type { DayList } from './layout'
import { STATUS_STYLE } from './StatusLabel'

interface Props {
  days: DayList[]
  /** One's own appointments do not repeat whose they are. */
  own: boolean
  onOpen: (appointment: AppointmentResponse) => void
  /** Called for a click on the name of a day; left out when there is only one. */
  onDay?: (day: string) => void
}

/** Appointments one after another, a column per day. On a phone the days follow below each other. */
export function DayLists({ days, own, onOpen, onDay }: Props) {
  const { t } = useTranslation()
  return (
    <div className="overflow-x-auto rounded-xl border border-blush bg-white">
      <div className="divide-blush max-md:divide-y md:flex md:min-h-96 md:divide-x">
        {days.map(({ day, appointments, open }) => (
          <section
            key={day}
            aria-label={formatLongDay(day)}
            className={`md:min-w-28 md:flex-1 ${open || appointments.length > 0 ? '' : 'bg-stone-100'}`}
          >
            {onDay && (
              <h2 className="border-blush md:border-b">
                <button
                  type="button"
                  className={`flex min-h-12 w-full items-center justify-between gap-2 px-3 text-left font-semibold hover:bg-blush ${day === today() ? 'text-primary underline underline-offset-4' : ''}`}
                  onClick={() => onDay(day)}
                >
                  {formatShortDay(day)}
                  {appointments.length > 0 && (
                    <span className="text-sm font-medium text-muted">
                      <span aria-hidden>{appointments.length}</span>
                      <span className="sr-only">{t('calendar.appointments', { count: appointments.length })}</span>
                    </span>
                  )}
                </button>
              </h2>
            )}
            {appointments.length === 0 ? (
              <p className={`px-3 text-muted ${onDay ? 'pb-3 md:py-3' : 'py-4'}`}>
                {t(open ? 'calendar.noAppointments' : 'calendar.dayOff')}
              </p>
            ) : (
              <ul className={`space-y-1.5 p-1.5 ${onDay ? 'max-md:pt-0' : ''}`}>
                {appointments.map((appointment) => (
                  <li key={appointment.id}>
                    <button
                      type="button"
                      className={`min-h-11 w-full rounded-md border border-l-4 px-2 py-1.5 text-left text-sm leading-5 ${STATUS_STYLE[appointment.status]}`}
                      onClick={() => onOpen(appointment)}
                    >
                      <span className="block font-semibold">
                        {formatTime(appointment.startsAt)}–{formatTime(appointment.endsAt)}{' '}
                        <span className="md:block">{appointment.clientName}</span>
                      </span>
                      <span className="block break-words">{appointment.treatmentName}</span>
                      <span className="block">
                        {own ? appointment.roomName : `${appointment.staffName}, ${appointment.roomName}`}
                      </span>
                      <span className="block">
                        {appointment.unseen && (
                          <strong>{t(`clientActions.${appointment.clientAction ?? 'BOOKED'}`)} · </strong>
                        )}
                        {t(`appointmentStatus.${appointment.status}`)}
                      </span>
                    </button>
                  </li>
                ))}
              </ul>
            )}
          </section>
        ))}
      </div>
    </div>
  )
}
