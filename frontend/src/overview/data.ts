import { useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import type { AppointmentSummary } from '../api/schema'
import { addDays, mondayOf } from '../time'

const REFRESH_MS = 60_000

export type Period = 'week' | 'month' | 'lastMonth'

/** The first and last day of a period, seen from this day. */
export function daysOf(period: Period, day: string): { from: string; to: string } {
  if (period === 'week') {
    const monday = mondayOf(day)
    return { from: monday, to: addDays(monday, 6) }
  }
  const thisMonth = `${day.slice(0, 7)}-01`
  const first = period === 'month' ? thisMonth : `${addDays(thisMonth, -1).slice(0, 7)}-01`
  // 31 days after the first is always in the next month.
  return { from: first, to: addDays(`${addDays(first, 31).slice(0, 7)}-01`, -1) }
}

/** Whole percent, or null when there is nothing to compare with. */
export function percent(part: number, whole: number): number | null {
  return whole > 0 ? Math.round((part / whole) * 100) : null
}

export function useSummary({ from, to }: { from: string; to: string }) {
  return useQuery({
    queryKey: ['appointments', 'summary', from, to],
    queryFn: () => api.get<AppointmentSummary>(`/api/appointments/summary?from=${from}&to=${to}`),
    refetchInterval: REFRESH_MS,
  })
}
