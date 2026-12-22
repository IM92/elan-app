import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import sr from './locales/sr.json'

void i18n.use(initReactI18next).init({
  lng: 'sr',
  resources: { sr: { translation: sr } },
  interpolation: { escapeValue: false },
})

export default i18n
