import { useTranslation } from 'react-i18next'
import type { Status } from './layout'

/** Status is always shown by colour and by its name. */
export const STATUS_STYLE: Record<Status, string> = {
  HELD: 'border-amber-600 bg-amber-100 text-amber-950',
  CONFIRMED: 'border-muted bg-white text-text',
  CHECKED_IN: 'border-teal-700 bg-teal-50 text-teal-950',
  COMPLETED: 'border-stone-400 bg-stone-100 text-stone-700',
  CANCELLED: 'border-stone-400 bg-white text-stone-700',
  NO_SHOW: 'border-stone-400 bg-white text-stone-700',
  EXPIRED: 'border-stone-400 bg-white text-stone-700',
}

export function StatusLabel({ status }: { status: Status }) {
  const { t } = useTranslation()
  return (
    <span className={`inline-block rounded-md border px-2 py-0.5 text-sm font-medium ${STATUS_STYLE[status]}`}>
      {t(`appointmentStatus.${status}`)}
    </span>
  )
}
