import type { AppointmentResponse, WorkingTimeResponse } from '../api/schema'
import { dayOf, minutesOf } from '../time'

export type Status = AppointmentResponse['status']

/** Statuses that occupy their slot. The others are listed below the calendar. */
const IN_CALENDAR: Status[] = ['HELD', 'CONFIRMED', 'CHECKED_IN', 'COMPLETED']

export const isInCalendar = (appointment: AppointmentResponse) => IN_CALENDAR.includes(appointment.status)

/** Minutes since midnight. */
export interface Span {
  start: number
  end: number
}

export interface Block extends Span {
  appointment: AppointmentResponse
  /** End of the time in which this column's person or room is still taken after the visit. */
  blockedEnd: number
}

export type Grouping = 'staff' | 'room'

/** What one column of the calendar shows: one person or room on one day. */
export function blocksOf(appointments: AppointmentResponse[], day: string, grouping: Grouping, id: number): Block[] {
  return appointments
    .filter(isInCalendar)
    .filter((a) => dayOf(a.startsAt) === day && (grouping === 'staff' ? a.staffId : a.roomId) === id)
    .map((appointment) => {
      const end = minutesOf(appointment.endsAt)
      const blocked = minutesOf(grouping === 'staff' ? appointment.staffBlockedUntil : appointment.blockedUntil)
      return { appointment, start: minutesOf(appointment.startsAt), end, blockedEnd: Math.max(end, blocked) }
    })
}

export function workingSpans(times: WorkingTimeResponse[], day: string, staffId: number): Span[] {
  const person = times.find((time) => time.staffId === staffId)
  return (person?.periods ?? [])
    .filter((period) => dayOf(period.startsAt) === day)
    .map((period) => ({ start: minutesOf(period.startsAt), end: minutesOf(period.endsAt) || 24 * 60 }))
}

/** Whole hours that cover all the spans; 9 to 17 when there are none. */
export function hoursFor(spans: Span[]): Span {
  if (spans.length === 0) return { start: 9 * 60, end: 17 * 60 }
  return {
    start: Math.floor(Math.min(...spans.map((span) => span.start)) / 60) * 60,
    end: Math.ceil(Math.max(...spans.map((span) => span.end)) / 60) * 60,
  }
}
