import { expect, test } from 'vitest'
import chat from '../locales/chat.json'
import en from '../locales/home.en.json'
import ru from '../locales/home.ru.json'
import sr from '../locales/home.sr.json'
import uk from '../locales/home.uk.json'
import { languageOf, pathIn, treatmentName } from './language'

/** Every text with its place, so that lists of different lengths are found too. */
function places(texts: unknown, place = ''): string[] {
  if (typeof texts === 'string') return texts.trim() ? [place] : []
  return Object.entries(texts as object).flatMap(([key, value]) => places(value, `${place}.${key}`))
}

test('every text exists in every language', () => {
  for (const translated of [en, ru, uk]) expect(places(translated)).toEqual(places(sr))
  for (const translated of [chat.en, chat.ru, chat.uk]) expect(places(translated)).toEqual(places(chat.sr))
})

test('the address says the language', () => {
  expect(languageOf('/')).toBe('sr')
  expect(languageOf('/uk')).toBe('uk')
  expect(languageOf('/en/booking')).toBe('en')
  expect(languageOf('/enigma')).toBe('sr')

  expect(pathIn('ru', '/')).toBe('/ru')
  expect(pathIn('sr', '/ru')).toBe('/')
  expect(pathIn('uk', '/en/booking')).toBe('/uk/booking')
  expect(pathIn('sr', '/uk/booking')).toBe('/booking')
})

test('a treatment without a translation keeps its Serbian name', () => {
  const treatment = {
    id: 1,
    name: 'Botoks',
    nameEn: 'Botox',
    nameRu: null,
    nameUk: null,
    durationMin: 30,
    consultation: false,
    requiresPriorConsultation: true,
  }
  expect(treatmentName(treatment, 'en')).toBe('Botox')
  expect(treatmentName(treatment, 'uk')).toBe('Botoks')
})
