import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { api } from '../api/client'
import type { AuditPage as AuditPageData } from '../api/schema'
import { LoadError, Loading, PageTitle, secondaryButton } from '../components/ui'
import { useStaff } from '../staff'
import { formatDateTime, formatLongDay } from '../time'


export function AuditPage() {
  const { t } = useTranslation()
  const [page, setPage] = useState(0)
  const staff = useStaff()
  const audit = useQuery({
    queryKey: ['audit', page],
    queryFn: () => api.get<AuditPageData>(`/api/audit?page=${page}`),
    placeholderData: keepPreviousData,
  })

  if (audit.isPending || staff.isPending) return <Loading />
  if (audit.isError) return <LoadError error={audit.error} retry={() => void audit.refetch()} />
  if (staff.isError) return <LoadError error={staff.error} retry={() => void staff.refetch()} />

  const names = new Map(staff.data.map((person) => [person.id, `${person.firstName} ${person.lastName}`]))

  function display(entity: string, field: string, value: string | null) {
    if (value === null || value === '') return t('audit.none')
    switch (field) {
      case 'active':
      case 'informClient':
        return value === 'true' ? t('audit.yes') : t('audit.no')
      case 'roles':
        return value
          .split(', ')
          .map((role) => t(`roles.${role}`))
          .join(', ')
      case 'staffId':
      case 'approvedBy':
        return names.get(Number(value)) ?? value
      case 'status':
        return t(entity === 'WAITLIST_ENTRY' ? `waitlist.statuses.${value}` : `appointmentStatus.${value}`)
      case 'aiDraft':
        return t(`audit.aiDraft.${value}`)
      case 'clientAction':
        return t(`clientActions.${value}`)
      case 'category':
        return t(`inbox.categories.${value}`)
      case 'preferredLanguage':
        return t(`languages.${value}`)
      case 'startsAt':
      case 'endsAt':
      case 'reminderConsentAt':
      case 'marketingConsentAt':
      case 'contactConsentAt':
        return formatDateTime(value)
      case 'expiresOn':
        return formatLongDay(value)
      default:
        return value
    }
  }

  return (
    <div className="space-y-6">
      <PageTitle>{t('nav.audit')}</PageTitle>
      {audit.data.entries.length === 0 ? (
        <p className="text-muted">{t('audit.empty')}</p>
      ) : (
        <div className="overflow-x-auto rounded-xl border border-blush bg-white">
          <table className="w-full text-left align-top">
            <thead className="border-b border-blush text-sm text-muted">
              <tr>
                <th className="px-4 py-3 font-medium">{t('audit.when')}</th>
                <th className="px-4 py-3 font-medium">{t('audit.who')}</th>
                <th className="px-4 py-3 font-medium">{t('audit.what')}</th>
                <th className="px-4 py-3 font-medium">{t('audit.changes')}</th>
              </tr>
            </thead>
            <tbody>
              {audit.data.entries.map((entry) => (
                <tr key={entry.id} className="border-b border-blush align-top last:border-0">
                  <td className="px-4 py-3 whitespace-nowrap">{formatDateTime(entry.occurredAt)}</td>
                  <td className="px-4 py-3">
                    {entry.actorId === null ? t('audit.system') : names.get(entry.actorId)}
                  </td>
                  <td className="px-4 py-3">
                    {t(`audit.actions.${entry.action}`)}: {t(`audit.entities.${entry.entityType}`)},{' '}
                    {entry.entityType === 'STAFF' ? names.get(entry.entityId) : `br. ${entry.entityId}`}
                  </td>
                  <td className="px-4 py-3">
                    {Object.entries(entry.changes).map(([field, change]) => (
                      <p key={field}>
                        <span className="text-muted">{t(`audit.fields.${field}`)}:</span>{' '}
                        {entry.action !== 'CREATED' && `${display(entry.entityType, field, change.from)} → `}
                        {display(entry.entityType, field, change.to)}
                      </p>
                    ))}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {audit.data.totalPages > 1 && (
        <div className="flex flex-wrap items-center gap-3">
          <button type="button" className={secondaryButton} disabled={page === 0} onClick={() => setPage(page - 1)}>
            {t('audit.newer')}
          </button>
          <button
            type="button"
            className={secondaryButton}
            disabled={page + 1 >= audit.data.totalPages}
            onClick={() => setPage(page + 1)}
          >
            {t('audit.older')}
          </button>
          <span className="text-muted">{t('audit.page', { page: page + 1, total: audit.data.totalPages })}</span>
        </div>
      )}
    </div>
  )
}
