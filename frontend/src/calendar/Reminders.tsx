import { useQuery } from '@tanstack/react-query'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { AppointmentRemindersResponse, ReminderResponse } from '../api/schema'
import { formatDateTime } from '../time'

const REFRESH_MS = 30_000

/** Whether the client was reminded, and if not, why. */
export function Reminders({ appointmentId }: { appointmentId: number }) {
  const { t } = useTranslation()
  const { data } = useQuery({
    queryKey: ['appointments', appointmentId, 'reminders'],
    queryFn: () => api.get<AppointmentRemindersResponse>(`/api/appointments/${appointmentId}/reminders`),
    refetchInterval: REFRESH_MS,
  })
  if (!data) return <>…</>
  if (data.reminders.length === 0) return <>{t(`reminders.${reasonFor(data)}`)}</>

  const describe = (reminder: ReminderResponse) =>
    t(`reminders.status.${reminder.status}`, {
      channel: reminder.channel && t(`reminders.channels.${reminder.channel}`),
      when: formatDateTime(reminder.lastAttemptAt),
    })
  return (
    <ul>
      {data.reminders.map((reminder) => (
        <li key={reminder.kind}>
          {t(`reminders.kinds.${reminder.kind}`)}: {describe(reminder)}
        </li>
      ))}
    </ul>
  )
}

function reasonFor(data: AppointmentRemindersResponse) {
  if (!data.enabled) return 'disabled'
  if (!data.consent) return 'noConsent'
  if (!data.reachable) return 'noContact'
  return 'notYet'
}
