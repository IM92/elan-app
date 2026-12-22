import { useTranslation } from 'react-i18next'
import { PageTitle } from '../components/ui'
import type { Section } from '../nav'

export function ComingSoonPage({ section }: { section: Section }) {
  const { t } = useTranslation()
  return (
    <div className="space-y-4">
      <PageTitle>{t(`nav.${section}`)}</PageTitle>
      <p className="text-muted">{t('comingSoon')}</p>
    </div>
  )
}
