import { expect, test } from 'vitest'
import { sectionsFor } from './nav'

test('each role sees only its own sections', () => {
  expect(sectionsFor(['RECEPTION'])).toEqual(['calendar', 'clients', 'inbox', 'waitlist', 'tasks', 'stock'])
  expect(sectionsFor(['DOCTOR'])).toEqual(['calendar', 'inbox', 'tasks'])
  expect(sectionsFor(['NURSE'])).toEqual(['calendar', 'tasks', 'stock'])
  expect(sectionsFor(['ADMIN'])).toContain('analytics')
})

test('several roles see the sections of all of them, once each', () => {
  expect(sectionsFor(['DOCTOR', 'NURSE'])).toEqual(['calendar', 'inbox', 'tasks', 'stock'])
})
