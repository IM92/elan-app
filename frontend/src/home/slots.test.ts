import { expect, test } from 'vitest'
import { addMonths, calendarDays, firstVisitFor, lastDayOf, slotsByDay } from './slots'

const untranslated = { nameEn: null, nameRu: null, nameUk: null }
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
  const consultation = { id: 1, name: 'Konsultacija', ...untranslated, durationMin: 30, consultation: true, requiresPriorConsultation: false }
  const filler = { id: 2, name: 'Fileri', ...untranslated, durationMin: 45, consultation: false, requiresPriorConsultation: true }
  const peel = { id: 3, name: 'Piling', ...untranslated, durationMin: 45, consultation: false, requiresPriorConsultation: false }
  const all = [filler, consultation, peel]
  expect(firstVisitFor(filler, all)).toBe(consultation)
  expect(firstVisitFor(peel, all)).toBe(peel)
  expect(firstVisitFor(filler, [filler])).toBeUndefined()
})

test('the calendar shows whole weeks and always six of them', () => {
  for (const month of ['2026-12', '2027-02', '2027-08']) expect(calendarDays(month)).toHaveLength(42)
  // February 2027 starts on a Monday, August 2027 on a Sunday.
  expect(calendarDays('2027-02')[0]).toBe('2027-02-01')
  expect(calendarDays('2027-08')[0]).toBe('2027-07-26')
  expect(calendarDays('2027-08')).toContain('2027-08-31')
})

test('months are counted across years', () => {
  expect(addMonths('2026-12', 2)).toBe('2027-02')
  expect(addMonths('2027-01', -1)).toBe('2026-12')
  expect(lastDayOf('2028-02')).toBe('2028-02-29')
})
