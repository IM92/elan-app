import { expect, test } from 'vitest'
import type { Analytics } from '../api/schema'
import { byDay, scaleFor, totalOf } from './data'

const analytics: Analytics = {
  from: '2026-12-30',
  to: '2027-01-01',
  visits: [
    { day: '2026-12-30', source: 'INSTAGRAM', step: 'VISIT', visits: 5 },
    { day: '2026-12-30', source: 'SEARCH', step: 'VISIT', visits: 2 },
    { day: '2027-01-01', source: 'INSTAGRAM', step: 'VISIT', visits: 1 },
    { day: '2027-01-01', source: 'INSTAGRAM', step: 'CHAT', visits: 1 },
  ],
  bookings: [],
  ai: { conversations: 0, visitorMessages: 0, chatBookings: 0, repliesUnchanged: 0, repliesEdited: 0 },
}

test('one number is added up for one source or for all', () => {
  expect(totalOf(analytics.visits, 'VISIT')).toBe(8)
  expect(totalOf(analytics.visits, 'VISIT', 'INSTAGRAM')).toBe(6)
  expect(totalOf(analytics.visits, 'CHAT', 'SEARCH')).toBe(0)
})

test('days without visits are in the chart too', () => {
  expect(byDay(analytics, 'VISIT')).toEqual([
    { day: '2026-12-30', count: 7 },
    { day: '2026-12-31', count: 0 },
    { day: '2027-01-01', count: 1 },
  ])
  expect(byDay(analytics, 'VISIT', 'SEARCH').map((each) => each.count)).toEqual([2, 0, 0])
})

test('the chart ends at a round number no lower than the busiest day', () => {
  const top = (count: number) => scaleFor([{ day: '2026-12-22', count: 0 }, { day: '2026-12-23', count }])
  expect([0, 3, 37, 95, 100].map(top)).toEqual([2, 4, 40, 100, 200])
})
