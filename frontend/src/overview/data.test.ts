import { describe, expect, it } from 'vitest'
import { daysOf, percent } from './data'

describe('daysOf', () => {
  it('takes the week from Monday to Sunday', () => {
    expect(daysOf('week', '2027-01-03')).toEqual({ from: '2026-12-28', to: '2027-01-03' })
  })

  it('takes whole months, also around the new year and in February', () => {
    expect(daysOf('month', '2027-02-10')).toEqual({ from: '2027-02-01', to: '2027-02-28' })
    expect(daysOf('month', '2026-12-31')).toEqual({ from: '2026-12-01', to: '2026-12-31' })
    expect(daysOf('lastMonth', '2027-01-15')).toEqual({ from: '2026-12-01', to: '2026-12-31' })
  })
})

describe('percent', () => {
  it('rounds, and has no answer when there is nothing to compare with', () => {
    expect(percent(1, 3)).toBe(33)
    expect(percent(0, 0)).toBeNull()
  })
})
