import { expect, test } from 'vitest'
import type { AppointmentResponse } from '../api/schema'
import { countOnce, splitByTime } from './data'

const visit = (id: number, day: string, status: string) =>
  ({ id, status, endsAt: `2027-01-${day}T10:00:00Z` }) as AppointmentResponse

test('the next visit comes first, and cancelled ones are not upcoming', () => {
  const latestFirst = [
    visit(5, '20', 'CONFIRMED'),
    visit(4, '15', 'CANCELLED'),
    visit(3, '12', 'CONFIRMED'),
    visit(2, '05', 'COMPLETED'),
    visit(1, '04', 'CONFIRMED'),
  ]
  const { upcoming, earlier } = splitByTime(latestFirst, Date.parse('2027-01-10T00:00:00Z'))
  expect(upcoming.map((a) => a.id)).toEqual([3, 5])
  expect(earlier.map((a) => a.id)).toEqual([4, 2, 1])
})

test('an appointment on two lists needs attention once', () => {
  expect(countOnce([{ id: 1 }, { id: 2 }], [], [{ id: 2 }, { id: 3 }])).toBe(3)
})
