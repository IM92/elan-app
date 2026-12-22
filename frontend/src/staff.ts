import { useQuery } from '@tanstack/react-query'
import { api } from './api/client'
import type { StaffResponse } from './api/schema'

export function useStaff() {
  return useQuery({ queryKey: ['staff'], queryFn: () => api.get<StaffResponse[]>('/api/staff') })
}
