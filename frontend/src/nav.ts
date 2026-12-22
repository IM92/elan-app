import type { Role } from './auth'

export type Section =
  | 'overview'
  | 'analytics'
  | 'calendar'
  | 'clients'
  | 'inbox'
  | 'waitlist'
  | 'tasks'
  | 'stock'
  | 'settings'
  | 'staff'
  | 'audit'

/** The menu, in order, with the roles that see each section. The server checks access as well. */
const SECTIONS: Record<Section, Role[]> = {
  overview: ['ADMIN'],
  analytics: ['ADMIN'],
  calendar: ['ADMIN', 'RECEPTION', 'DOCTOR', 'NURSE'],
  clients: ['ADMIN', 'RECEPTION'],
  inbox: ['ADMIN', 'RECEPTION', 'DOCTOR'],
  waitlist: ['ADMIN', 'RECEPTION'],
  tasks: ['ADMIN', 'RECEPTION', 'DOCTOR', 'NURSE'],
  stock: ['ADMIN', 'RECEPTION', 'NURSE'],
  settings: ['ADMIN'],
  staff: ['ADMIN'],
  audit: ['ADMIN'],
}

export function sectionsFor(roles: Role[]): Section[] {
  return (Object.keys(SECTIONS) as Section[]).filter((section) =>
    SECTIONS[section].some((role) => roles.includes(role)),
  )
}
