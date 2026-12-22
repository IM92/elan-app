import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../api/client'
import type { AppointmentResponse, SlotResponse, StaffResponse, WorkingTimeResponse } from '../api/schema'
import { canBook } from '../auth'

/** Others book at the same time, so the calendar keeps itself fresh. */
const REFRESH_MS = 30_000

export function useAppointments(from: string, to: string) {
  return useQuery({
    queryKey: ['appointments', from, to],
    queryFn: () => api.get<AppointmentResponse[]>(`/api/appointments?from=${from}&to=${to}`),
    refetchInterval: REFRESH_MS,
  })
}

/** What clients booked themselves and nobody at the reception has noticed yet. */
export function useUnseenAppointments(me: StaffResponse) {
  return useQuery({
    queryKey: ['appointments', 'unseen'],
    queryFn: () => api.get<AppointmentResponse[]>('/api/appointments/unseen'),
    refetchInterval: REFRESH_MS,
    enabled: canBook(me),
  })
}

/** Everything one client has or had, the latest first. */
export function useClientAppointments(clientId: number) {
  return useQuery({
    queryKey: ['appointments', 'client', clientId],
    queryFn: () => api.get<AppointmentResponse[]>(`/api/clients/${clientId}/appointments`),
    refetchInterval: REFRESH_MS,
  })
}

/** Upcoming visits, the next one first, and the rest as it came. Cancelled visits are never upcoming. */
export function splitByTime(appointments: AppointmentResponse[], now: number) {
  const isUpcoming = (a: AppointmentResponse) =>
    ['HELD', 'CONFIRMED', 'CHECKED_IN'].includes(a.status) && Date.parse(a.endsAt) > now
  return {
    upcoming: appointments.filter(isUpcoming).reverse(),
    earlier: appointments.filter((appointment) => !isUpcoming(appointment)),
  }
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
