import { expect, test } from 'vitest'
import { addDays, dayOf, minutesOf, mondayOf, toInstant } from './time'

test('instants are read on the clinic clock in winter and summer', () => {
  expect(minutesOf('2027-01-04T08:00:00Z')).toBe(9 * 60)
  expect(minutesOf('2027-07-05T07:00:00Z')).toBe(9 * 60)
  expect(dayOf('2027-01-04T23:30:00Z')).toBe('2027-01-05')
  expect(minutesOf('2027-01-04T23:00:00Z')).toBe(0)
})

test('clinic times become the right instants, also next to a clock change', () => {
  expect(toInstant('2027-01-04', '09:00')).toBe('2027-01-04T08:00:00.000Z')
  expect(toInstant('2027-07-05', '09:00')).toBe('2027-07-05T07:00:00.000Z')
  // The clocks go forward at 02:00 on 28 March 2027 and back at 03:00 on 31 October 2027.
  expect(toInstant('2027-03-28', '00:30')).toBe('2027-03-27T23:30:00.000Z')
  expect(toInstant('2027-03-28', '03:30')).toBe('2027-03-28T01:30:00.000Z')
  expect(toInstant('2027-10-31', '00:30')).toBe('2027-10-30T22:30:00.000Z')
  expect(toInstant('2027-10-31', '03:30')).toBe('2027-10-31T02:30:00.000Z')
})

test('days are counted across months and weeks start on Monday', () => {
  expect(addDays('2026-12-31', 1)).toBe('2027-01-01')
  expect(mondayOf('2027-01-03')).toBe('2026-12-28')
  expect(mondayOf('2027-01-04')).toBe('2027-01-04')
})
