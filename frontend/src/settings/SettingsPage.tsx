import { useTranslation } from 'react-i18next'
import { NavLink, Outlet } from 'react-router'
import { PageTitle } from '../components/ui'

const TABS = ['treatments', 'rooms', 'devices', 'closures']

export function SettingsPage() {
  const { t } = useTranslation()
  return (
    <div className="space-y-6">
      <PageTitle>{t('nav.settings')}</PageTitle>
      <nav className="flex flex-wrap gap-1 border-b border-blush">
        {TABS.map((tab) => (
          <NavLink
            key={tab}
            to={`/settings/${tab}`}
            className={({ isActive }) =>
              `inline-flex min-h-11 items-center border-b-2 px-4 font-medium ${isActive ? 'border-primary text-primary' : 'border-transparent text-muted hover:text-primary'}`
            }
          >
            {t(`settings.${tab}`)}
          </NavLink>
        ))}
      </nav>
      <Outlet />
    </div>
  )
}
