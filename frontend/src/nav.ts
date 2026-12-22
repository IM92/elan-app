import type { Role } from './auth'

export type Section = 'overview' | 'calendar' | 'inbox' | 'waitlist' | 'tasks' | 'stock' | 'staff' | 'audit'

/** The menu, in order, with the roles that see each section. The server checks access as well. */
const SECTIONS: Record<Section, Role[]> = {
  overview: ['ADMIN'],
  calendar: ['ADMIN', 'RECEPTION', 'DOCTOR', 'NURSE'],
  inbox: ['ADMIN', 'RECEPTION', 'DOCTOR'],
  waitlist: ['ADMIN', 'RECEPTION'],
  tasks: ['ADMIN', 'RECEPTION', 'DOCTOR', 'NURSE'],
  stock: ['ADMIN', 'RECEPTION', 'NURSE'],
  staff: ['ADMIN'],
  audit: ['ADMIN'],
}

export function sectionsFor(roles: Role[]): Section[] {
  return (Object.keys(SECTIONS) as Section[]).filter((section) =>
    SECTIONS[section].some((role) => roles.includes(role)),
  )
}
