import { expect, test } from 'vitest'
import type { WaitlistEntryResponse } from '../api/schema'
import { waitingForTreatment } from './data'

const entry = (id: number, treatmentId: number | null, interest: string) =>
  ({ id, treatmentId, interest }) as WaitlistEntryResponse

test('a freed slot is offered to those who wait for the same treatment', () => {
  const entries = [
    entry(1, 7, 'posle 16'),
    entry(2, 8, 'Botoks'),
    entry(3, null, 'botoks, bilo koji dan'),
    entry(4, null, 'Konsultacija'),
  ]
  expect(waitingForTreatment({ treatmentId: 7, treatmentName: 'Botoks' }, entries).map((e) => e.id)).toEqual([1, 3])
})
