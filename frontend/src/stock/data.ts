import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../api/client'
import type { StaffResponse, StockItemResponse } from '../api/schema'
import { sectionsFor } from '../nav'

const REFRESH_MS = 60_000

export function useStock(me: StaffResponse) {
  return useQuery({
    queryKey: ['stock'],
    queryFn: () => api.get<StockItemResponse[]>('/api/stock'),
    refetchInterval: REFRESH_MS,
    enabled: sectionsFor(me.roles).includes('stock'),
  })
}

export function useStockChange<Input>(change: (input: Input) => Promise<StockItemResponse>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: change,
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['stock'] }),
  })
}

export type Alert = 'low' | 'soon' | 'expired'

export function alertsOf(item: StockItemResponse): Alert[] {
  const has = (expiry: 'SOON' | 'EXPIRED') => item.batches.some((batch) => batch.expiry === expiry)
  return [
    ...(item.low ? (['low'] as const) : []),
    ...(has('EXPIRED') ? (['expired'] as const) : []),
    ...(has('SOON') ? (['soon'] as const) : []),
  ]
}
