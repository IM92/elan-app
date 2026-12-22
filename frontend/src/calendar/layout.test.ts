import { expect, test } from 'vitest'
import type { AppointmentResponse } from '../api/schema'
import { blocksOf, hoursFor, listOf, workingSpans } from './layout'

const visit = {
  id: 1,
  staffId: 7,
  roomId: 3,
  status: 'CONFIRMED',
  startsAt: '2027-01-04T09:00:00Z',
  endsAt: '2027-01-04T09:30:00Z',
  staffBlockedUntil: '2027-01-04T09:35:00Z',
  blockedUntil: '2027-01-04T10:00:00Z',
} as AppointmentResponse

test('a person is blocked by the staff buffer and a room by cleaning', () => {
  expect(blocksOf([visit], '2027-01-04', 'staff', 7)).toMatchObject([{ start: 600, end: 630, blockedEnd: 635 }])
  expect(blocksOf([visit], '2027-01-04', 'room', 3)).toMatchObject([{ start: 600, end: 630, blockedEnd: 660 }])
})

test('other days, other people and cancelled visits are left out', () => {
  expect(blocksOf([visit], '2027-01-05', 'staff', 7)).toEqual([])
  expect(blocksOf([visit], '2027-01-04', 'staff', 8)).toEqual([])
  expect(blocksOf([{ ...visit, status: 'CANCELLED' }], '2027-01-04', 'staff', 7)).toEqual([])
})

test('working time is read on the clinic clock', () => {
  const times = [{ staffId: 7, staffName: 'Test', periods: [{ startsAt: '2027-01-04T08:30:00Z', endsAt: '2027-01-04T16:00:00Z' }] }]
  expect(workingSpans(times, '2027-01-04', 7)).toEqual([{ start: 570, end: 1020 }])
  expect(workingSpans(times, '2027-01-05', 7)).toEqual([])
})

test('a day lists everybody together, the earliest first and without cancelled visits', () => {
  const times = [{ staffId: 8, staffName: 'Test', periods: [{ startsAt: '2027-01-04T08:00:00Z', endsAt: '2027-01-04T16:00:00Z' }] }]
  const earlier = { ...visit, id: 2, staffId: 8, startsAt: '2027-01-04T08:00:00Z' }
  const cancelled = { ...visit, id: 3, status: 'CANCELLED' as const }
  const list = listOf([visit, cancelled, earlier], times, '2027-01-04')
  expect(list.appointments.map((each) => each.id)).toEqual([2, 1])
  expect(list.open).toBe(true)
  expect(listOf([visit], times, '2027-01-05')).toEqual({ day: '2027-01-05', appointments: [], open: false })
})

test('visible hours cover everything in whole hours', () => {
  expect(hoursFor([])).toEqual({ start: 540, end: 1020 })
  expect(hoursFor([{ start: 570, end: 1025 }, { start: 610, end: 700 }])).toEqual({ start: 540, end: 1080 })
})
