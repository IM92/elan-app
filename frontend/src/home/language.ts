import { useLocation, type LinkProps } from 'react-router'
import { publicApi } from '../api/client'
import type { TreatmentInfo } from '../api/schema'
import type { Language } from '../languages'
import en from '../locales/home.en.json'
import ru from '../locales/home.ru.json'
import sr from '../locales/home.sr.json'
import uk from '../locales/home.uk.json'
import { dayFormats } from '../time'

/** Serbian decides which texts there are; the compiler finds what another language lacks. */
const TEXTS: Record<Language, typeof sr> = { sr, en, ru, uk }

const PREFIXED = /^\/(en|ru|uk)(?=\/|$)/

const APIS = {
  sr: publicApi('sr', sr.network),
  en: publicApi('en', en.network),
  ru: publicApi('ru', ru.network),
  uk: publicApi('uk', uk.network),
}

/** The address says the language, so that a link can be shared in it: "/ru/..." is Russian, no prefix is Serbian. */
export function languageOf(path: string): Language {
  return (PREFIXED.exec(path)?.[1] as Language | undefined) ?? 'sr'
}

/** The address of the same page in another language. */
export function pathIn(language: Language, path: string): string {
  const page = path.replace(PREFIXED, '') || '/'
  if (language === 'sr') return page
  return page === '/' ? `/${language}` : `/${language}${page}`
}

const DATES = { sr: dayFormats('sr-Latn-RS'), en: dayFormats('en-GB'), ru: dayFormats('ru'), uk: dayFormats('uk') }

/** Everything that depends on the language of the page that is open: texts, dates, server access and links. */
export function useHome() {
  const language = languageOf(useLocation().pathname)
  return {
    language,
    t: TEXTS[language],
    dates: DATES[language],
    api: APIS[language],
    homeLink: (part: string): LinkProps => ({ to: `${pathIn(language, '/')}#${part}` }),
    /** The treatment travels beside the address, so what somebody is interested in is never part of a URL. */
    bookingLink: (treatmentId?: number): LinkProps => ({ to: pathIn(language, '/booking'), state: { treatmentId } }),
  }
}

export function treatmentName(treatment: TreatmentInfo, language: Language): string {
  const translated = { sr: treatment.name, en: treatment.nameEn, ru: treatment.nameRu, uk: treatment.nameUk }
  return translated[language] ?? treatment.name
}
