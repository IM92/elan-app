import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import type { VisitCount } from '../api/schema'
import { AttentionLabel, Choice, LoadError, Loading, PageTitle } from '../components/ui'
import { SOURCES, STEPS, totalOf, useAnalytics, useVisitorsNow } from './data'
import { VisitsChart } from './VisitsChart'

const PERIODS = ['7', '30', '90'] as const

const cell = 'px-4 py-3'

/** For the owner only. The visitors of the home page see nothing of this. */
export function AnalyticsPage() {
  const { t } = useTranslation()
  const [days, setDays] = useState<(typeof PERIODS)[number]>('30')
  const analytics = useAnalytics(Number(days))
  const now = useVisitorsNow()

  if (analytics.isPending) return <Loading />
  if (analytics.isError) return <LoadError error={analytics.error} retry={() => void analytics.refetch()} />

  const { visits, bookings, ai } = analytics.data
  const booked = (source: string) => bookings.find((each) => each.source === source)?.count ?? 0

  return (
    <div className="max-w-6xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <PageTitle>{t('nav.analytics')}</PageTitle>
        <Choice
          label={t('analytics.period')}
          value={days}
          onChange={setDays}
          options={PERIODS.map((value) => ({ value, label: t('analytics.lastDays', { count: Number(value) }) }))}
        />
      </div>

      <dl className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <Tile label={t('analytics.now')} value={now.data?.visitors} hint={t('analytics.nowHint')} />
        <Tile
          label={t('analytics.visits')}
          value={totalOf(visits, 'VISIT')}
          hint={t('analytics.visitsHint', { count: totalOf(visits, 'VISIT', 'INSTAGRAM') })}
        />
        <Tile
          label={t('analytics.bookings')}
          value={booked('WEB')}
          hint={t('analytics.bookingsHint', { count: ai.chatBookings })}
        />
        <Tile
          label={t('analytics.instagramBookings')}
          value={booked('INSTAGRAM')}
          hint={t('analytics.instagramBookingsHint')}
        />
      </dl>

      <Panel title={t('analytics.byDay')}>
        <VisitsChart analytics={analytics.data} />
      </Panel>

      <Panel title={t('analytics.steps')} hint={t('analytics.stepsHint')}>
        <StepsTable visits={visits} />
      </Panel>

      <div className="grid items-start gap-6 lg:grid-cols-2">
        <Panel title={t('analytics.ai')}>
          <h3 className="font-semibold">{t('analytics.chatbot')}</h3>
          <Numbers
            rows={(['conversations', 'visitorMessages', 'chatBookings'] as const).map((key) => [t(`analytics.${key}`), ai[key]])}
          />
          <h3 className="pt-2 font-semibold">{t('analytics.replies')}</h3>
          <Numbers rows={(['repliesUnchanged', 'repliesEdited'] as const).map((key) => [t(`analytics.${key}`), ai[key]])} />
        </Panel>

        <div className="space-y-6">
          <Panel title={t('analytics.allBookings')} hint={t('analytics.allBookingsHint')}>
            {bookings.length === 0 ? (
              <p>{t('analytics.noBookings')}</p>
            ) : (
              <Numbers rows={bookings.map((each) => [t(`sources.${each.source}`), each.count])} />
            )}
          </Panel>
          <Panel title={t('analytics.profile')}>
            <AttentionLabel>{t('analytics.notConnected')}</AttentionLabel>
            <p>{t('analytics.profileNeeds')}</p>
            <p>{t('analytics.profileLink')}</p>
            <p className="font-medium break-all select-all">{`${location.origin}/?utm_source=instagram`}</p>
          </Panel>
        </div>
      </div>
    </div>
  )
}

/** Without a value while it is loading or when it could not be loaded. */
function Tile({ label, value, hint }: { label: string; value?: number; hint: string }) {
  return (
    <div className="flex flex-col rounded-xl border border-blush bg-white p-5">
      <dt className="font-medium">{label}</dt>
      <dd className="mt-1 text-4xl font-semibold">{value ?? '–'}</dd>
      <dd className="mt-2 text-sm text-muted">{hint}</dd>
    </div>
  )
}

function Panel({ title, hint, children }: { title: string; hint?: string; children: ReactNode }) {
  return (
    <section className="space-y-3 rounded-xl border border-blush bg-white p-5">
      <h2 className="text-lg font-semibold">{title}</h2>
      {hint && <p className="text-sm text-muted">{hint}</p>}
      {children}
    </section>
  )
}

function Numbers({ rows }: { rows: [string, number][] }) {
  return (
    <dl className="divide-y divide-blush">
      {rows.map(([name, value]) => (
        <div key={name} className="flex justify-between gap-4 py-2">
          <dt>{name}</dt>
          <dd className="font-semibold tabular-nums">{value}</dd>
        </div>
      ))}
    </dl>
  )
}

function StepsTable({ visits }: { visits: VisitCount[] }) {
  const { t } = useTranslation()
  return (
    <div className="overflow-x-auto">
      <table className="w-full text-left">
        <thead className="border-b border-blush text-sm text-muted">
          <tr>
            <td />
            {STEPS.map((step) => (
              <th key={step} scope="col" className={`${cell} text-right font-medium`}>
                {t(`analytics.step.${step}`)}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {SOURCES.map((source) => (
            <tr key={source} className="border-b border-blush">
              <th scope="row" className={`${cell} font-medium`}>
                {t(`analytics.sources.${source}`)}
              </th>
              {STEPS.map((step) => (
                <td key={step} className={`${cell} text-right tabular-nums`}>
                  {totalOf(visits, step, source)}
                </td>
              ))}
            </tr>
          ))}
          <tr className="font-semibold">
            <th scope="row" className={cell}>
              {t('analytics.total')}
            </th>
            {STEPS.map((step) => (
              <td key={step} className={`${cell} text-right tabular-nums`}>
                {totalOf(visits, step)}
              </td>
            ))}
          </tr>
        </tbody>
      </table>
    </div>
  )
}
