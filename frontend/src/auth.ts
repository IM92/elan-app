import { useQuery } from '@tanstack/react-query'
import { api, ApiError } from './api/client'
import type { StaffResponse } from './api/schema'

export type Role = StaffResponse['roles'][number]

export const ROLES: Role[] = ['ADMIN', 'RECEPTION', 'DOCTOR', 'NURSE']

/** Whether the person can book and change appointments. The server checks this as well. */
export function canBook(me: StaffResponse): boolean {
  return me.roles.includes('ADMIN') || me.roles.includes('RECEPTION')
}

/** The signed-in person, or null when nobody is signed in. */
export function useMe() {
  return useQuery({
    queryKey: ['me'],
    queryFn: async () => {
      try {
        return await api.get<StaffResponse>('/api/auth/me')
      } catch (error) {
        if (error instanceof ApiError && error.status === 401) return null
        throw error
      }
    },
  })
}
