import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from '../api/client'
import type { AppointmentResponse, StaffResponse, WaitlistEntryResponse } from '../api/schema'
import { sectionsFor } from '../nav'

const REFRESH_MS = 60_000

/** People who are still waiting, the longest first. */
export function useWaitlist(me: StaffResponse) {
  return useQuery({
    queryKey: ['waitlist'],
    queryFn: () => api.get<WaitlistEntryResponse[]>('/api/waitlist'),
    refetchInterval: REFRESH_MS,
    enabled: sectionsFor(me.roles).includes('waitlist'),
  })
}

/** Any change to an entry. Success or not, the list is read again. */
export function useWaitlistChange<Input>(change: (input: Input) => Promise<WaitlistEntryResponse>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: change,
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['waitlist'] }),
  })
}

/** Who could take the slot of this appointment: staff chose the treatment, or the person named it. */
export function waitingForTreatment(
  appointment: Pick<AppointmentResponse, 'treatmentId' | 'treatmentName'>,
  entries: WaitlistEntryResponse[],
): WaitlistEntryResponse[] {
  const name = appointment.treatmentName.toLowerCase()
  return entries.filter((entry) =>
    entry.treatmentId === null
      ? entry.interest.toLowerCase().includes(name)
      : entry.treatmentId === appointment.treatmentId,
  )
}
