import { expect, test } from 'vitest'
import { isNewVisit, sourceOf } from './visits'

const HOME = 'https://klinika.example/'
const SAFARI = 'Mozilla/5.0 (iPhone; CPU iPhone OS 19_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148'

test('Instagram is recognised by the tagged link, by its app and by the page before', () => {
  expect(sourceOf(`${HOME}?utm_source=instagram`, '', SAFARI)).toBe('INSTAGRAM')
  expect(sourceOf(`${HOME}?utm_source=ig&utm_medium=social`, '', SAFARI)).toBe('INSTAGRAM')
  expect(sourceOf(HOME, '', `${SAFARI} Instagram 400.0.0.0 (iPhone15,2)`)).toBe('INSTAGRAM')
  expect(sourceOf(HOME, 'https://l.instagram.com/', SAFARI)).toBe('INSTAGRAM')
  expect(sourceOf(HOME, 'android-app://com.instagram.android/', SAFARI)).toBe('INSTAGRAM')
})

test('other visits are sorted by where they came from', () => {
  expect(sourceOf(HOME, '', SAFARI)).toBe('DIRECT')
  expect(sourceOf(HOME, `${HOME}login`, SAFARI)).toBe('DIRECT')
  expect(sourceOf(HOME, 'https://www.google.com/', SAFARI)).toBe('SEARCH')
  expect(sourceOf(HOME, 'https://chatgpt.com/', SAFARI)).toBe('SEARCH')
  expect(sourceOf(HOME, 'https://m.facebook.com/', SAFARI)).toBe('SOCIAL')
  expect(sourceOf(`${HOME}?utm_source=tiktok`, '', SAFARI)).toBe('SOCIAL')
  expect(sourceOf(HOME, 'https://notinstagram.com/', SAFARI)).toBe('REFERRAL')
  expect(sourceOf(`${HOME}?utm_source=bilten`, '', SAFARI)).toBe('REFERRAL')
})

test('an ad is an ad, also on Instagram and Google', () => {
  expect(sourceOf(`${HOME}?utm_source=instagram&utm_medium=paid_social`, '', SAFARI)).toBe('ADS')
  expect(sourceOf(`${HOME}?gclid=abc`, 'https://www.google.com/', SAFARI)).toBe('ADS')
})

test('reloading, going back and coming from the staff login are not new visits', () => {
  expect(isNewVisit('navigate', HOME, '')).toBe(true)
  expect(isNewVisit('navigate', HOME, 'https://l.instagram.com/')).toBe(true)
  expect(isNewVisit('reload', HOME, '')).toBe(false)
  expect(isNewVisit('back_forward', HOME, '')).toBe(false)
  expect(isNewVisit('navigate', HOME, `${HOME}login`)).toBe(false)
})
