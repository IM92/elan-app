import type { FreeSlot, TreatmentInfo } from '../api/schema'
import { dayOf } from '../time'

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
