import { useQuery } from '@tanstack/react-query'
import { api } from './api/client'
import type { DeviceResponse, RoomResponse, TreatmentResponse } from './api/schema'

export function useTreatments() {
  return useQuery({ queryKey: ['treatments'], queryFn: () => api.get<TreatmentResponse[]>('/api/treatments') })
}

export function useRooms() {
  return useQuery({ queryKey: ['rooms'], queryFn: () => api.get<RoomResponse[]>('/api/rooms') })
}

export function useDevices() {
  return useQuery({ queryKey: ['devices'], queryFn: () => api.get<DeviceResponse[]>('/api/devices') })
}
