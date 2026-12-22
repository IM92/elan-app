import { useState, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import type { AppointmentSummary, StaffResponse } from '../api/schema'
import { Choice, LoadError, Loading, PageTitle } from '../components/ui'
import { useConversations, waitingFor } from '../inbox/data'
import { useStock } from '../stock/data'
import { formatDateTime, formatLongDay, today } from '../time'
import { useWaitlist } from '../waitlist/data'
import { daysOf, percent, useSummary, type Period } from './data'

const PERIODS: Period[] = ['week', 'month', 'lastMonth']

/** For the owner: what needs somebody now, and how the clinic is doing. No money and nothing about anyone's health. */
export function OverviewPage({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  const [period, setPeriod] = useState<Period>('week')
  const days = daysOf(period, today())
  const summary = useSummary(days)

  return (
    <div className="max-w-5xl space-y-8">
      <PageTitle>{t('nav.overview')}</PageTitle>
      <Now me={me} />
      <section className="space-y-4">
        <h2 className="text-lg font-semibold">{t('overview.period')}</h2>
        <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
          <Choice
            label={t('overview.period')}
            options={PERIODS.map((value) => ({ value, label: t(`overview.periods.${value}`) }))}
            value={period}
            onChange={setPeriod}
          />
          <p className="text-muted">
            {formatLongDay(days.from)} – {formatLongDay(days.to)}
          </p>
        </div>
        {summary.isPending ? (
          <Loading />
        ) : summary.isError ? (
          <LoadError error={summary.error} retry={() => void summary.refetch()} />
        ) : (
          <Numbers summary={summary.data} />
        )}
      </section>
    </div>
  )
}

function Now({ me }: { me: StaffResponse }) {
  const { t } = useTranslation()
  const conversations = useConversations(me).data
  const waitlist = useWaitlist(me).data
  const stock = useStock(me).data
  const waiting = conversations && waitingFor(me, conversations)
  const since = waiting?.map((conversation) => conversation.waitingSince!).sort()[0]
  const fresh = waitlist?.filter((entry) => entry.status === 'NEW').length
  const low = stock?.filter((item) => item.low)

  return (
    <section className="space-y-4">
      <h2 className="text-lg font-semibold">{t('overview.now')}</h2>
      <div className="grid gap-4 sm:grid-cols-3">
        <Tile label={t('overview.unanswered')} value={waiting?.length} to="/inbox">
          {since && t('overview.waitingSince', { when: formatDateTime(since) })}
        </Tile>
        <Tile label={t('overview.waitlist')} value={waitlist?.length} to="/waitlist">
          {fresh ? t('overview.newEntries', { count: fresh }) : null}
        </Tile>
        <Tile label={t('overview.lowStock')} value={low?.length} to="/stock">
          {low?.map((item) => item.name).join(', ')}
        </Tile>
      </div>
    </section>
  )
}

function Numbers({ summary }: { summary: AppointmentSummary }) {
  const { t } = useTranslation()
  const cancelled = percent(summary.cancelled, summary.cancelled + summary.booked + summary.noShows)
  const missed = percent(summary.noShows, summary.noShows + summary.completed)
  return (
    <div className="space-y-8">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <Tile label={t('overview.booked')} value={summary.booked}>
          {t('overview.completed', { count: summary.completed })}
        </Tile>
        <Tile label={t('overview.cancelled')} value={summary.cancelled}>
          {cancelled !== null && t('overview.cancelledShare', { percent: cancelled })}
        </Tile>
        <Tile label={t('overview.noShows')} value={summary.noShows}>
          {missed !== null && t('overview.noShowShare', { percent: missed })}
        </Tile>
        <Tile label={t('overview.unclosed')} value={summary.unclosed}>
          {summary.unclosed > 0 && t('overview.unclosedHint')}
        </Tile>
      </div>
      <div className="space-y-3">
        <h3 className="font-semibold">{t('overview.rooms')}</h3>
        <p className="text-sm text-muted">{t('overview.roomsHint', { open: hours(summary.openMinutes) })}</p>
        {summary.rooms.length === 0 && <p className="text-muted">{t('overview.noRooms')}</p>}
        <ul className="space-y-4 rounded-xl border border-blush bg-white p-4 empty:hidden">
          {summary.rooms.map((room) => {
            const share = percent(room.usedMinutes, summary.openMinutes)
            return (
              <li key={room.roomId} className="space-y-1">
                <p className="flex flex-wrap justify-between gap-x-4">
                  <span className="font-medium">{room.roomName}</span>
                  <span>
                    {share !== null && <span className="font-semibold">{share}% · </span>}
                    {hours(room.usedMinutes)}
                  </span>
                </p>
                <div aria-hidden className="h-2 overflow-hidden rounded bg-blush">
                  <div className="h-full rounded bg-primary" style={{ width: `${Math.min(share ?? 0, 100)}%` }} />
                </div>
              </li>
            )
          })}
        </ul>
      </div>
    </div>
  )
}

function hours(minutes: number): string {
  const whole = Math.floor(minutes / 60)
  const rest = minutes % 60
  if (rest === 0) return `${whole} h`
  return whole === 0 ? `${rest} min` : `${whole} h ${rest} min`
}

function Tile(props: { label: string; value: number | undefined; to?: string; children?: ReactNode }) {
  const content = (
    <>
      <span className="block font-medium text-muted">{props.label}</span>
      <span className="block text-4xl font-semibold">{props.value ?? '–'}</span>
      <span className="block text-sm break-words text-muted">{props.children}</span>
    </>
  )
  const style = 'block space-y-1 rounded-xl border border-blush bg-white p-4'
  return props.to ? (
    <Link to={props.to} className={`${style} hover:border-primary`}>
      {content}
    </Link>
  ) : (
    <div className={style}>{content}</div>
  )
}
