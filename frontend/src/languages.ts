/** The languages of everything that clients and visitors see. The codes are the server's; uk is Ukrainian. */
export type Language = 'sr' | 'en' | 'ru' | 'uk'

export const LANGUAGES: { language: Language; name: string }[] = [
  { language: 'sr', name: 'Srpski' },
  { language: 'en', name: 'English' },
  { language: 'ru', name: 'Русский' },
  { language: 'uk', name: 'Українська' },
]
