import { useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import type { ConversationResponse, MessageResponse, StaffResponse } from '../api/schema'
import { sectionsFor } from '../nav'

/** Medical messages must be noticed quickly, on whichever screen people are. */
const REFRESH_MS = 10_000

export function useConversations(me: StaffResponse) {
  return useQuery({
    queryKey: ['conversations'],
    queryFn: () => api.get<ConversationResponse[]>('/api/conversations'),
    refetchInterval: REFRESH_MS,
    enabled: sectionsFor(me.roles).includes('inbox'),
  })
}

export function useMessages(conversationId: number) {
  return useQuery({
    queryKey: ['conversations', conversationId],
    queryFn: () => api.get<MessageResponse[]>(`/api/conversations/${conversationId}/messages`),
    refetchInterval: REFRESH_MS,
  })
}

/** Everything that waits concerns the reception; a doctor only has to act on what is theirs. */
export function waitingFor(me: StaffResponse, conversations: ConversationResponse[]): ConversationResponse[] {
  const reception = me.roles.includes('RECEPTION') || me.roles.includes('ADMIN')
  return conversations.filter((c) => c.waitingSince !== null && (reception || c.handler === 'DOCTOR'))
}
