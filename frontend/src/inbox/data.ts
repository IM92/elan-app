import { useQuery } from '@tanstack/react-query'
import { api } from '../api/client'
import type { ConversationResponse, InboxSettingsResponse, MessageResponse, StaffResponse } from '../api/schema'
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

/** Whether Instagram, WhatsApp and SMS are only simulated, which does not change while the app is open. */
export function useInboxSettings() {
  return useQuery({
    queryKey: ['inbox-settings'],
    queryFn: () => api.get<InboxSettingsResponse>('/api/conversations/settings'),
    staleTime: Infinity,
  })
}

/**
 * Whether the AI may suggest an answer: only to a client's last message that nobody has answered, and never to a
 * medical one. The server checks the same.
 */
export function canSuggest(conversation: ConversationResponse, messages: MessageResponse[]): boolean {
  const last = messages.filter((message) => message.direction === 'IN' || message.staffName !== null).at(-1)
  return (
    conversation.handler !== 'DOCTOR' &&
    last?.direction === 'IN' &&
    last.body !== '' &&
    ['GENERAL', 'BOOKING', 'COMPLAINT'].includes(last.category ?? '')
  )
}

/** Everything that waits concerns the reception; a doctor only has to act on what is theirs. */
export function waitingFor(me: StaffResponse, conversations: ConversationResponse[]): ConversationResponse[] {
  const reception = me.roles.includes('RECEPTION') || me.roles.includes('ADMIN')
  return conversations.filter((c) => c.waitingSince !== null && (reception || c.handler === 'DOCTOR'))
}
