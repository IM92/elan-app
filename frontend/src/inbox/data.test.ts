import { expect, it } from 'vitest'
import type { ConversationResponse, MessageResponse } from '../api/schema'
import { canSuggest } from './data'

const conversation = { handler: 'RECEPTION' } as ConversationResponse
const question = { direction: 'IN', body: 'Da li imate termin?', category: 'BOOKING' } as MessageResponse
const automatic = { direction: 'OUT', staffName: null } as MessageResponse
const answer = { direction: 'OUT', staffName: 'Demo Recepcija' } as MessageResponse

it('suggests an answer to the last message until somebody from the staff has answered', () => {
  expect(canSuggest(conversation, [question])).toBe(true)
  expect(canSuggest(conversation, [question, automatic])).toBe(true)
  expect(canSuggest(conversation, [question, answer])).toBe(false)
  expect(canSuggest(conversation, [question, answer, question])).toBe(true)
  expect(canSuggest(conversation, [])).toBe(false)
})

it('never suggests an answer to medical, unsorted or photo-only messages', () => {
  expect(canSuggest(conversation, [{ ...question, category: 'MEDICAL' }])).toBe(false)
  expect(canSuggest(conversation, [{ ...question, category: null }])).toBe(false)
  expect(canSuggest(conversation, [{ ...question, body: '' }])).toBe(false)
  expect(canSuggest({ ...conversation, handler: 'DOCTOR' }, [question])).toBe(false)
})
