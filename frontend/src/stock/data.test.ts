import { expect, test } from 'vitest'
import type { StockItemResponse } from '../api/schema'
import { alertsOf } from './data'

test('an item shows every reason why it needs attention', () => {
  const item = { low: true, batches: [{ expiry: 'EXPIRED' }, { expiry: 'SOON' }, { expiry: 'FINE' }] }
  expect(alertsOf(item as StockItemResponse)).toEqual(['low', 'expired', 'soon'])
  expect(alertsOf({ low: false, batches: [{ expiry: 'FINE' }] } as unknown as StockItemResponse)).toEqual([])
})
