import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../api/client'
import type { AppointmentResponse, SlotResponse, WorkingTimeResponse } from '../api/schema'

/** Others book at the same time, so the calendar keeps itself fresh. */
const REFRESH_MS = 30_000

export function useAppointments(from: string, to: string) {
  return useQuery({
    queryKey: ['appointments', from, to],
    queryFn: () => api.get<AppointmentResponse[]>(`/api/appointments?from=${from}&to=${to}`),
    refetchInterval: REFRESH_MS,
  })
}

export function useWorkingTimes(from: string, to: string) {
  return useQuery({
    queryKey: ['working-times', from, to],
    queryFn: () => api.get<WorkingTimeResponse[]>(`/api/working-times?from=${from}&to=${to}`),
  })
}

export function fetchSlots(treatmentId: number, from: string, to: string, movingAppointmentId?: number) {
  const moving = movingAppointmentId ? `&movingAppointmentId=${movingAppointmentId}` : ''
  return api.get<SlotResponse[]>(`/api/availability?treatmentId=${treatmentId}&from=${from}&to=${to}${moving}`)
}

/** Any change to an appointment. Success or not, the calendar and free slots are read again. */
export function useAppointmentChange<Input>(change: (input: Input) => Promise<AppointmentResponse>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: change,
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ['appointments'] })
      void queryClient.invalidateQueries({ queryKey: ['availability'] })
    },
  })
}
