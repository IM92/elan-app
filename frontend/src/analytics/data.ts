import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import type { Analytics, VisitCount, VisitorsNow } from '../api/schema'
import { addDays } from '../time'

const NOW_REFRESH_MS = 15_000
const REFRESH_MS = 60_000

export function useAnalytics(days: number) {
  return useQuery({
    queryKey: ['analytics', days],
    queryFn: () => api.get<Analytics>(`/api/analytics?days=${days}`),
    placeholderData: keepPreviousData,
    refetchInterval: REFRESH_MS,
  })
}

export function useVisitorsNow() {
  return useQuery({
    queryKey: ['analytics', 'now'],
    queryFn: () => api.get<VisitorsNow>('/api/analytics/now'),
    refetchInterval: NOW_REFRESH_MS,
  })
}

export type Source = VisitCount['source']
export type Step = VisitCount['step']

export const SOURCES: Source[] = ['INSTAGRAM', 'SEARCH', 'SOCIAL', 'REFERRAL', 'DIRECT', 'ADS']
export const STEPS: Step[] = ['VISIT', 'CHAT', 'WAITLIST', 'BOOKING']

export interface DayTotal {
  day: string
  count: number
}

/** From every source when none is given. */
export function totalOf(visits: VisitCount[], step: Step, source?: Source): number {
  return visits
    .filter((each) => each.step === step && (!source || each.source === source))
    .reduce((sum, each) => sum + each.visits, 0)
}

/** Every day of the period, also those without visits. */
export function byDay({ from, to, visits }: Analytics, step: Step, source?: Source): DayTotal[] {
  const days: DayTotal[] = []
  for (let day = from; day <= to; day = addDays(day, 1)) {
    days.push({ day, count: totalOf(visits.filter((each) => each.day === day), step, source) })
  }
  return days
}

/** The top of the chart: the busiest day, rounded up to a number that also halves evenly. */
export function scaleFor(days: DayTotal[]): number {
  const most = Math.max(...days.map((each) => each.count))
  const power = 10 ** Math.floor(Math.log10(Math.max(most, 1)))
  return [2, 4, 6, 10, 20].map((step) => step * power).find((top) => top >= most)!
}
