import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { LoadError, Loading, PageTitle, primaryButton } from '../components/ui'
import { useStaff } from '../staff'

export function StaffPage() {
  const { t } = useTranslation()
  const staff = useStaff()

  if (staff.isPending) return <Loading />
  if (staff.isError) return <LoadError error={staff.error} retry={() => void staff.refetch()} />

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <PageTitle>{t('nav.staff')}</PageTitle>
        <Link to="/staff/new" className={primaryButton}>
          {t('staff.add')}
        </Link>
      </div>
      <div className="overflow-x-auto rounded-xl border border-blush bg-white">
        <table className="w-full text-left">
          <thead className="border-b border-blush text-sm text-muted">
            <tr>
              <th className="px-4 py-3 font-medium">{t('staff.name')}</th>
              <th className="px-4 py-3 font-medium">{t('staff.username')}</th>
              <th className="px-4 py-3 font-medium">{t('staff.roles')}</th>
              <th className="px-4 py-3 font-medium">{t('staff.status')}</th>
            </tr>
          </thead>
          <tbody>
            {staff.data.map((person) => (
              <tr key={person.id} className="border-b border-blush last:border-0">
                <td className="px-4">
                  <Link
                    to={`/staff/${person.id}`}
                    className="inline-flex min-h-11 items-center font-semibold text-primary underline-offset-4 hover:underline"
                  >
                    {person.firstName} {person.lastName}
                  </Link>
                </td>
                <td className="px-4">{person.username}</td>
                <td className="px-4">{person.roles.map((role) => t(`roles.${role}`)).join(', ')}</td>
                <td className={`px-4 ${person.active ? '' : 'text-muted'}`}>
                  {person.active ? t('staff.statusActive') : t('staff.statusInactive')}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
