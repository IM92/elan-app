import { expect, test } from 'vitest'
import { firstVisitFor, slotsByDay } from './slots'

const slot = (staffId: number, startsAt: string) => ({ staffId, staffName: `Osoba ${staffId}`, startsAt })

test('groups by clinic day and offers each time once', () => {
  const days = slotsByDay([
    slot(1, '2027-01-04T08:00:00Z'),
    slot(2, '2027-01-04T08:00:00Z'),
    slot(1, '2027-01-04T23:30:00Z'),
  ])
  expect(days.map(({ day, slots }) => [day, slots.length])).toEqual([
    ['2027-01-04', 1],
    ['2027-01-05', 1],
  ])
})

test('a new client starts with the consultation where it is required', () => {
  const consultation = { id: 1, name: 'Konsultacija', durationMin: 30, consultation: true, requiresPriorConsultation: false }
  const filler = { id: 2, name: 'Fileri', durationMin: 45, consultation: false, requiresPriorConsultation: true }
  const peel = { id: 3, name: 'Piling', durationMin: 45, consultation: false, requiresPriorConsultation: false }
  const all = [filler, consultation, peel]
  expect(firstVisitFor(filler, all)).toBe(consultation)
  expect(firstVisitFor(peel, all)).toBe(peel)
  expect(firstVisitFor(filler, [filler])).toBeUndefined()
})
