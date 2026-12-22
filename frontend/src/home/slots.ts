import type { FreeSlot, TreatmentInfo } from '../api/schema'
import { addDays, dayOf, mondayOf } from '../time'

export interface DaySlots {
  day: string
  slots: FreeSlot[]
}

/** Days with something free, each time once even when several people are free then. */
export function slotsByDay(slots: FreeSlot[]): DaySlots[] {
  const days = new Map<string, Map<string, FreeSlot>>()
  for (const slot of slots) {
    const day = dayOf(slot.startsAt)
    const times = days.get(day) ?? new Map<string, FreeSlot>()
    if (!times.has(slot.startsAt)) times.set(slot.startsAt, slot)
    days.set(day, times)
  }
  return [...days].map(([day, times]) => ({ day, slots: [...times.values()] }))
}

/** What a new client can book when they are interested in this treatment. */
export function firstVisitFor(wanted: TreatmentInfo, treatments: TreatmentInfo[]): TreatmentInfo | undefined {
  return wanted.requiresPriorConsultation ? treatments.find((treatment) => treatment.consultation) : wanted
}

/** A month is a "YYYY-MM" string. */
export const monthOf = (day: string) => day.slice(0, 7)

export function addMonths(month: string, count: number): string {
  const date = new Date(`${month}-01T00:00:00Z`)
  date.setUTCMonth(date.getUTCMonth() + count)
  return date.toISOString().slice(0, 7)
}

export const lastDayOf = (month: string) => addDays(`${addMonths(month, 1)}-01`, -1)

/** Whole weeks from Monday, always six of them, so that the calendar keeps its height from month to month. */
export function calendarDays(month: string): string[] {
  const first = mondayOf(`${month}-01`)
  return Array.from({ length: 42 }, (_, index) => addDays(first, index))
}
